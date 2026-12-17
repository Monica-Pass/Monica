package takagi.ru.monica.bitwarden.service

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.BitwardenVaultApi
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordArchiveSyncMeta
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.bitwarden.BitwardenConflictBackup
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE

/** One user decision, bound to both encrypted snapshots and the original unlocked session. */
internal class BitwardenConflictResolution(
    private val context: Context,
    private val conflict: BitwardenConflictBackup,
    private val requireSession: () -> Unit,
) {
    companion object {
        // Direct item uploads also take this lock. Limit retained locks independently of vault size.
        private val locks = Array(128) { Mutex() }
        fun mutex(vaultId: Long, cipherId: String): Mutex =
            locks[(31 * vaultId.hashCode() + cipherId.hashCode()) and (locks.size - 1)]

        /** Some servers use 400 for a stale revision as well as for ordinary validation errors. */
        suspend fun recordRejectedUpdate(api: BitwardenVaultApi, token: String, baseline: CipherApiResponse,
                                         save: suspend (CipherApiResponse) -> Unit): Boolean = try {
            val response = api.getCipherSource("Bearer $token", baseline.id)
            val latest = BitwardenCipherDocument.decode(BitwardenCipherDocument.read(requireNotNull(response.body())))
            check(latest.id == baseline.id && latest.revisionDate.isNotBlank())
            if (latest.deletedDate == null && BitwardenCipherRevisionGuard.matches(baseline.revisionDate, latest.revisionDate)) {
                false
            } else {
                currentCoroutineContext().ensureActive()
                save(latest)
                true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private val db = PasswordDatabase.getDatabase(context)
    private val conflicts = db.bitwardenConflictBackupDao()
    private val store = BitwardenConflictStore(context)
    private val vaultId = conflict.vaultId
    private val cipherId = requireNotNull(conflict.bitwardenCipherId)
    val serverRevision = requireNotNull(conflict.serverRevisionDate)

    private suspend fun requireCurrent() {
        currentCoroutineContext().ensureActive()
        requireSession()
        check(conflicts.latestUnresolved(vaultId, cipherId) == conflict)
        val queue = db.bitwardenPendingOperationDao()
        check(!queue.hasActiveDeleteByCipher(vaultId, cipherId) && queue.findActiveRestoreByCipher(vaultId, cipherId) == null)
    }

    suspend fun password(): PasswordEntry? = db.passwordEntryDao()
        .getAllByBitwardenCipherIdInVault(vaultId, cipherId).also { check(it.size <= 1) }.singleOrNull()

    suspend fun secure(): SecureItem? = db.secureItemDao().getByBitwardenCipherIdInVault(vaultId, cipherId)

    private suspend fun matchesLocal(): Boolean {
        val password = password()
        val secure = secure()
        if (conflict.entryId != null) {
            check(password != null && password.id == conflict.entryId && !password.isDeleted && password.bitwardenLocalModified)
            check(secure?.bitwardenLocalModified != true)
            return conflict.localRevisionDate == password.bitwardenRevisionDate && store.matchesLocal(conflict, password)
        }
        check(secure != null && !secure.isDeleted && secure.bitwardenLocalModified == true)
        check(password?.bitwardenLocalModified != true)
        return conflict.localRevisionDate == secure.bitwardenRevisionDate && store.matchesLocal(conflict, secure)
    }

    /** Also used after a rejected or uncertain PUT. Never advance the edit baseline on failure. */
    suspend fun compareOrRefresh(remote: CipherApiResponse): Boolean = db.withTransaction {
        requireCurrent()
        check(remote.id == cipherId && remote.revisionDate.isNotBlank())
        val shown = store.server(conflict)
        val matches = matchesLocal() && BitwardenCipherDocument.sameConflictSource(shown, remote)
        if (!matches) {
            if (conflict.entryId != null) store.record(requireNotNull(password()), remote)
            else store.record(requireNotNull(secure()), remote)
        }
        currentCoroutineContext().ensureActive()
        requireSession()
        matches
    }

    suspend fun checkBeforeWrite() = db.withTransaction {
        requireCurrent()
        check(matchesLocal())
        requireSession()
    }

    suspend fun acceptServer(vault: BitwardenVault, remote: CipherApiResponse, key: SymmetricCryptoKey,
                             organizationKeys: Map<String, SymmetricCryptoKey>) = db.withTransaction {
        checkBeforeWrite()
        val entry = password()
        val item = secure()
        if (conflict.entryId != null) {
            check(entry != null && entry.bitwardenCipherType == remote.type)
            // Ordinary pulls fall back to local contact details and URIs. An explicit choice
            // must also apply a reviewed removal of these fields.
            val baseline = if (remote.type == 1) entry.copy(
                website = "", appPackageName = "", appName = "", email = "", phone = "",
                addressLine = "", city = "", state = "", zipCode = "", country = "",
            ) else entry
            // Reapply the reviewed server marker during projection, including an explicit removal.
            val reset = if (baseline.customIconType == PASSWORD_ICON_TYPE_EMOJI) baseline.copy(
                customIconType = PASSWORD_ICON_TYPE_NONE, customIconValue = null, customIconUpdatedAt = 0L,
            ) else baseline
            db.passwordEntryDao().update(reset.copy(bitwardenRevisionDate = null, bitwardenLocalModified = false))
        } else {
            check(item != null && item.cipherType() == remote.type)
            db.secureItemDao().update(item.copy(bitwardenRevisionDate = null, bitwardenLocalModified = false))
        }
        val result = CipherSyncProcessor(context).syncCipherFromServer(vault, remote, key,
            organizationKeys = organizationKeys, unreadableCustomFieldsCollector = { error("Incomplete server fields") })
        check(result is CipherSyncResult.Updated || result is CipherSyncResult.Added)
        if (conflict.entryId != null) {
            val accepted = requireNotNull(password())
            check(accepted.id == conflict.entryId && !accepted.bitwardenLocalModified &&
                accepted.isDeleted == (remote.deletedDate != null) && accepted.bitwardenRevisionDate == remote.revisionDate)
            if (remote.type == 1 && !accepted.loginType.equals("ssh_key", true)) {
                BitwardenCipherKeyResolver.withCipherKey(remote, key, "Conflict", organizationKeys) { effective ->
                    BitwardenPasswordHistoryStore(context).acceptServerHistory(accepted,
                        BitwardenCipherDocument.project(remote, effective), effective)
                }
            }
            val archive = db.passwordArchiveSyncMetaDao()
            val meta = archive.getByEntryId(accepted.id)
            if (meta?.providerType == PasswordArchiveSyncMeta.PROVIDER_BITWARDEN_NATIVE) {
                archive.upsert(meta.copy(syncStatus = PasswordArchiveSyncMeta.STATUS_SYNCED, lastError = null))
            }
        } else {
            val accepted = requireNotNull(secure())
            check(accepted.id == item?.id && accepted.isDeleted == (remote.deletedDate != null) &&
                accepted.bitwardenRevisionDate == remote.revisionDate && accepted.syncStatus == "SYNCED")
        }
        BitwardenCipherSourceStore(context).accept(vault, remote, remote.revisionDate)
        complete(keepLocal = false)
    }

    private fun SecureItem.cipherType() = when (itemType) {
        ItemType.TOTP -> 1
        ItemType.NOTE -> 2
        ItemType.BANK_CARD -> 3
        ItemType.DOCUMENT -> 4
        else -> error("Unsupported conflict type")
    }

    /** Called inside the transaction that accepted the exact upload acknowledgment or projection. */
    suspend fun complete(keepLocal: Boolean) {
        requireCurrent()
        val item = if (conflict.entryId == null) requireNotNull(secure()) else null
        val entryId = conflict.entryId ?: requireNotNull(item).id
        val itemType = when (item?.itemType) {
            null -> BitwardenPendingOperation.ITEM_TYPE_PASSWORD
            ItemType.BANK_CARD -> BitwardenPendingOperation.ITEM_TYPE_CARD
            else -> requireNotNull(item).itemType.name
        }
        val queue = db.bitwardenPendingOperationDao()
        queue.getRunnableOperationsByVault(vaultId).filter {
            it.targetType == BitwardenPendingOperation.TARGET_CIPHER && it.operationType == BitwardenPendingOperation.OP_UPDATE &&
                it.itemType == itemType && (it.entryId == entryId || it.entryId == null && it.bitwardenCipherId == cipherId) &&
                (it.bitwardenCipherId == null || it.bitwardenCipherId == cipherId)
        }.forEach { if (keepLocal) queue.markCompleted(it.id) else queue.cancel(it.id) }
        val choice = if (keepLocal) BitwardenConflictBackup.RESOLUTION_KEEP_LOCAL else BitwardenConflictBackup.RESOLUTION_KEEP_SERVER
        conflicts.getUnresolvedConflictsByVault(vaultId).filter { it.bitwardenCipherId == cipherId }.forEach {
            conflicts.markResolved(it.id, choice)
        }
        currentCoroutineContext().ensureActive()
        requireSession()
    }
}
