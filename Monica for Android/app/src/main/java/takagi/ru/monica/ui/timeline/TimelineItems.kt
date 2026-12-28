package takagi.ru.monica.ui.timeline

import android.content.Context
import android.content.res.Resources
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import takagi.ru.monica.R
import takagi.ru.monica.data.ItemJournal
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamDatabase
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun timelineType(type: String): Int? = when (type) {
    "PASSWORD" -> R.string.item_type_password
    "SSO" -> R.string.sso_login_title
    "WIFI" -> R.string.entry_type_wifi
    "SSH_KEY", "SSH" -> R.string.entry_type_ssh_key
    "GPG_KEY" -> R.string.gpg_title
    "API_KEY" -> R.string.api_key_title
    "API_TOKEN" -> R.string.entry_type_api_token
    "NOTE" -> R.string.nav_notes
    "TOTP" -> R.string.item_type_authenticator
    "BANK_CARD" -> R.string.item_type_bank_card
    "DOCUMENT" -> R.string.item_type_document
    "BILLING_ADDRESS" -> R.string.billing_address
    "PAYMENT_ACCOUNT" -> R.string.payment_account
    "PASSKEY" -> R.string.passkey_title
    "STEAM" -> R.string.nav_steam
    else -> null
}

// Project only titles, identity and timestamps. Never bring secrets or item payloads into Compose.
private const val ITEMS = """
    SELECT 'secure', id, itemType, title, createdAt, CASE WHEN isDeleted THEN deletedAt END,
        bitwarden_vault_id, mdbx_database_id FROM secure_items
    WHERE keepass_database_id IS NULL AND keepass_entry_uuid IS NULL
        AND (bitwarden_vault_id IS NOT NULL OR bitwarden_cipher_id IS NULL)
        AND (mdbx_database_id IS NOT NULL OR mdbx_native_ref IS NULL)
    UNION ALL
    SELECT 'password', id, loginType, title, createdAt, CASE WHEN isDeleted THEN deletedAt END,
        bitwarden_vault_id, NULL FROM password_entries
    WHERE loginType NOT IN ('PASSWORD','SSO') AND keepassDatabaseId IS NULL AND keepass_entry_uuid IS NULL
        AND mdbx_database_id IS NULL AND mdbx_native_ref IS NULL
        AND (bitwarden_vault_id IS NOT NULL OR bitwarden_cipher_id IS NULL)
    UNION ALL
    SELECT 'passkey', id, 'PASSKEY', COALESCE(NULLIF(rp_name,''),rp_id), created_at, trashedAt,
        bitwarden_vault_id, mdbx_database_id FROM passkeys
    WHERE keepass_database_id IS NULL AND sync_status != 'REFERENCE'
        AND (bitwarden_vault_id IS NOT NULL OR bitwarden_cipher_id IS NULL)
        AND (mdbx_database_id IS NOT NULL OR mdbx_native_ref IS NULL)
"""
private const val STEAM = """
    SELECT 'steam', id, 'STEAM', accountName, createdAt, trashedAt, NULL, NULL FROM steam_accounts
"""

internal fun timelineItems(context: Context, db: PasswordDatabase, resources: Resources,
                           sources: Map<String, TimelineSource>) = run {
    val steam = SteamDatabase.getDatabase(context)
    val security = SecurityManager(context)
    val generation = SessionManager.lockGeneration.value
    val keys = SecurityManager.dataReadGeneration.value
    fun current() = SessionManager.isUnlocked.value && generation == SessionManager.lockGeneration.value &&
        keys == SecurityManager.dataReadGeneration.value
    combine(db.invalidationTracker.createFlow("secure_items", "password_entries", "passkeys"),
        steam.invalidationTracker.createFlow("steam_accounts")) { _, _ ->
        if (!current()) return@combine emptyList()
        val primary = readItemHistory(db, ITEMS, resources, sources) { it }
        val accounts = readItemHistory(steam, STEAM, resources, sources) {
            runCatching { security.decryptDataIfMonicaCiphertext(it) }.getOrNull().orEmpty()
        }
        if (current()) primary + accounts else emptyList()
    }.flowOn(Dispatchers.IO)
}

internal suspend fun readItemHistory(db: RoomDatabase, sql: String, resources: Resources,
    sources: Map<String, TimelineSource>, label: (String) -> String): List<TimelineEvent> = db.withTransaction {
    val history = ItemJournal.read(db).groupBy { it.family to it.id }
    val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    val zone = ZoneId.systemDefault()
    val result = mutableListOf<TimelineEvent>()
    db.openHelper.readableDatabase.query(sql).use { rows ->
        while (rows.moveToNext()) {
            val family = rows.getString(0)
            val id = rows.getLong(1)
            val type = timelineType(rows.getString(2)) ?: continue
            val vault = when {
                !rows.isNull(6) && !rows.isNull(7) -> continue
                !rows.isNull(6) -> "bitwarden_${rows.getLong(6)}"
                !rows.isNull(7) -> "mdbx_${rows.getLong(7)}"
                else -> "local"
            }
            val source = sources[vault] ?: continue
            val title = label(rows.getString(3)).ifBlank { resources.getString(type) }
            val item = "$family:$id"
            val trashed = !rows.isNull(5)
            fun emit(kind: EventKind, stamp: Long, key: String) {
                if (stamp <= 0) return
                val date = Instant.ofEpochMilli(stamp).atZone(zone)
                result += TimelineEvent("$vault:$item:$key", date.toLocalDate(), clock.format(date), item,
                    title, vault, source.name, resources.getString(kind.description), kind, stamp,
                    inTrash = trashed, itemType = type)
            }
            emit(EventKind.CREATE, rows.getLong(4), "created")
            val changes = history[family to id].orEmpty()
            for (event in changes) emit(EventKind.valueOf(event.action), event.time, event.sequence.toString())
            if (trashed && changes.none { it.action == "DELETE" }) emit(EventKind.DELETE, rows.getLong(5), "deleted")
        }
    }
    result
}
