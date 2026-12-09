package takagi.ru.monica.bitwarden.service

import android.content.Context
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.security.SessionManager
import androidx.annotation.StringRes

/** A localized, value-free reason that can stay visible after the vault picker closes. */
internal class VaultTransferBlocked(context: Context, @StringRes val reason: Int) :
    IllegalStateException(context.getString(reason))

/** A Room projection is not the full contents of a sealed document. Until a destination can
 * preserve the complete blob, refuse projection-based copies and ownership changes before writing.
 * Moving the original record between folders in the same account keeps its source and is allowed.
 */
internal object BitwardenTransferGuard {
    suspend fun requirePortable(context: Context?, entry: PasswordEntry, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, entry.bitwardenVaultId, entry.bitwardenCipherId, targetVaultId, copy) { _, _ -> entry.bitwardenRevisionDate }

    suspend fun requirePortable(context: Context?, item: SecureItem, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, item.bitwardenVaultId, item.bitwardenCipherId, targetVaultId, copy) { _, _ -> item.bitwardenRevisionDate }

    suspend fun requirePortable(context: Context?, passkey: PasskeyEntry, targetVaultId: Long? = null, copy: Boolean = true) =
        requirePortable(context, passkey.bitwardenVaultId, passkey.bitwardenCipherId, targetVaultId, copy) { app, cipherId ->
            // Passkeys carry no revision themselves. Use the owning login in this account.
            val owner = PasswordDatabase.getDatabase(app).passwordEntryDao()
                .getByBitwardenCipherIdInVault(requireNotNull(passkey.bitwardenVaultId), cipherId)
                ?: throw VaultTransferBlocked(app, R.string.transfer_unsupported_records)
            owner.bitwardenRevisionDate
        }

    private suspend fun requirePortable(context: Context?, vaultId: Long?, cipherId: String?, targetVaultId: Long?,
        copy: Boolean, readRevision: suspend (Context, String) -> String?) {
        if (vaultId == null) return
        val app = requireNotNull(context) { "Bitwarden source unavailable" }
        val repository = BitwardenRepository.getInstance(app)
        val generation = repository.getVaultSessionGeneration(vaultId)
        fun current() = SessionManager.isUnlocked.value && repository.isVaultUnlocked(vaultId) && repository.getVaultSessionGeneration(vaultId) == generation
        if (!current()) throw VaultTransferBlocked(app, R.string.exchange_destination_unlock)
        if (!copy && vaultId == targetVaultId) return // a folder change retains the original cipher
        if (cipherId.isNullOrBlank()) {
            if (!copy) throw VaultTransferBlocked(app, R.string.transfer_sync_before_return) // create may be in flight
            return
        }
        // The list writer cannot acknowledge a destination upload and retire the original
        // across two independent accounts. Do not silently rebind or queue a premature delete.
        if (!copy && targetVaultId != null) throw VaultTransferBlocked(app, R.string.transfer_between_bitwarden_accounts)
        // An unavailable source cannot prove a modern projection complete.
        val revision = readRevision(app, cipherId)
        if (revision.isNullOrBlank()) throw VaultTransferBlocked(app, R.string.transfer_sync_before_return)
        val vault = requireNotNull(PasswordDatabase.getDatabase(app).bitwardenVaultDao().getVaultById(vaultId))
        val source = BitwardenCipherSourceStore(app).read(vault, cipherId, revision, ::current)
            ?: throw VaultTransferBlocked(app, R.string.transfer_sync_before_return)
        if (BitwardenSealedCipher.isSealed(source)) throw VaultTransferBlocked(app, R.string.transfer_unsupported_records)
    }
}
