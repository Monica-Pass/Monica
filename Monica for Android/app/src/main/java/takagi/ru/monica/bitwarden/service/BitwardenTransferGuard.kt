package takagi.ru.monica.bitwarden.service

import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.bitwarden.repository.BitwardenRepository

/** A Room projection is not the full contents of a sealed document. Until a destination can
 * preserve the complete blob, refuse projection-based copies and ownership changes before writing.
 * Moving the original record between folders in the same account keeps its source and is allowed.
 */
internal object BitwardenTransferGuard {
    suspend fun requirePortable(context: Context?, entry: PasswordEntry, targetVaultId: Long? = null, copy: Boolean = true) {
        if (!copy && entry.bitwardenVaultId != null && targetVaultId != entry.bitwardenVaultId && entry.bitwardenCipherId.isNullOrBlank()) {
            // A POST may already be in flight. Without its acknowledgment we cannot remove
            // the correct cloud source, even if the just-created local projection still exists.
            throw IllegalStateException(requireNotNull(context).getString(R.string.transfer_sync_before_return))
        }
        requirePortable(context, entry.bitwardenVaultId, entry.bitwardenCipherId, entry.bitwardenRevisionDate, targetVaultId, copy)
    }

    suspend fun requirePortable(context: Context?, item: SecureItem, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, item.bitwardenVaultId, item.bitwardenCipherId, item.bitwardenRevisionDate, targetVaultId, copy)

    suspend fun requirePortable(context: Context?, passkey: PasskeyEntry, targetVaultId: Long? = null, copy: Boolean = true) {
        val vaultId = passkey.bitwardenVaultId ?: return
        val cipherId = passkey.bitwardenCipherId?.takeIf { it.isNotBlank() } ?: return
        if (!copy && targetVaultId == vaultId) return
        val app = requireNotNull(context) { "Bitwarden source unavailable" }
        // Passkeys carry no revision themselves. Resolve the owning login, never guess from
        // another account or use a new remote observation in place of the accepted projection.
        val parent = requireNotNull(PasswordDatabase.getDatabase(app).passwordEntryDao()
            .getByBitwardenCipherIdInVault(vaultId, cipherId)) { app.getString(R.string.transfer_unsupported_records) }
        requirePortable(app, parent, targetVaultId, copy)
    }

    private suspend fun requirePortable(context: Context?, vaultId: Long?, cipherId: String?, revision: String?, targetVaultId: Long?, copy: Boolean) {
        if (vaultId == null || cipherId.isNullOrBlank() || !copy && targetVaultId == vaultId) return
        val app = requireNotNull(context) { "Bitwarden source unavailable" }
        val db = PasswordDatabase.getDatabase(app)
        val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(vaultId))
        val repository = BitwardenRepository.getInstance(app)
        val generation = repository.getVaultSessionGeneration(vaultId)
        fun current() = repository.isVaultUnlocked(vaultId) && repository.getVaultSessionGeneration(vaultId) == generation
        check(current()) { app.getString(R.string.exchange_destination_unlock) }
        // An unavailable source cannot prove a modern projection complete.
        require(!revision.isNullOrBlank()) { app.getString(R.string.transfer_sync_before_return) }
        val source = requireNotNull(BitwardenCipherSourceStore(app).read(vault, cipherId, revision, ::current)) {
            app.getString(R.string.transfer_sync_before_return)
        }
        check(!BitwardenSealedCipher.isSealed(source)) { app.getString(R.string.transfer_unsupported_records) }
    }
}
