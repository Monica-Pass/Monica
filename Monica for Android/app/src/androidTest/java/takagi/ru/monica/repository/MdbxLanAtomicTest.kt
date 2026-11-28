package takagi.ru.monica.repository

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.lansync.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.security.MessageDigest
import java.util.UUID

class MdbxLanAtomicTest : MdbxAutofillFixture() {
    private fun repo() = Mdbx2Repository(context,database.localMdbxDatabaseDao(),security,
        database.passwordEntryDao(),database.secureItemDao(),database.customFieldDao())
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    private fun <T> read(f: Fixture, action: (MdbxVault) -> T): T {
        val v=openVault(f.file.path,vaultPassword,"lan-independent")
        return try { action(v) } finally { v.close() }
    }
    private fun data(bytes: ByteArray) = ExactJson.objectValue().put("entry_type","note").put("title","Synthetic LAN note").put("folder","")
        .put("payload",ExactJson.objectValue("""{"kind":"note","item_data":"{\"content\":\"synthetic\"}","future":$FUTURE}"""))
        .put("assets",ExactJson.arrayValue().put(ExactJson.objectValue().put("id",MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
            .put("file_name","synthetic.bin").put("media_type","application/octet-stream").put("size",bytes.size)))

    @Test fun folderObjectAndNineMiBAttachmentCommitOnceAndReplayAfterAcknowledgement() = runBlocking {
        unlock(); val f=fixture(); val repository=repo(); val id=UUID.randomUUID().toString()
        val bytes=ByteArray(9*1024*1024) { (it%251).toByte() }; val request=data(bytes)
        val folder=UUID.randomUUID().toString()
        request.put("folder_path",ExactJson.arrayValue().put(ExactJson.objectValue().put("id",folder).put("title","Atomic folder").put("parent",org.json.JSONObject.NULL)))
        val count=read(f) { it.diagnosticsSummary().commitCount }
        val saved=repository.applyDeviceSyncPassword(f.databaseId,null,id,null,false,request) { bytes.copyOf() }
        assertNotNull(saved)
        assertEquals(count+1uL,read(f) { it.diagnosticsSummary().commitCount })
        read(f) { v ->
            val item=v.getObject(folder,id)!!
            val actual=Json.parseToJsonElement(item.payloadJson).jsonObject.getValue("future").jsonObject
            val expected=Json.parseToJsonElement(FUTURE).jsonObject
            // serde_json may normalize exponent spelling (1e400 -> 1e+400).
            // Check the full-precision numeric value and every other opaque field.
            assertEquals(0,expected.getValue("huge").jsonPrimitive.content.toBigDecimal().compareTo(actual.getValue("huge").jsonPrimitive.content.toBigDecimal()))
            assertEquals(JsonObject(expected-"huge"),JsonObject(actual-"huge"))
            val file=v.listAttachments(folder,id).single { !it.deleted }
            assertArrayEquals(bytes,v.readAttachmentContent(file.attachmentId,64uL*1024uL*1024uL))
        }
        val again=repository.applyDeviceSyncPassword(f.databaseId,null,id,null,false,request) { error("Receipt replay must not reread assets") }
        assertEquals(saved!!.localId,again!!.localId)
        assertEquals(count+1uL,read(f) { it.diagnosticsSummary().commitCount })
        assertNull(MdbxOperationJournal(context,security,"device-sync").read(f.databaseId))
        bytes.fill(0)
    }

    @Test fun independentConcurrentWriteDuringAssetReadRejectsWholePlan() = runBlocking {
        unlock(); val f=fixture(); val id=UUID.randomUUID().toString(); val folder=UUID.randomUUID().toString()
        val bytes=byteArrayOf(1,2,3); val request=data(bytes).put("folder_path",ExactJson.arrayValue().put(
            ExactJson.objectValue().put("id",folder).put("title","Must not exist").put("parent",org.json.JSONObject.NULL)))
        val before=read(f) { it.diagnosticsSummary().commitCount }
        assertTrue(runCatching { repo().applyDeviceSyncPassword(f.databaseId,null,id,null,false,request) {
            read(f) { v -> v.executeWriteOperation(UUID.randomUUID().toString(),"independent-peer",listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(),"Peer"))) }
            bytes.copyOf()
        } }.isFailure)
        read(f) { v -> assertNull(v.getObjectSummary(id)); assertNull(v.getCollectionSummary(folder)); assertEquals(before+1uL,v.diagnosticsSummary().commitCount) }
        assertNull(MdbxOperationJournal(context,security,"device-sync").read(f.databaseId))
    }

    @Test fun lockingDuringAssetReadLeavesNoNativeCommitOrFolder() = runBlocking {
        unlock(); val f=fixture(); val id=UUID.randomUUID().toString(); val bytes=byteArrayOf(4)
        val entered=CompletableDeferred<Unit>(); val release=CompletableDeferred<Unit>()
        val before=read(f) { it.diagnosticsSummary().commitCount }
        val result=async(Dispatchers.IO) { runCatching { repo().applyDeviceSyncPassword(f.databaseId,null,id,null,false,data(bytes)) {
            entered.complete(Unit); release.await(); bytes.copyOf()
        } } }
        entered.await(); SessionManager.markLocked(); Mdbx2NativeReadSessions.updateForeground(false); release.complete(Unit)
        assertTrue(result.await().isFailure)
        read(f) { assertNull(it.getObjectSummary(id)); assertEquals(before,it.diagnosticsSummary().commitCount) }
    }

    @Test fun preparedIntentCanBeAbandonedButLegacyUnknownIntentIsRetained() = runBlocking {
        unlock(); val f=fixture(); val journal=MdbxOperationJournal(context,security,"device-sync")
        val sessions=Mdbx2VaultSessionExecutor(context,database.localMdbxDatabaseDao(),security)
        journal.withLock(f.databaseId) { sessions.withMutatingVault(f.databaseId) { source,vault ->
            val pending=MdbxOperationJournal.Pending(MdbxOperationJournal.source(source),vault.info().vaultId,"old",UUID.randomUUID().toString(),emptyList(),"revision","commands")
            journal.writePrepared(f.databaseId,pending)
            assertNull(journal.readForWrite(f.databaseId)); assertNull(journal.read(f.databaseId))
            journal.write(f.databaseId,pending)
            assertEquals(pending,journal.readForWrite(f.databaseId))
        } }
    }

    @Test fun exactJsonNormalizesAndCopiesOpaqueNumbersWithoutCoercion() {
        val source=ExactJson.objectValue("""{"kind":"note","item_data":"{}","future":$FUTURE}""")
        val normalized=DeviceVaultShape.normalize(source,"note","","note")
        val restored=DeviceVaultShape.applyNative(ExactJson.objectValue(normalized.toString()),null,UUID.randomUUID().toString(),null)
        assertEquals(Json.parseToJsonElement(FUTURE),Json.parseToJsonElement(restored.toString()).jsonObject["future"])
        assertEquals(9007199254740993L,ExactJson.objectValue("""{"n":9007199254740993}""").getLong("n"))
    }

    companion object {
        private const val FUTURE = """{"big":123456789012345678901234567890,"decimal":1.2345678901234567890123456789,"huge":1e400,"marker":{"${'$'}serde_json::private::Number":"123"},"raw":{"${'$'}serde_json::private::RawValue":"[false]"}}"""
    }
}
