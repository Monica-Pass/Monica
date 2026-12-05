package takagi.ru.monica.repository

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Date
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

/** Two separate instrumentations, with an actual force-stop after the committed marker. */
class MdbxNativeProcessRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val marker get() = File(context.filesDir, "mdbx-native-recovery-332.json")
    private val nativeFile get() = File(context.filesDir, "mdbx-native-recovery-332.mdbx")
    private val roomName = "mdbx-native-recovery-332.db"
    private val password = "Mdbx-process332-synthetic!"

    private fun authorize(): SecurityManager {
        val user = android.os.Process.myUid() / 100000
        check(user > 0 && InstrumentationRegistry.getArguments().getString("autofillBatchUser") == user.toString())
        return SecurityManager(context).also {
            val master = "Batch328-synthetic-master!"
            if (!it.isMasterPasswordSet()) check(it.setMasterPassword(master))
            check(it.unlockVaultWithPassword(master))
            SessionManager.attachAppContext(context)
            SessionManager.markUnlocked()
            Mdbx2NativeReadSessions.updateForeground(true)
            Mdbx2NativeRuntime.ensureLoaded()
        }
    }

    private fun draft(databaseId: Long, folder: String) = SecureItem(itemType = ItemType.NOTE,
        title = "Interrupted native save", itemData = """{"content":"synthetic original"}""",
        createdAt = Date(1700000000000), updatedAt = Date(1700000000000),
        mdbxDatabaseId = databaseId, mdbxFolderId = folder)

    @Test fun prepareCommittedProjectionInterruption(): Unit = runBlocking {
        val security = authorize()
        check(!marker.exists() && !nativeFile.exists()) { "Recovery fixture already exists; preserve it" }
        val db = Room.databaseBuilder(context, PasswordDatabase::class.java, roomName).build()
        val folder = UUID.randomUUID().toString()
        val vault = createVaultWithTigaMode(nativeFile.path, password, "process-before", uniffi.mdbx_ffi.MdbxTigaMode.SKY)
        try { vault.executeWriteOperation(UUID.randomUUID().toString(), "fixture", listOf(MdbxWriteCommand.CreateProject(folder, "Synthetic"))) }
        finally { vault.close() }
        val databaseId = db.localMdbxDatabaseDao().insertDatabase(LocalMdbxDatabase(name = "Synthetic process recovery",
            filePath = nativeFile.path, encryptedPassword = security.encryptData(password),
            storageLocation = MdbxStorageLocation.INTERNAL.name, sourceType = MdbxSourceType.LOCAL_INTERNAL.name,
            engineType = MdbxEngineType.RUST_MDBX2.name, tigaMode = takagi.ru.monica.data.MdbxTigaMode.SKY.name))
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER process_projection_fail BEFORE INSERT ON secure_items BEGIN SELECT RAISE(ABORT, 'synthetic projection interruption'); END")
        assertTrue(runCatching { MdbxNativeSecureEditor(context, db, security).save(listOf(draft(databaseId, folder))) }.isFailure)
        val pending = requireNotNull(MdbxOperationJournal(context, security).read(databaseId))
        val committed = openVault(nativeFile.path, password, "process-observer")
        try {
            assertNotNull(committed.getOperationReceipt(pending.operationId))
            marker.writeText(buildJsonObject {
                put("pid", android.os.Process.myPid()); put("databaseId", databaseId); put("folder", folder)
                put("objectId", pending.targets.single().objectId); put("operationId", pending.operationId)
                put("commits", committed.diagnosticsSummary().commitCount.toString())
            }.toString())
        } finally { committed.close() }
        // The driver kills this exact target process after reading the durable marker.
        check(!CountDownLatch(1).await(120, TimeUnit.SECONDS))
        error("Driver did not interrupt the process at the committed marker")
    }

    @Test fun reopenAfterProcessInterruption() = runBlocking {
        val security = authorize()
        val state = Json.parseToJsonElement(marker.readText()).jsonObject
        assertNotEquals(state.getValue("pid").jsonPrimitive.int, android.os.Process.myPid())
        val databaseId = state.getValue("databaseId").jsonPrimitive.long
        val folder = state.getValue("folder").jsonPrimitive.content
        val objectId = state.getValue("objectId").jsonPrimitive.content
        val db = Room.databaseBuilder(context, PasswordDatabase::class.java, roomName).build()
        try {
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER process_projection_fail")
            val peer = openVault(nativeFile.path, password, "process-peer")
            val count = try {
                peer.executeWriteOperation(UUID.randomUUID().toString(), "later-peer-edit", listOf(
                    MdbxWriteCommand.UpdateEntry(objectId, folder, "note", "Later peer edit",
                        """{"item_data":"{\"content\":\"synthetic peer\"}","future":900719925474099312345}""")))
                peer.diagnosticsSummary().commitCount
            } finally { peer.close() }
            val recovered = MdbxNativeSecureEditor(context, db, security).save(listOf(draft(databaseId, folder))).single()
            assertEquals("Later peer edit", recovered.title)
            assertEquals(objectId, MdbxNativeReference.decode(recovered.mdbxNativeRef)!!.objectId)
            assertEquals(1, db.secureItemDao().getByMdbxDatabaseIdSync(databaseId).size)
            assertNull(MdbxOperationJournal(context, security).read(databaseId))
            val reopened = openVault(nativeFile.path, password, "process-final")
            try {
                assertEquals(count, reopened.diagnosticsSummary().commitCount)
                val payload = Json.parseToJsonElement(readMdbxNativeObject(reopened, objectId).payload).jsonObject
                assertEquals("900719925474099312345", payload.getValue("future").jsonPrimitive.content)
            } finally { reopened.close() }
        } finally { db.close() }
        marker.delete()
        context.deleteDatabase(roomName)
        listOf(nativeFile, File(nativeFile.path + "-wal"), File(nativeFile.path + "-shm")).forEach { it.delete() }
        Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
    }
}
