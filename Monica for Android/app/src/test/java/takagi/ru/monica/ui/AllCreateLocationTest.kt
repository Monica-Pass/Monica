package takagi.ru.monica.ui

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.utils.decodeCreateLocation
import takagi.ru.monica.viewmodel.CategoryFilter

class AllCreateLocationTest {
    @Test fun remembersTheFullPrimaryLocationAcrossAllFourStores() {
        val locations = listOf(StorageTarget.MonicaLocal(null), StorageTarget.MonicaLocal(8),
            StorageTarget.KeePass(8, "家庭/邮箱:工作"), StorageTarget.Mdbx(8, "a:b"),
            StorageTarget.Bitwarden(8, "folder-a"), StorageTarget.Bitwarden(8, null))
        for (location in locations) assertEquals(location, decodeCreateLocation(location.stableKey))
        for (key in listOf(null, "", "local", "local:-1", "keepass:root:", "mdbx:2", "unknown:1:", "local:1:2")) {
            assertNull(decodeCreateLocation(key))
        }
    }

    @Test fun aggregateUsesTheChosenLocationButAConcreteViewKeepsItsOwn() {
        val location = StorageTarget.Mdbx(17, "folder:2")
        for (wideOrTabbed in listOf(false, true)) {
            assertEquals(NewItemStorageDefaults(mdbxDatabaseId = 17, mdbxFolderId = "folder:2", explicit = true),
                aggregateCreateDefaults(CategoryFilter.All, wideOrTabbed, location))
            assertEquals(NewItemStorageDefaults(explicit = true),
                aggregateCreateDefaults(CategoryFilter.Local, wideOrTabbed, location))
            val other = aggregateCreateDefaults(CategoryFilter.BitwardenFolderFilter("other", 2), wideOrTabbed, location)
            assertEquals(2L, other.bitwardenVaultId)
            assertEquals("other", other.bitwardenFolderId)
            assertNull(other.mdbxDatabaseId)
        }
    }
}
