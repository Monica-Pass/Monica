package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.security.*
import uniffi.mdbx_ffi.*
import java.util.UUID

class PasskeyTransferRecoveryGuardsTest {
    private suspend fun fixture(block: suspend (TransferFixture, PasskeyEntry) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(android.os.Process.myUid() / 100000 > 0)
        check(InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        val security = SecurityManager(context)
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = TransferFixture()
        try {
            f.passkeys.savePasskey(TargetedImportCoordinator.exchangeContent(f.decoded()).passkeys.single()
                .copy(id = 0, boundPasswordId = null, backupEligible = true, backupState = false))
            block(f, f.importedKeys(ImportDestination.Local).single())
        } finally { f.close() }
    }
    private suspend fun interrupt(f: TransferFixture, source: PasskeyEntry, target: Long, stage: String) {
        val result = runCatching { PasskeyMdbxTransfer(f.context).transfer(source.id, target, null, false) {
            if (it == stage) error("Synthetic recovery boundary")
        } }
        assertEquals("Synthetic recovery boundary", result.exceptionOrNull()?.message)
    }
    @Test fun independentlyEditedNativeSourceRefreshesProjectionBeforeIntent() = runBlocking { fixture { f, local ->
        val sourceDb = f.mdbx(); val target = f.mdbx()
        val source = f.passkeys.transferToMdbx(local.id, sourceDb.databaseId)
        val detail = f.mdbx.nativeObject(sourceDb.databaseId, MdbxNativeReference.decode(source.mdbxNativeRef)!!.objectId)
        val payload = JsonObject(Json.parseToJsonElement(detail.payload).jsonObject + ("notes" to JsonPrimitive("Native edit before transfer"))).toString()
        f.mdbx.saveNativeObject(sourceDb.databaseId, detail, detail.summary.title, "passkey", payload)
        assertNotEquals("Native edit before transfer", f.db.passkeyDao().getPasskeyByRecordId(source.id)!!.notes)
        val moved = f.passkeys.transferToMdbx(source.id, target.databaseId)
        assertEquals("Native edit before transfer", moved.notes)
        assertTrue(f.mdbx.nativeBrowser(sourceDb.databaseId).objects.isEmpty())
    } }
    @Test fun restoredLocalSourceRejectsOldDeletionReceipt() = runBlocking { fixture { f, source ->
        val target = f.mdbx()
        interrupt(f, source, target.databaseId, "source-room-committed")
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        f.db.passkeyDao().insertCopy(source)
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId) }.isFailure)
        assertEquals(source, f.db.passkeyDao().getPasskeyByRecordId(source.id))
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
    } }
    @Test fun restoredNativeSourceRejectsOldDeletionReceipt() = runBlocking { fixture { f, local ->
        val sourceDb = f.mdbx(); val target = f.mdbx(); val source = f.passkeys.transferToMdbx(local.id, sourceDb.databaseId)
        val ref = MdbxNativeReference.decode(source.mdbxNativeRef)!!
        interrupt(f, source, target.databaseId, "source-native-committed")
        val sessions = Mdbx2VaultSessionExecutor(f.context, f.db.localMdbxDatabaseDao(), f.security)
        sessions.withUserMutatingVault(sourceDb.databaseId) { _, vault ->
            vault.commitNativeOperation(vault.getVaultRevision(), "synthetic-source-restore", listOf(MdbxWriteCommand.RestoreEntry(ref.objectId, ref.collectionId)))
        }
        val before = f.mdbx.nativeBrowser(sourceDb.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId) }.isFailure)
        assertEquals(before, f.mdbx.nativeBrowser(sourceDb.databaseId).objects)
        assertEquals(1, f.mdbx.nativeBrowser(target.databaseId).objects.size)
    } }
    @Test fun retiredInnerJournalStillRecoversOuterOperation() = runBlocking { fixture { f, source ->
        val target = f.mdbx(); interrupt(f, source, target.databaseId, "target-journal-retired")
        assertNull(MdbxOperationJournal(f.context, f.security, "manager-batch").read(target.databaseId))
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        val result = f.passkeys.transferToMdbx(source.id, target.databaseId)
        assertEquals(before.keys.single(), MdbxNativeReference.decode(result.mdbxNativeRef)!!.objectId)
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
    } }
    @Test fun retainedCompletionRequiresOriginalTokenAndRejectsDifferentRequest() = runBlocking { fixture { f, source ->
        val target = f.mdbx(); interrupt(f, source, target.databaseId, "completed-retained")
        val intent = PasskeyTransferIntentStore(f.db, f.security).find(PasskeyTransferIntent.key(source.id, target.databaseId, null, false))!!
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId) }.isFailure)
        assertTrue(runCatching { PasskeyMdbxTransfer(f.context).transfer(source.id, target.databaseId, null, false,
            expectedOperation = UUID.randomUUID().toString()) }.isFailure)
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true) }.isFailure)
        val result = f.passkeys.transferToMdbx(source.id, target.databaseId, transferId = intent.operationId)
        assertEquals(before.keys.single(), MdbxNativeReference.decode(result.mdbxNativeRef)!!.objectId)
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
    } }
    @Test fun changedTargetAfterSourceRemovalRejectsWithoutOverwriting() = runBlocking { fixture { f, source ->
        val target = f.mdbx(); interrupt(f, source, target.databaseId, "source-room-committed")
        val detail = f.mdbx.nativeObject(target.databaseId, f.mdbx.nativeBrowser(target.databaseId).objects.keys.single())
        f.mdbx.saveNativeObject(target.databaseId, detail, "Changed destination", "passkey", detail.payload)
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId) }.isFailure)
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
        assertNull(f.db.passkeyDao().getPasskeyByRecordId(source.id))
    } }
    @Test fun acknowledgedCopyAllowsNewIntentAfterTargetDeletedAndOldTokenNeverClaimsIt() = runBlocking { fixture { f, source ->
        val target = f.mdbx()
        val first = f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true)
        val store = PasskeyTransferIntentStore(f.db, f.security)
        val key = PasskeyTransferIntent.key(source.id, target.databaseId, null, true)
        val old = store.find(key)!!
        f.passkeys.acknowledgeMdbxTransfer(source.id, target.databaseId, old.operationId, copy = true)
        assertNull(store.find(key)); assertTrue(store.byOperation(old.operationId)!!.acknowledged)
        val replay = f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true, transferId = old.operationId)
        assertEquals(first.id, replay.id)
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true) }.isFailure)
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
        assertNull("A duplicate preflight must not leave an unresolved transfer", store.find(key))
        val id = MdbxNativeReference.decode(first.mdbxNativeRef)!!.objectId
        var detail = f.mdbx.nativeObject(target.databaseId, id)
        f.mdbx.saveNativeObject(target.databaseId, detail, "Changed copy", "passkey", detail.payload)
        val changed = f.mdbx.nativeBrowser(target.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true) }.isFailure)
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true, transferId = old.operationId) }.isFailure)
        assertEquals(changed, f.mdbx.nativeBrowser(target.databaseId).objects)
        detail = f.mdbx.nativeObject(target.databaseId, id)
        f.mdbx.deleteNativeObject(target.databaseId, detail)
        val editedSource = source.copy(notes = "Edited after duplicate rejection")
        f.db.passkeyDao().update(editedSource)
        val newer = f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true)
        val next = store.find(key)!!
        assertNotEquals(old.operationId, next.operationId)
        assertEquals(editedSource.notes, newer.notes)
        assertNotEquals(id, MdbxNativeReference.decode(newer.mdbxNativeRef)!!.objectId)
        assertEquals(1, f.mdbx.nativeBrowser(target.databaseId).objects.size)
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true, transferId = old.operationId) }.isFailure)
        assertEquals(editedSource, f.db.passkeyDao().getPasskeyByRecordId(source.id))
        assertEquals(next.operationId, store.find(key)!!.operationId)
        val pendingBefore = store.find(key)!!
        assertTrue(pendingBefore.completed); assertFalse(pendingBefore.acknowledged)
        val targetBeforeAck = f.mdbx.nativeBrowser(target.databaseId).objects
        // Idempotent acknowledgment of O1 cannot hide the completed-but-unacknowledged O2.
        f.passkeys.acknowledgeMdbxTransfer(source.id, target.databaseId, old.operationId, copy = true)
        assertEquals(pendingBefore, store.find(key))
        assertEquals(targetBeforeAck, f.mdbx.nativeBrowser(target.databaseId).objects)
        assertTrue(PasskeyMdbxTransfer(f.context).hasPending(target.databaseId))
    } }
}
