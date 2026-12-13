package takagi.ru.monica.keepass

import android.util.Log
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.repository.KeePassCompatibilityBridge

class KeePassSecureItemUpdateExecutor(
    private val bridge: KeePassCompatibilityBridge?,
    private val repository: takagi.ru.monica.repository.SecureItemRepository? = null,
) {
    suspend fun syncUpdatedItem(
        existingItem: SecureItem?,
        updatedItem: SecureItem
    ): Result<Unit> {
        return syncUpdatedItem(
            existingItem = existingItem,
            updatedItem = updatedItem,
            persistUpdate = null
        )
    }

    suspend fun syncUpdatedItem(
        existingItem: SecureItem?,
        updatedItem: SecureItem,
        persistUpdate: (suspend (SecureItem) -> Unit)?
    ): Result<Unit> {
        if (KeePassMonicaPasswordStore.isUiId(updatedItem.id)) {
            return runCatching {
                check(existingItem?.keepassDatabaseId == updatedItem.keepassDatabaseId) { "Use a copy to change original-vault ownership" }
                requireNotNull(repository).updateItem(updatedItem)
            }
        }
        val keepassBridge = bridge
        val leavingBitwarden = existingItem?.bitwardenCipherId != null &&
            existingItem.bitwardenVaultId != updatedItem.bitwardenVaultId
        if (leavingBitwarden && (repository == null || persistUpdate == null ||
                (updatedItem.keepassDatabaseId != null && keepassBridge == null))) {
            return Result.failure(IllegalStateException("Destination cannot be verified"))
        }
        suspend fun persistAndVerify(): Result<Unit> {
            if (leavingBitwarden && requireNotNull(repository).getItemById(updatedItem.id) != existingItem) {
                return Result.failure(IllegalStateException("Source changed during transfer"))
            }
            persistUpdate?.invoke(updatedItem)
            if (leavingBitwarden) {
                val saved = requireNotNull(repository).getItemById(updatedItem.id)
                if (saved == null || saved.keepassDatabaseId != updatedItem.keepassDatabaseId ||
                    saved.keepassEntryUuid != updatedItem.keepassEntryUuid || saved.categoryId != updatedItem.categoryId ||
                    saved.bitwardenVaultId != updatedItem.bitwardenVaultId || saved.bitwardenCipherId != null ||
                    saved.mdbxDatabaseId != updatedItem.mdbxDatabaseId || !repository.transferMatches(updatedItem, saved)) {
                    return Result.failure(IllegalStateException("Destination readback differs. Source retained."))
                }
            }
            return Result.success(Unit)
        }
        if (keepassBridge == null) return persistAndVerify()
        val oldKeepassId = existingItem?.keepassDatabaseId
        val newKeepassId = updatedItem.keepassDatabaseId

        if (newKeepassId != null) {
            val updateResult = keepassBridge.updateLegacySecureItem(newKeepassId, updatedItem)
            if (updateResult.isFailure) {
                Log.e(TAG, "KeePass update failed: ${updateResult.exceptionOrNull()?.message}")
                return Result.failure(
                    updateResult.exceptionOrNull()
                        ?: IllegalStateException("KeePass update failed")
                )
            }
            if (leavingBitwarden) {
                val readback = keepassBridge.readLegacySecureItems(newKeepassId, setOf(updatedItem.itemType))
                    .getOrElse { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        return Result.failure(error)
                    }.singleOrNull { !it.isInRecycleBin && updatedItem.keepassEntryUuid != null &&
                        it.item.keepassEntryUuid == updatedItem.keepassEntryUuid }?.item
                if (readback == null || readback.keepassGroupPath.orEmpty() != updatedItem.keepassGroupPath.orEmpty() ||
                    !requireNotNull(repository).transferMatches(updatedItem, readback)) {
                    return Result.failure(IllegalStateException("KeePass readback differs. Source retained."))
                }
            }
        }

        persistAndVerify().onFailure { return Result.failure(it) }

        if (oldKeepassId != null && oldKeepassId != newKeepassId) {
            val deleteResult = keepassBridge.deleteLegacySecureItems(oldKeepassId, listOf(existingItem))
            if (deleteResult.isFailure) {
                Log.e(TAG, "KeePass delete failed: ${deleteResult.exceptionOrNull()?.message}")
                return Result.failure(
                    deleteResult.exceptionOrNull()
                        ?: IllegalStateException("KeePass delete failed")
                )
            }
        }

        return Result.success(Unit)
    }

    private companion object {
        const val TAG = "KeePassSecureUpdate"
    }
}
