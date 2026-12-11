package takagi.ru.monica.bitwarden.service

import androidx.room.withTransaction
import takagi.ru.monica.data.PasswordDatabase

// Older Android SQLite has 999 bind slots, including the vault ID used in the restore guard.
internal const val BITWARDEN_DELETE_BATCH = 400

/** Only positive, account-scoped deletion lists can safely be split into batches. */
internal suspend fun PasswordDatabase.pruneMissingBitwardenCiphers(vaultId: Long, keep: Set<String>) = withTransaction {
    val missing = bitwardenVaultDao().projectedCipherIds(vaultId).filterNot(keep::contains)
    for (ids in missing.chunked(BITWARDEN_DELETE_BATCH)) {
        passwordEntryDao().deleteBitwardenEntriesIn(vaultId, ids)
        secureItemDao().deleteBitwardenEntriesIn(vaultId, ids)
        passkeyDao().deleteBitwardenEntriesIn(vaultId, ids)
    }
}
