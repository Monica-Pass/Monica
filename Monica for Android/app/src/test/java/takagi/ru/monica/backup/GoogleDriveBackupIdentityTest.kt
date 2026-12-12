package takagi.ru.monica.backup

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.utils.DriveItem

class GoogleDriveBackupIdentityTest {
    private val hash = "01".repeat(32)
    private val location = GoogleBackupLocation("a@example.invalid", "opaque-folder", "/Docs")
    private val item = DriveItem("opaque-file", "backup_permanent.enc.zip", false, 23L, 123L, "2",
        GoogleBackupIdentity.marker(hash), null, listOf("opaque-folder"), hash)

    @Test fun namesDoNotEstablishOwnershipOrAddressFiles() {
        val first = item.backupIn(location)!!
        val second = item.copy(id = "other-id").backupIn(location)!!
        assertEquals(first.file.name, second.file.name)
        assertNotEquals(first.file.path, second.file.path)
        assertNull(item.copy(kind = null).backupIn(location))
        assertNull(item.copy(kind = "mdbx").backupIn(location))
        assertNull(item.copy(folder = true).backupIn(location))
        assertNotEquals(first.location, item.backupIn(location.copy(account = "b@example.invalid"))!!.location)
    }

    @Test fun aTruncatedOrReplacedArchiveIsNotARestorableGeneration() {
        assertNull(item.copy(size = null).backupIn(location))
        assertNull(item.copy(size = 0).backupIn(location))
        assertNull(item.copy(sha256 = null).backupIn(location))
        assertNull(item.copy(sha256 = "ab".repeat(32)).backupIn(location))
        assertNull(item.copy(kind = "backup-v1:" + hash.dropLast(1)).backupIn(location))
        assertEquals(hash, item.copy(name = "renamed").backupIn(location)!!.sha)
    }
}
