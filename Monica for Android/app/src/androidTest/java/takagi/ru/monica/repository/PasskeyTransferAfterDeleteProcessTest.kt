package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.security.*
import takagi.ru.monica.viewmodel.PasskeyViewModel
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** The host force-stops the real app between each prepare/resume pair. */
class PasskeyTransferAfterDeleteProcessTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val db = PasswordDatabase.getDatabase(context)
    private val security = SecurityManager(context)
    private val sessions = Mdbx2VaultSessionExecutor(context, db.localMdbxDatabaseDao(), security)
    private fun marker(mode: String) = File(context.filesDir, "passkey-ar1-$mode.json")
    private fun authorize() {
        check(android.os.Process.myUid() / 100000 > 0)
        check(InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
    }
    private suspend fun head(id: Long) = sessions.withNativeReadVault(id) { _, vault ->
        MdbxOperationJournal.digest(vault.incrementalSyncCheckpoint().commitInventory.toString())
    }
    private suspend fun prepare(mode: String) {
        authorize(); check(!marker(mode).exists())
        val f = TransferFixture()
        f.passkeys.savePasskey(TargetedImportCoordinator.exchangeContent(f.decoded()).passkeys.single()
            .copy(id = 0, boundPasswordId = null, backupEligible = true, backupState = false))
        val local = f.importedKeys(ImportDestination.Local).single()
        val source = if (mode == "local") local else f.passkeys.transferToMdbx(local.id, f.mdbx().databaseId)
        val target = f.mdbx()
        val uri = StaleSizeContentProvider.uriFor(instrumentation.context, false)
        if (mode == "external") {
            val row = db.localMdbxDatabaseDao().getDatabaseById(source.mdbxDatabaseId!!)!!
            val portable = File(context.cacheDir, "ar1-external-seed-${UUID.randomUUID()}.mdbx")
            try {
                context.contentResolver.call(uri, "write-fault", "disabled", null)
                createPortableBackup(row.filePath, portable.path)
                context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> portable.inputStream().use { it.copyTo(out) } }
                db.localMdbxDatabaseDao().updateDatabase(row.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                    filePath = uri.toString(), workingCopyPath = row.filePath, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
            } finally { portable.delete() }
        }
        var reached = false
        val error = runCatching { PasskeyMdbxTransfer(context).transfer(source.id, target.databaseId, null, false) { stage ->
            if (stage == if (mode == "local") "source-room-committed" else "source-native-committed") {
                reached = true
                if (mode == "external") context.contentResolver.call(uri, "write-fault", "enabled", null)
                else error("Synthetic post-delete interruption")
            }
        } }.exceptionOrNull()
        assertTrue(reached); assertNotNull(error)
        val intent = PasskeyTransferIntentStore(db, security).find(PasskeyTransferIntent.key(source.id, target.databaseId, null, false))!!
        assertNotNull(intent.targetReceipt)
        if (mode == "local") {
            assertTrue(intent.localSourceDeleted); assertNull(db.passkeyDao().getPasskeyByRecordId(source.id))
        } else sessions.withNativeReadVault(source.mdbxDatabaseId!!) { _, vault ->
            assertTrue(vault.getObjectSummary(intent.sourceObjectId!!)!!.deleted)
        }
        val record = JSONObject().put("recordId", source.id).put("targetId", target.databaseId)
            .put("operationId", intent.operationId).put("objectId", intent.targetReceipt!!.verifiedTargets.keys.single())
            .put("sourceId", source.mdbxDatabaseId).put("sourceObjectId", intent.sourceObjectId)
            .put("targetHead", head(target.databaseId)).put("pid", android.os.Process.myPid())
            .put("credential", source.credentialId)
        source.mdbxDatabaseId?.let { record.put("sourceHead", head(it)) }
        marker(mode).writeText(record.toString())
        // Deliberately retain only synthetic state until the host resumes it in a new process.
    }
    private suspend fun resume(mode: String) {
        authorize(); val record = JSONObject(marker(mode).readText())
        assertNotEquals(record.getInt("pid"), android.os.Process.myPid())
        val targetId = record.getLong("targetId"); val recordId = record.getLong("recordId")
        if (mode == "external") context.contentResolver.call(StaleSizeContentProvider.uriFor(instrumentation.context, false), "write-fault", "disabled", null)
        val repository = PasskeyRepository(db.passkeyDao(), Mdbx2Repository(context, db.localMdbxDatabaseDao(), security), context)
        val manager = DatabaseManagerRepository(context)
        val location = DatabaseManagerLocation(ImportDestination(ImportDestinationKind.MDBX, targetId))
        assertTrue(manager.browse(location).pendingTransfer)
        if (mode == "external") manager.resumeFolderTransfer(location)
        else {
            val model = PasskeyViewModel(repository, strings = takagi.ru.monica.utils.StringResolver { _, _ -> "Synthetic failure" })
            try {
                val request = PasskeyEntry(id = recordId, credentialId = record.getString("credential"), rpId = "example.invalid",
                    rpName = "Synthetic recovery", userId = "", userName = "", userDisplayName = "", publicKey = "",
                    privateKeyAlias = "", mdbxDatabaseId = targetId)
                val result = model.transferPasskey(request, false)
                assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
                assertEquals(record.getString("objectId"), MdbxNativeReference.decode(result.getOrThrow().mdbxNativeRef)!!.objectId)
            } finally { model.viewModelScope.cancel() }
        }
        assertFalse(manager.browse(location).pendingTransfer)
        assertNull(db.passkeyDao().getPasskeyByRecordId(recordId))
        val intent = PasskeyTransferIntentStore(db, security).byOperation(record.getString("operationId"))!!
        assertEquals(record.getString("operationId"), intent.operationId); assertTrue(intent.completed)
        assertEquals(record.getString("targetHead"), head(targetId))
        val objects = Mdbx2Repository(context, db.localMdbxDatabaseDao(), security).nativeBrowser(targetId).objects
        assertEquals(setOf(record.getString("objectId")), objects.keys)
        if (mode != "local") assertEquals(record.getString("sourceHead"), head(record.getLong("sourceId")))
        if (mode == "external") {
            val uri = StaleSizeContentProvider.uriFor(instrumentation.context, false)
            val independent = File(context.cacheDir, "ar1-independent-${UUID.randomUUID()}.mdbx")
            try {
                context.contentResolver.openInputStream(uri)!!.use { input -> independent.outputStream().use { input.copyTo(it) } }
                openVault(independent.path, "Synthetic transfer fixture password", "ar1-independent").use {
                    assertTrue(it.getObjectSummary(record.getString("sourceObjectId"))!!.deleted)
                    val op = UUID.nameUUIDFromBytes("${intent.operationId}:delete:${intent.sourceId}".toByteArray()).toString()
                    assertNotNull(it.getOperationReceipt(op))
                }
            } finally { independent.delete() }
        }
        marker(mode).writeText(record.put("resumedPid", android.os.Process.myPid()).put("verified", true).toString())
    }

    @Test fun prepareLocal() = runBlocking { prepare("local") }
    @Test fun resumeLocal() = runBlocking { resume("local") }
    @Test fun prepareNative() = runBlocking { prepare("native") }
    @Test fun resumeNative() = runBlocking { resume("native") }
    @Test fun prepareExternalSource() = runBlocking { prepare("external") }
    @Test fun resumeExternalSource() = runBlocking { resume("external") }
}
