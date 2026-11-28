package takagi.ru.monica.credentialexchange

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.*
import uniffi.mdbx_ffi.*

class MdbxImportProcessRecoveryTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val marker get()=File(context.filesDir,"mdbx-import-process-332.json")
    private fun authorize(): SecurityManager {
        val user=android.os.Process.myUid()/100000
        check(user>0 && InstrumentationRegistry.getArguments().getString("autofillBatchUser")==user.toString())
        return SecurityManager(context).also {
            val master="Batch328-synthetic-master!"
            if(!it.isMasterPasswordSet()) check(it.setMasterPassword(master))
            check(it.unlockVaultWithPassword(master)); SessionManager.attachAppContext(context)
            SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        }
    }
    @Test fun prepareImportInterruption(): Unit = runBlocking {
        authorize(); check(!marker.exists())
        val f=TransferFixture(); val target=f.mdbx()
        val record=requireNotNull(f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId))
        val writer=ImportDestinationWriter(context,target,f.passwords,f.secureItems,TransferProgressReporter { value ->
            if(value.phase==TransferPhase.WRITING && value.completed>0) {
                marker.writeText(buildJsonObject {
                    put("pid",android.os.Process.myPid());put("databaseId",target.databaseId)
                    put("path",record.filePath);put("root",f.root.path)
                }.toString())
                CountDownLatch(1).await(120,TimeUnit.SECONDS)
                error("Driver did not stop the process after the committed batch")
            }
        })
        writer.validate()
        repeat(130) { writer.insertPassword(PasswordEntry(title="${f.prefix}-$it",username="synthetic",website="",
            password=f.security.encryptData("original"))) }
        writer.finish()
        error("The driver must interrupt this instrumentation")
    }
    @Test fun resumeImportInNewProcess() = runBlocking {
        val security=authorize();val state=Json.parseToJsonElement(marker.readText()).jsonObject
        assertNotEquals(state.getValue("pid").jsonPrimitive.int,android.os.Process.myPid())
        val id=state.getValue("databaseId").jsonPrimitive.long
        val path=state.getValue("path").jsonPrimitive.content
        val store=MdbxImportResumeStore(context); val intent=store.list(id).single()
        assertEquals(64,intent.committedPasswords.size)
        val before=openVault(path,"Synthetic transfer fixture password","process-import-peer").use { vault ->
            val entry=readMdbxNativeBrowser(vault).objects.values.first()
            vault.executeWriteOperation(UUID.randomUUID().toString(),"peer after process stop",listOf(
                MdbxWriteCommand.UpdateEntry(entry.id,entry.collectionId,"login","peer survives restart",
                    "{\"password_plain\":\"peer\",\"future\":900719925474099312345}")))
            entry.id to vault.diagnosticsSummary().commitCount
        }
        ImportDestinationWriter.resumePending(context,id)
        openVault(path,"Synthetic transfer fixture password","process-import-observer").use { vault ->
            assertEquals(130,readMdbxNativeBrowser(vault).objects.size)
            assertEquals(before.second+2uL,vault.diagnosticsSummary().commitCount)
            assertEquals("peer survives restart",requireNotNull(vault.getObjectSummary(before.first)).title)
            assertTrue(readMdbxNativeObject(vault,before.first).payload.contains("900719925474099312345"))
        }
        assertTrue(store.list(id).isEmpty())
        val db=PasswordDatabase.getDatabase(context)
        intent.passwords.forEach { db.passwordEntryDao().deletePasswordEntryById(it) }
        val journal=MdbxOperationJournal(context,security,"import")
        journal.read(id)?.let { journal.complete(id,it.operationId) }
        db.localMdbxDatabaseDao().deleteDatabaseById(id)
        Mdbx2Repository(context,db.localMdbxDatabaseDao(),security).deleteOwnedVaultFile(File(path))
        File(state.getValue("root").jsonPrimitive.content).delete();marker.delete()
        Mdbx2NativeReadSessions.updateForeground(false);SessionManager.markLocked()
    }
}
