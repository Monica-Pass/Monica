package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.BuildConfig
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.resolvedActiveFilePath
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** Compile the same fixture against each app; seed only on the retained signed 331 Release. */
class MdbxReleaseNativeContinuityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val security = SecurityManager(context)
    private val db = PasswordDatabase.getDatabase(context)
    private val root = File(context.filesDir, "recovery-upgrade-corpus")
    private val marker = File(root, "mdbx-forward.json")
    private val password = "Synthetic-upgrade-corpus-316!"
    private val payload = """{"username":"forward-user","password_plain":"synthetic-forward-secret","future_extension":{"number":9007199254740993,"array":[true,null,"保留"]}}"""
    private fun authorize() {
        check(InstrumentationRegistry.getArguments().getString("isolatedRecoveryUser") == "yes")
        check(android.os.Process.myUid() / 100000 == 15)
        assertFalse(BuildConfig.DEBUG)
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        Mdbx2NativeRuntime.ensureLoaded()
    }
    @Test fun seedForwardDataOnOldRelease() = runBlocking {
        authorize(); check(BuildConfig.VERSION_NAME.startsWith("1.0.331")); check(!marker.exists())
        val prior = JSONObject(File(root, "native.json").readText())
        val id = prior.getLong("databaseId")
        val row = db.localMdbxDatabaseDao().getDatabaseById(id)!!
        val folder = UUID.randomUUID().toString(); val objectId = UUID.randomUUID().toString(); val operation = UUID.randomUUID().toString()
        val vault = openVault(row.resolvedActiveFilePath(), password, "release-forward-seed")
        try {
            vault.executeWriteOperation(operation, "old-release-forward-corpus", listOf(
                MdbxWriteCommand.CreateProject(folder, "Forward folder"),
                MdbxWriteCommand.CreateEntry(objectId, folder, "login", "Forward login", payload)))
            vault.createBackup(File(root, "old-native-backup.mdbx").path)
            marker.writeText(JSONObject().put("databaseId", id).put("folder", folder).put("objectId", objectId)
                .put("operation", operation).put("seedHead", vault.listBranches().first { it.branchName == "main" }.headCommitId)
                .put("vaultId", vault.info().vaultId).put("seedPid", android.os.Process.myPid()).toString())
        } finally { vault.close() }
    }
    @Test fun verifyAfterUpgradeAndWrite() = runBlocking {
        authorize(); check(BuildConfig.VERSION_NAME.startsWith("1.0.332"))
        val data = JSONObject(marker.readText()); assertNotEquals(data.getInt("seedPid"), android.os.Process.myPid())
        val repository = Mdbx2Repository(context, db.localMdbxDatabaseDao(), security)
        val id = data.getLong("databaseId"); val objectId = data.getString("objectId")
        val detail = repository.nativeObject(id, objectId)
        assertEquals(Json.parseToJsonElement(payload), Json.parseToJsonElement(detail.payload))
        assertEquals(objectId, repository.saveNativeObject(id, detail, "Edited after actual R8 upgrade", "login", detail.payload))
        val newId = repository.saveNativeObject(id, null, "New after R8 upgrade", "login",
            """{"username":"new","password_plain":"synthetic-new"}""", targetCollectionId = data.getString("folder"))
        data.put("newId", newId).put("upgradedPid", android.os.Process.myPid()); marker.writeText(data.toString())
        verifyNative(data)
    }
    @Test fun coldReopenRetainsUnknownFieldsHistoryAndOldBackup() = runBlocking {
        authorize(); val data = JSONObject(marker.readText())
        assertNotEquals(data.getInt("upgradedPid"), android.os.Process.myPid())
        verifyNative(data)
        val backup = openVault(File(root, "old-native-backup.mdbx").path, password, "release-backup-read")
        try {
            assertEquals(Json.parseToJsonElement(payload), Json.parseToJsonElement(backup.getObject(data.getString("folder"), data.getString("objectId"))!!.payloadJson))
            assertNull(backup.getObjectSummary(data.getString("newId")))
        } finally { backup.close() }
    }
    private suspend fun verifyNative(data: JSONObject) {
        val row = db.localMdbxDatabaseDao().getDatabaseById(data.getLong("databaseId"))!!
        Mdbx2NativeReadSessions.clear()
        val vault = openVault(row.resolvedActiveFilePath(), password, "release-cold-read")
        try {
            assertEquals(data.getString("vaultId"), vault.info().vaultId)
            assertEquals(Json.parseToJsonElement(payload), Json.parseToJsonElement(vault.getObject(data.getString("folder"), data.getString("objectId"))!!.payloadJson))
            assertNotNull(vault.getCommitHistory(data.getString("seedHead")))
            assertNotNull(vault.getObjectSummary(data.getString("newId")))
        } finally { vault.close() }
    }
}
