package takagi.ru.monica.bitwarden

import android.util.Log
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.data.SecureItem

class SecureItemBitwardenTransition(
    val cipherId: String?,
    val revisionDate: String?,
    val localModified: Boolean,
    val syncStatus: String,
    private val retire: (suspend () -> Result<Unit>?)? = null
) {
    suspend fun finishAfterSave() {
        val action = retire ?: return
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        checkNotNull(action()) { "Source account unavailable" }.getOrThrow()
    }
}

object SecureItemBitwardenTransitionResolver {
    suspend fun resolve(
        tag: String,
        existingItem: SecureItem?,
        targetVaultId: Long?,
        targetFolderId: String?,
        forcePendingWhenKeepingCipher: Boolean,
        context: android.content.Context? = null,
        queueDelete: suspend (vaultId: Long, cipherId: String, entryId: Long) -> Result<Unit>?
    ): SecureItemBitwardenTransition? {
        if (context != null && existingItem != null) {
            try { takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, existingItem, targetVaultId, copy = false) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                Log.w(tag, "Source format cannot be preserved by this transfer")
                return null
            }
        }
        val previousVaultId = existingItem?.bitwardenVaultId
        val previousCipherId = existingItem?.bitwardenCipherId
        val hasExistingCipher = previousVaultId != null && !previousCipherId.isNullOrBlank()
        // No side effects while planning. Only the verified destination may retire the source.
        val retire: (suspend () -> Result<Unit>?)? = if (hasExistingCipher && previousVaultId != targetVaultId) {
            { queueDelete(previousVaultId!!, previousCipherId!!, existingItem!!.id) }
        } else null

        val keepExistingCipher = hasExistingCipher && previousVaultId == targetVaultId
        if (targetVaultId == null) {
            return SecureItemBitwardenTransition(
                cipherId = null,
                revisionDate = null,
                localModified = false,
                syncStatus = "NONE", retire = retire
            )
        }

        if (!keepExistingCipher) {
            return SecureItemBitwardenTransition(
                cipherId = null,
                revisionDate = null,
                localModified = false,
                syncStatus = "PENDING", retire = retire
            )
        }

        val folderChanged = existingItem?.bitwardenFolderId != targetFolderId
        val localModified =
            forcePendingWhenKeepingCipher ||
                folderChanged ||
                (existingItem?.bitwardenLocalModified == true)

        return SecureItemBitwardenTransition(
            cipherId = previousCipherId,
            revisionDate = existingItem?.bitwardenRevisionDate,
            localModified = localModified,
            syncStatus = if (localModified) "PENDING" else "SYNCED"
        )
    }
}
