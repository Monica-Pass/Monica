package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.*
import takagi.ru.monica.security.*
import java.io.File
import java.util.UUID
import uniffi.mdbx_ffi.*

/** Host invokes prepare/resume in different real processes, only in the task-owned Android user. */
class PasskeyTransferRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = PasswordDatabase.getDatabase(context)
    private val security = SecurityManager(context)
    private val marker = File(context.filesDir, "passkey-transfer-process-fixture.json")
    private fun authorize() {
        check(android.os.Process.myUid()/100000 > 0)
        check(InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
    }
    private suspend fun seed(f: TransferFixture): PasskeyEntry {
        f.passkeys.savePasskey(TargetedImportCoordinator.exchangeContent(f.decoded()).passkeys.single()
            .copy(id=0, boundPasswordId=null, backupEligible=true, backupState=false, useCount=5))
        return f.importedKeys(ImportDestination.Local).single()
    }
    @Test fun prepareBeforeProcessDeath() = runBlocking {
        authorize(); check(!marker.exists())
        val f=TransferFixture(); val source=seed(f); val target=f.mdbx()
        assertTrue(runCatching { PasskeyMdbxTransfer(context).transfer(source.id,target.databaseId,null,false) {
            if(it=="target-committed") error("Synthetic interruption before projection")
        } }.isFailure)
        assertNotNull(db.passkeyDao().getPasskeyByRecordId(source.id))
        marker.writeText(JSONObject().put("recordId",source.id).put("target",target.databaseId)
            .put("objectId",f.mdbx.nativeBrowser(target.databaseId).objects.keys.single())
            .put("pid",android.os.Process.myPid()).put("publicKey",source.publicKey).toString())
        // Leave only this synthetic corpus for the next process; the host removes its owned user afterwards.
    }
    @Test fun resumeAfterProcessDeathAndOpenIndependentBackup() = runBlocking {
        authorize(); val data=JSONObject(marker.readText())
        assertNotEquals(data.getInt("pid"),android.os.Process.myPid())
        val sourceId=data.getLong("recordId"); val target=data.getLong("target")
        val result=PasskeyMdbxTransfer(context).transfer(sourceId,target,null,false)
        assertNull(db.passkeyDao().getPasskeyByRecordId(sourceId))
        assertEquals(data.getString("objectId"),MdbxNativeReference.decode(result.mdbxNativeRef)!!.objectId)
        val repository=Mdbx2Repository(context,db.localMdbxDatabaseDao(),security)
        assertEquals(setOf(data.getString("objectId")),repository.nativeBrowser(target).objects.keys)
        val row=db.localMdbxDatabaseDao().getDatabaseById(target)!!
        val backup=File(context.cacheDir,"passkey-transfer-independent-${UUID.randomUUID()}.mdbx")
        try {
            createPortableBackup(row.filePath,backup.path)
            openVault(backup.path,"Synthetic transfer fixture password","independent-backup-read").use { vault ->
                val raw=readMdbxNativeObject(vault,data.getString("objectId"))
                val payload=Json.parseToJsonElement(raw.payload).jsonObject
                val key=PasskeyPrivateKeySupport.decodeFlexiblePrivateKey(payload.getValue("private_key_alias").jsonPrimitive.content)!!
                try {
                    val material=CxfPasskeyMaterial.decode(key.pkcs8Bytes,-7)!!
                    assertTrue(CxfPasskeyMaterial.matchesPublicKey(material,java.util.Base64.getDecoder().decode(data.getString("publicKey"))))
                    assertEquals(5,payload.getValue("use_count").jsonPrimitive.int)
                } finally { key.pkcs8Bytes.fill(0) }
            }
        } finally { backup.delete() }
        marker.writeText(data.put("resumedPid",android.os.Process.myPid()).toString())
    }
    @Test fun externalPublicationFailureRetainsSourceAndRetryPublishesOneCredential() = runBlocking {
        authorize(); val f=TransferFixture(); val resolver=context.contentResolver
        val uri=StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context,false)
        val portable=File(context.cacheDir,"passkey-saf-seed-${UUID.randomUUID()}.mdbx")
        try {
            val key=seed(f); val target=f.mdbx(); val row=db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!
            resolver.call(uri,"write-fault","disabled",null)
            createPortableBackup(row.filePath,portable.path)
            resolver.openOutputStream(uri,"wt")!!.use { out -> portable.inputStream().use { it.copyTo(out) } }
            db.localMdbxDatabaseDao().updateDatabase(row.copy(sourceType=MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath=uri.toString(),workingCopyPath=row.filePath,lastSyncStatus=MdbxSyncStatus.IN_SYNC.name))
            resolver.call(uri,"write-fault","enabled",null)
            assertTrue(runCatching { f.passkeys.transferToMdbx(key.id,target.databaseId) }.isFailure)
            assertEquals(key,db.passkeyDao().getPasskeyByRecordId(key.id))
            assertTrue(f.importedKeys(target).isEmpty())
            resolver.call(uri,"write-fault","disabled",null)
            val moved=f.passkeys.transferToMdbx(key.id,target.databaseId)
            assertNull(db.passkeyDao().getPasskeyByRecordId(key.id))
            resolver.openInputStream(uri)!!.use { input -> portable.outputStream().use { input.copyTo(it) } }
            openVault(portable.path,"Synthetic transfer fixture password","saf-independent-read").use { vault ->
                assertEquals(1,readMdbxNativeBrowser(vault).objects.size)
                val raw=readMdbxNativeObject(vault,MdbxNativeReference.decode(moved.mdbxNativeRef)!!.objectId)
                f.assertKeySigns(Json.parseToJsonElement(raw.payload).jsonObject.getValue("private_key_alias").jsonPrimitive.content)
            }
        } finally {
            resolver.call(uri,"write-fault","disabled",null); resolver.delete(uri,null,null)
            portable.delete(); f.close()
        }
    }
}
