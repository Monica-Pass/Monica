package takagi.ru.monica.ui.screens

import kotlinx.coroutines.flow.combine
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.model.StorageTarget

/** Registered roots only. Listing choices never opens a file or unlocks a vault. */
internal data class AllCreateDatabaseRegistrations(
    val mdbx: List<LocalMdbxDatabase>,
    val keepass: List<LocalKeePassDatabase>,
    val bitwarden: List<BitwardenVault>,
) {
    // Monica Local is always available.
    val hasMultiple: Boolean get() = mdbx.isNotEmpty() || keepass.isNotEmpty() || bitwarden.isNotEmpty()

    fun contains(target: StorageTarget): Boolean = when (target) {
        is StorageTarget.MonicaLocal -> target.categoryId == null
        is StorageTarget.Mdbx -> target.folderId == null && mdbx.any { it.id == target.databaseId }
        is StorageTarget.KeePass -> target.groupPath == null && keepass.any { it.id == target.databaseId }
        is StorageTarget.Bitwarden -> target.folderId == null && bitwarden.any { it.id == target.vaultId }
    }
}

internal fun PasswordDatabase.allCreateDatabaseRegistrations() = combine(
    localMdbxDatabaseDao().getAvailableDatabases(),
    localKeePassDatabaseDao().getAllDatabases(),
    bitwardenVaultDao().getAllVaultsFlow(),
) { mdbx, keepass, bitwarden ->
    AllCreateDatabaseRegistrations(mdbx.filter { it.isUsable }, keepass, bitwarden)
}
