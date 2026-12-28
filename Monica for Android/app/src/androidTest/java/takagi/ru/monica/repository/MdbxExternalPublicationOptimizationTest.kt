package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

class MdbxExternalPublicationOptimizationTest : MdbxAutofillFixture() {
    private fun repository() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security)
    private val uri get() = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    private suspend fun register(f: Fixture) {
        val original = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        database.localMdbxDatabaseDao().updateDatabase(original.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
            filePath = uri.toString(), workingCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
    }
    private fun initial(f: Fixture, snapshot: File) {
        context.contentResolver.call(uri, "write-fault", "disabled", null)
        createPortableBackup(f.file.path, snapshot.path)
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> snapshot.inputStream().use { it.copyTo(out) } }
    }
    private suspend fun save(f: Fixture, label: String): String = repository().saveNativeObject(f.databaseId,
        null, label, "login", LOGIN, targetCollectionId = f.folderId)
    private fun verifyPublished(ids: List<String>) {
        val readback = File(context.cacheDir, "optimization-readback-${UUID.randomUUID()}.mdbx")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> readback.outputStream().use { input.copyTo(it) } }
            val native = openVault(readback.path, vaultPassword, "independent-published-verifier")
            try { ids.forEach { assertNotNull(native.getObjectSummary(it)) } } finally { native.close() }
        } finally { listOf(readback, File(readback.path + "-wal"), File(readback.path + "-shm")).forEach { it.delete() } }
    }

    @Test fun projectionRecognizesOnlyAnIsolatedPasswordInsert() = runBlocking {
        unlock()
        val f = fixture(mode = MdbxTigaMode.MULTI)
        val dao = database.passwordEntryDao()
        val draft = PasswordEntry(title = "New", username = "", website = "", password = "",
            mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId)
        val before = MdbxProjectionRevisionGate.stamp(database)
        val id = dao.insertPasswordEntry(draft)
        val inserted = MdbxProjectionRevisionGate.stamp(database)
        assertEquals(id, inserted.singleInsertSince(before))
        assertNull(inserted.singleInsertSince(before.copy(connection = before.connection + 1)))
        assertNull(inserted.singleInsertSince(before.copy(externalWrites = before.externalWrites + 1)))
        dao.updatePasswordEntry(draft.copy(id = id, title = "Edited"))
        val edited = MdbxProjectionRevisionGate.stamp(database)
        assertNull(edited.singleInsertSince(inserted))
        assertNull(edited.singleInsertSince(before))
        dao.insertPasswordEntry(draft.copy(title = "Another"))
        assertNull(MdbxProjectionRevisionGate.stamp(database).singleInsertSince(inserted))
    }

    @Test fun samePathRollbackMustMergePublishedCommitsAgain() = runBlocking {
        unlock(); val f = fixture(mode = MdbxTigaMode.MULTI)
        val rollback = File(context.cacheDir, "optimization-rollback-${UUID.randomUUID()}.mdbx")
        try {
            initial(f, rollback); register(f)
            val first = save(f, "Before rollback one")
            val second = save(f, "Before rollback two")
            Mdbx2NativeReadSessions.clear()
            val identity = java.nio.file.Files.readAttributes(f.file.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey()
            // Deliberately overwrite the same inode, defeating a path/file-key-only cache.
            File(f.file.path + "-wal").delete(); File(f.file.path + "-shm").delete()
            rollback.inputStream().use { input -> f.file.outputStream().use { input.copyTo(it) } }
            assertEquals(identity, java.nio.file.Files.readAttributes(f.file.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey())
            val after = save(f, "After rollback")
            verifyPublished(listOf(first, second, after))
        } finally { Mdbx2NativeReadSessions.clear(); rollback.delete(); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun independentCopiesOfSameVaultAndUriPreserveBothWriters() = runBlocking {
        unlock(); val first = fixture(mode = MdbxTigaMode.MULTI); val other = fixture(mode = MdbxTigaMode.MULTI)
        val snapshot = File(context.cacheDir, "optimization-fork-${UUID.randomUUID()}.mdbx")
        try {
            initial(first, snapshot)
            snapshot.inputStream().use { input -> other.file.outputStream().use { input.copyTo(it) } }
            val second = other.copy(folderId = first.folderId, objectId = first.objectId)
            register(first); register(second)
            val ids = listOf(save(first, "Writer A1"), save(first, "Writer A2"),
                save(second, "Writer B1"), save(first, "Writer A3"), save(second, "Writer B2"))
            verifyPublished(ids)
        } finally { Mdbx2NativeReadSessions.clear(); snapshot.delete(); context.contentResolver.delete(uri, null, null) }
    }
}
