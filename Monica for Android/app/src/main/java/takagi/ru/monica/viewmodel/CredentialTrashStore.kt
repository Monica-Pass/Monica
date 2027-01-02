package takagi.ru.monica.viewmodel

import android.app.Application
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.PasskeyRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamDatabase
import java.util.Date
import java.util.concurrent.TimeUnit

/** UI tokens carry no secret or key material. Re-read the archived revision inside every write. */
internal enum class CredentialKind(val label: Int) { PASSKEY(R.string.passkey_title), STEAM(R.string.nav_steam) }

internal class CredentialTrashStore(
    private val app: Application,
    private val db: PasswordDatabase,
    private val security: SecurityManager
) {
    private val steam = SteamDatabase.getDatabase(app)
    private val accounts = steam.steamAccountDao()
    private val native by lazy { takagi.ru.monica.repository.MdbxNativePasskeyEditor(app, db, security) }
    private val keys = PasskeyRepository(db.passkeyDao(), context = app)

    val changes = combine(db.invalidationTracker.createFlow("passkeys", "local_mdbx_databases"),
        steam.invalidationTracker.createFlow("steam_accounts"), SessionManager.isUnlocked,
        SessionManager.lockGeneration) { _, _, unlocked, generation ->
        if (unlocked) list(generation) else emptyList()
    }.flowOn(Dispatchers.IO)

    suspend fun list(generation: Long): List<TrashItem> {
        if (!SessionManager.isUnlocked.value) return emptyList()
        val items = buildList {
            db.passkeyDao().trashed().forEach { row ->
                if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) return emptyList()
                add(TrashItem(row.id, row.rpName.ifBlank { row.rpId }, null,
                    Date(checkNotNull(row.trashedAt)), -1, CredentialKind.PASSKEY, row.mdbxDatabaseId,
                    retainUntilReviewed = takagi.ru.monica.passkey.passkeyPrfState(app, row) != takagi.ru.monica.passkey.PrfState.ABSENT))
            }
            accounts.trashed().forEach { row ->
                val name = runCatching { security.decryptDataIfMonicaCiphertext(row.accountName) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: app.getString(R.string.nav_steam)
                add(TrashItem(row.id, name, null, Date(checkNotNull(row.trashedAt)), -1, CredentialKind.STEAM))
            }
        }
        return if (SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) items else emptyList()
    }

    fun categories(items: List<TrashItem>, days: Int): List<TrashCategory> =
        items.groupBy { it.originalData as CredentialKind }.map { (kind, group) ->
            val now = System.currentTimeMillis()
            TrashCategory(null, app.getString(kind.label), group.size, group.map {
                val remaining = if (days <= 0 || it.retainUntilReviewed) -1 else
                    (days - TimeUnit.MILLISECONDS.toDays(now - it.deletedAt.time).toInt()).coerceAtLeast(0)
                it.copy(daysRemaining = remaining)
            })
        }

    suspend fun restore(item: TrashItem, generation: Long) {
        val time = item.deletedAt.time
        when (item.originalData as CredentialKind) {
            CredentialKind.PASSKEY -> {
                val row = checkNotNull(db.passkeyDao().trashedById(item.id))
                checkTrashAccess(generation)
                check(row.trashedAt == time && row.mdbxDatabaseId == item.nativeDatabaseId)
                if (row.mdbxDatabaseId != null) {
                    native.changeTrash(row, purge = false, generation)
                    return
                }
                check(
                    takagi.ru.monica.passkey.PasskeyPrivateKeyStore.hasUsablePrivateKey(app, row.privateKeyAlias))
                db.restorePasskey(item.id, time, generation)
            }
            CredentialKind.STEAM -> steam.withTransaction {
                checkTrashAccess(generation)
                val row = checkNotNull(accounts.trashedById(item.id))
                val owner = security.decryptDataIfMonicaCiphertext(row.steamId)
                check(owner.isNotBlank() && row.trashedAt == time)
                check(accounts.getAccounts().none { security.decryptDataIfMonicaCiphertext(it.steamId) == owner })
                check(accounts.restore(item.id, time) == 1)
                if (accounts.getSelected() == null) accounts.selectAccount(item.id)
                checkTrashAccess(generation)
            }
        }
    }

    suspend fun purge(items: List<TrashItem>, generation: Long) {
        items.forEach { item ->
            when (item.originalData) {
                CredentialKind.PASSKEY -> {
                    if (item.nativeDatabaseId != null) {
                        checkTrashAccess(generation)
                        val row = checkNotNull(db.passkeyDao().trashedById(item.id))
                        check(row.mdbxDatabaseId == item.nativeDatabaseId && row.trashedAt == item.deletedAt.time)
                        native.changeTrash(row, purge = true, generation)
                        return@forEach
                    }
                    val removed = db.purgePasskey(item.id, item.deletedAt.time, generation)
                    keys.cleanupDeletedPasskey(removed)
                }
                CredentialKind.STEAM -> steam.withTransaction {
                    checkTrashAccess(generation)
                    check(accounts.purge(item.id, item.deletedAt.time) == 1)
                    checkTrashAccess(generation)
                }
            }
        }
    }
}
