package takagi.ru.monica.utils

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.model.StorageTarget

/** The fixed preference is a database root; only a successful create can supply a folder. */
internal data class AllCreateLocations(val fixed: StorageTarget?, val last: StorageTarget?) {
    fun observe(database: PasswordDatabase): Flow<StorageTarget> = combine(
        database.registeredLocation(fixed), database.registeredLocation(last)
    ) { preferred, remembered -> preferred ?: remembered ?: StorageTarget.MonicaLocal(null) }
        .distinctUntilChanged()
}

internal fun decodeCreateLocation(key: String?): StorageTarget? {
    val parts = key?.split(':', limit = 3) ?: return null
    if (parts == listOf("local", "root")) return StorageTarget.MonicaLocal(null)
    val id = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 } ?: return null
    if (parts.size == 2 && parts[0] == "local") return StorageTarget.MonicaLocal(id)
    if (parts.size != 3) return null
    val path = parts[2].takeIf(String::isNotEmpty)
    return when (parts[0]) {
        "keepass" -> StorageTarget.KeePass(id, path)
        "mdbx" -> StorageTarget.Mdbx(id, path)
        "bitwarden" -> StorageTarget.Bitwarden(id, path)
        else -> null
    }
}

// Only observe registration metadata. Opening a draft must not open a native file or unlock a vault.
private fun PasswordDatabase.registeredLocation(target: StorageTarget?): Flow<StorageTarget?> = when (target) {
    null -> flowOf(null)
    is StorageTarget.MonicaLocal -> if (target.categoryId == null) flowOf(target) else
        categoryDao().getAllCategories().map { rows ->
            target.takeIf { rows.any { it.id == target.categoryId && it.isMonicaLocalCategory() } }
                ?: StorageTarget.MonicaLocal(null)
        }
    is StorageTarget.KeePass -> localKeePassDatabaseDao().getAllDatabases().map { rows ->
        target.takeIf { rows.any { it.id == target.databaseId } }
    }
    is StorageTarget.Mdbx -> localMdbxDatabaseDao().getAvailableDatabases().map { rows ->
        target.takeIf { rows.any { it.id == target.databaseId && it.isUsable } }
    }
    is StorageTarget.Bitwarden -> {
        val vault = bitwardenVaultDao().getVaultByIdFlow(target.vaultId)
        if (target.folderId == null) vault.map { row -> target.takeIf { row != null } }
        else combine(vault, bitwardenFolderDao().getFoldersByVaultFlow(target.vaultId)) { row, folders ->
            if (row == null) null else target.copy(folderId = target.folderId.takeIf { id ->
                folders.any { it.bitwardenFolderId == id }
            })
        }
    }
}
