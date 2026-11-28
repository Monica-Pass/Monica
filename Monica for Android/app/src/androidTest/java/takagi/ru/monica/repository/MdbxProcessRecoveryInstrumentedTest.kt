package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import java.io.File
import java.util.UUID
import uniffi.mdbx_ffi.openVault

/** Invoke each setup/verify in a separate real process. No teardown removes the recovery corpus. */
class MdbxProcessRecoveryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val security = SecurityManager(context)
    private val db = PasswordDatabase.getDatabase(context)
    private val dao = db.localMdbxDatabaseDao()
    private val repo get() = Mdbx2Repository(context, dao, security)
    private val password = "Batch328-synthetic-master!"
    private val nativePassword = "Mdbx-source328-synthetic!"
    private val uri get() = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
    private fun marker(kind: String) = File(context.filesDir, "mdbx-process-$kind.json")
    private fun authorize() {
        val user = android.os.Process.myUid() / 100000
        check(user == 15 && InstrumentationRegistry.getArguments().getString("autofillBatchUser") == user.toString())
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
    }
    private suspend fun create(): Long {
        val file = repo.createInitializedVaultFile(MdbxTigaMode.MULTI, nativePassword)
        return dao.insertDatabase(LocalMdbxDatabase(name = "Owned process recovery", filePath = file.path,
            storageLocation = MdbxStorageLocation.INTERNAL.name, sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
            engineType = MdbxEngineType.RUST_MDBX2.name, tigaMode = MdbxTigaMode.MULTI.name,
            encryptedPassword = security.encryptData(nativePassword)))
    }
    @Test fun preparePublicationBeforeForceStop() = runBlocking {
        authorize(); check(!marker("publication").exists())
        val id = create(); val row = dao.getDatabaseById(id)!!
        val backup = File(context.cacheDir, "process-seed-${UUID.randomUUID()}.mdbx")
        try {
            uniffi.mdbx_ffi.createPortableBackup(row.filePath, backup.path)
            context.contentResolver.call(uri, "write-fault", "disabled", null)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> backup.inputStream().use { it.copyTo(output) } }
        } finally { backup.delete() }
        dao.updateDatabase(row.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name, workingCopyPath = row.filePath,
            filePath = uri.toString(), lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
        val objectId = repo.saveNativeObjectLocally(id, null, "Before process death", "login",
            """{"username":"synthetic","password_plain":"synthetic-secret","future":{"n":9007199254740993}}""")
        assertTrue(runCatching { MdbxExternalPublicationQueue(context, dao, security).flush(id) {
            if (it == "published") error("Synthetic death boundary after external write")
        } }.isFailure)
        assertNotNull(MdbxPublicationState(context, security).read(dao.getDatabaseById(id)!!)!!.batch)
        marker("publication").writeText(JSONObject().put("database", id).put("object", objectId)
            .put("pid", android.os.Process.myPid()).toString())
        SessionManager.markLocked(); Mdbx2NativeReadSessions.updateForeground(false)
    }
    @Test fun recoverPublicationAfterForceStop() = runBlocking {
        authorize(); val data = JSONObject(marker("publication").readText())
        assertNotEquals(data.getInt("pid"), android.os.Process.myPid())
        val id = data.getLong("database")
        assertTrue(MdbxExternalPublicationQueue(context, dao, security).flush(id))
        assertEquals(MdbxSyncStatus.IN_SYNC.name, dao.getDatabaseById(id)!!.lastSyncStatus)
        assertNull(MdbxPublicationState(context, security).read(dao.getDatabaseById(id)!!)!!.batch)
        val readback = File(context.cacheDir, "process-readback-${UUID.randomUUID()}.mdbx")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> readback.outputStream().use { input.copyTo(it) } }
            val vault = openVault(readback.path, nativePassword, "process-recovery-readback")
            try {
                val browser = readMdbxNativeBrowser(vault)
                assertEquals(setOf(data.getString("object")), browser.objects.keys)
                assertTrue(readMdbxNativeObject(vault, data.getString("object")).payload.contains("9007199254740993"))
            } finally { vault.close() }
        } finally { readback.delete() }
        marker("publication").writeText(data.put("recoveredPid", android.os.Process.myPid()).toString())
        SessionManager.markLocked(); Mdbx2NativeReadSessions.updateForeground(false)
    }
    @Test fun prepareDeletedTreeBeforeForceStop() = runBlocking {
        authorize(); check(!marker("tree").exists())
        val source = create(); val target = create()
        val root = repo.createFolder(source, "Moved folder", null).folderId
        repo.createFolder(source, "Empty child", root)
        val objectId = repo.saveNativeObject(source, null, "Transferred", "login",
            """{"username":"synthetic","password_plain":"synthetic-tree","future":9007199254740993}""", targetCollectionId = root)
        assertTrue(runCatching { repo.managerTree.transfer(source, root, repo.getCurrentHeadCommitId(source)!!,
            target, null, false, afterStep = { if (it == "source-deleted") error("Synthetic death before final acknowledgement") }) }.isFailure)
        assertFalse(repo.nativeBrowser(source).nodes.any { it.id == root })
        assertTrue(repo.managerTree.hasPending(target))
        marker("tree").writeText(JSONObject().put("source", source).put("target", target).put("root", root)
            .put("object", objectId).put("pid", android.os.Process.myPid()).toString())
        SessionManager.markLocked(); Mdbx2NativeReadSessions.updateForeground(false)
    }
    @Test fun recoverDeletedTreeAfterForceStop() = runBlocking {
        authorize(); val data = JSONObject(marker("tree").readText())
        assertNotEquals(data.getInt("pid"), android.os.Process.myPid())
        val target = data.getLong("target")
        assertTrue(repo.managerTree.hasPending(target)); repo.managerTree.resume(target)
        assertFalse(repo.managerTree.hasPending(target))
        assertTrue(repo.nativeObject(target, data.getString("object")).payload.contains("9007199254740993"))
        val browser = repo.nativeBrowser(target)
        assertEquals(1, browser.nodes.count { it.name == "Moved folder" })
        assertEquals(1, browser.nodes.count { it.name == "Empty child" })
        assertFalse(repo.nativeBrowser(data.getLong("source")).nodes.any { it.id == data.getString("root") })
        marker("tree").writeText(data.put("recoveredPid", android.os.Process.myPid()).toString())
        SessionManager.markLocked(); Mdbx2NativeReadSessions.updateForeground(false)
    }
}
