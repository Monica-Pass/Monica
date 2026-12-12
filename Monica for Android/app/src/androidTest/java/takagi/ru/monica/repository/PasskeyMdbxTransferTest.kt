package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import androidx.lifecycle.viewModelScope
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import kotlinx.serialization.json.*

class PasskeyMdbxTransferTest {
    private suspend fun fixture(block: suspend (TransferFixture) -> Unit) {
        check(android.os.Process.myUid() / 100000 > 0)
        check(InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        val f = TransferFixture()
        try { block(f) } finally { f.close() }
    }
    private suspend fun seed(f: TransferFixture): PasskeyEntry {
        f.passkeys.savePasskey(TargetedImportCoordinator.exchangeContent(f.decoded()).passkeys.single().copy(
            id = 0, boundPasswordId = null, signCount = 0, useCount = 4,
            backupEligible = true, backupState = false, createdAt = 1700000000000,
            lastUsedAt = 1710000000000, iconUrl = "https://example.invalid/icon.png",
            isDiscoverable = false, isUserVerificationRequired = false))
        return f.importedKeys(ImportDestination.Local).single()
    }
    private suspend fun assertTarget(f: TransferFixture, source: PasskeyEntry, target: ImportDestination) {
        Mdbx2NativeReadSessions.clear()
        val summary = f.mdbx.nativeBrowser(target.databaseId).objects.values.single()
        val payload = Json.parseToJsonElement(f.mdbx.nativeObject(target.databaseId, summary.id).payload).jsonObject
        MdbxPasskeyPayload.known(source) { requireNotNull(PasskeyPrivateKeyStore.resolve(f.context, it)) }
            .forEach { (key,value) -> assertEquals("field $key", value, payload[key]) }
        f.assertKeySigns(payload.getValue("private_key_alias").jsonPrimitive.content)
    }
    @Test fun managerCopiesAndMovesLocalPasskeyWithoutLosingMetadata() = runBlocking { fixture { f ->
        val key = seed(f)
        val manager = DatabaseManagerRepository(f.context)
        for (copy in listOf(true, false)) {
            val target = f.mdbx()
            val result = manager.transfer(DatabaseManagerLocation(ImportDestination.Local),
                DatabaseManagerLocation(target), setOf("passkey:${key.id}"), copy)
            assertEquals(result.failures.toString(), 1, result.completed)
            assertTarget(f, key, target)
            assertEquals(copy, f.db.passkeyDao().getPasskeyByRecordId(key.id) != null)
        }
    } }
    @Test fun aggregateMovePreservesEveryMetadataField() = runBlocking { fixture { f ->
        val key = seed(f); val target = f.mdbx()
        f.passkeys.updateMdbxDatabaseForPasskeys(listOf(key.id), target.databaseId)
        assertTarget(f, key, target)
        assertTrue(f.importedKeys(ImportDestination.Local).isEmpty())
        val loaded = f.mdbx.loadNativePasskey(f.importedKeys(target).single())
        assertNotNull(loaded.mdbxNativeRef)
        assertEquals(key.useCount, loaded.useCount)
        f.assertKeySigns(PasskeyPrivateKeyStore.resolve(f.context, loaded.privateKeyAlias))
    } }
    @Test fun sameVaultFolderMoveDoesNotTombstoneOriginal() = runBlocking { fixture { f ->
        val key = seed(f); val target = f.mdbx()
        f.passkeys.updateMdbxDatabaseForPasskeys(listOf(key.id), target.databaseId)
        val original = f.mdbx.nativeBrowser(target.databaseId).objects.values.single()
        val folder = DatabaseManagerRepository(f.context).createFolder(DatabaseManagerLocation(target), f.prefix)
        val row = f.importedKeys(target).single()
        f.passkeys.updateMdbxDatabaseForPasskeys(listOf(row.id), target.databaseId, folder)
        val moved = f.mdbx.nativeBrowser(target.databaseId).objects.values.single()
        assertEquals(original.id, moved.id)
        assertEquals(folder, moved.collectionId)
        assertTarget(f, key, target)
    } }

    @Test fun copyKeepsSourceAndConflictNeverDeletesExistingDestination() = runBlocking { fixture { f ->
        val key = seed(f); val target = f.mdbx()
        val saved = f.passkeys.transferToMdbx(key.id, target.databaseId, copy = true)
        assertNotEquals(key.id, saved.id)
        assertEquals(key, f.db.passkeyDao().getPasskeyByRecordId(key.id))
        val before = f.mdbx.nativeBrowser(target.databaseId).objects
        assertTrue(runCatching { f.passkeys.transferToMdbx(key.id, target.databaseId, copy = false) }.isFailure)
        assertEquals(before, f.mdbx.nativeBrowser(target.databaseId).objects)
        assertEquals(key, f.db.passkeyDao().getPasskeyByRecordId(key.id))
        assertTarget(f, key, target)
    } }
    @Test fun unavailableMismatchedBoundAndRestrictedKeysLeaveBothStoresUntouched() = runBlocking { fixture { f ->
        val original = seed(f); val target = f.mdbx()
        val variants = listOf(original.copy(signCount = 7), original.copy(backupEligible = false),
            original.copy(backupEligible = false, backupState = true), original.copy(publicKeyAlgorithm = -257),
            original.copy(privateKeyAlias = "missing-android-hardware-alias"),
            original.copy(privateKeyAlias = "monica-passkey-key-ref-v1:missing-synthetic-key"),
            original.copy(publicKey = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1,2,3))),
            original.copy(boundPasswordId = 1234567), original.copy(syncStatus = "REFERENCE"))
        for (key in variants) {
            f.db.passkeyDao().update(key)
            assertTrue(runCatching { f.passkeys.transferToMdbx(key.id, target.databaseId) }.isFailure)
            assertEquals(key, f.db.passkeyDao().getPasskeyByRecordId(key.id))
            assertTrue(f.mdbx.nativeBrowser(target.databaseId).objects.isEmpty())
        }
    } }
    @Test fun interruptionAndRoomFailureRetrySameNativeObject() = runBlocking { fixture { f ->
        val key = seed(f); val target = f.mdbx()
        val transfer = PasskeyMdbxTransfer(f.context)
        for (stage in listOf("target-committed", "target-projected")) {
            assertTrue(runCatching { transfer.transfer(key.id, target.databaseId, null, false) {
                if (it == stage) error("Synthetic interruption")
            } }.isFailure)
            assertEquals(key, f.db.passkeyDao().getPasskeyByRecordId(key.id))
            assertEquals(1, f.mdbx.nativeBrowser(target.databaseId).objects.size)
            assertTrue(f.importedKeys(target).isEmpty())
            Mdbx2NativeReadSessions.clear()
        }
        val id = f.mdbx.nativeBrowser(target.databaseId).objects.keys.single()
        transfer.transfer(key.id, target.databaseId, null, false)
        assertEquals(setOf(id), f.mdbx.nativeBrowser(target.databaseId).objects.keys)
        assertNull(f.db.passkeyDao().getPasskeyByRecordId(key.id))
        assertEquals(1, f.importedKeys(target).size)
    } }
    @Test fun changedSourceOrTargetAfterCommitRetainsSource() = runBlocking { fixture { f ->
        val key = seed(f)
        for (changeSource in listOf(true, false)) {
            val target = f.mdbx()
            assertTrue(runCatching { PasskeyMdbxTransfer(f.context).transfer(key.id, target.databaseId, null, false) { stage ->
                if (stage == "target-committed") {
                    if (changeSource) f.db.passkeyDao().update(key.copy(notes = "Concurrent source edit"))
                    else {
                        val detail = f.mdbx.nativeObject(target.databaseId, f.mdbx.nativeBrowser(target.databaseId).objects.keys.single())
                        f.mdbx.saveNativeObject(target.databaseId, detail, "Concurrent destination edit", "passkey", detail.payload)
                    }
                }
            } }.isFailure)
            assertNotNull(f.db.passkeyDao().getPasskeyByRecordId(key.id))
            assertEquals(1, f.mdbx.nativeBrowser(target.databaseId).objects.size)
            f.db.passkeyDao().update(key)
        }
    } }
    @Test fun nativeRandomIdentityUnknownExtensionsAndColdReadSurviveMove() = runBlocking { fixture { f ->
        val key = seed(f); val source = f.mdbx(); val target = f.mdbx()
        val row = f.passkeys.transferToMdbx(key.id, source.databaseId)
        val original = f.mdbx.nativeBrowser(source.databaseId).objects.values.single()
        val detail = f.mdbx.nativeObject(source.databaseId, original.id)
        val payload = JsonObject(Json.parseToJsonElement(detail.payload).jsonObject +
            ("com.example.future" to Json.parseToJsonElement("{\"counter\":900719925474099312345,\"state\":null,\"array\":[true,\"x\"]}"))).toString()
        f.mdbx.saveNativeObject(source.databaseId, detail, detail.summary.title, "passkey", payload)
        val result = f.passkeys.transferToMdbx(row.id, target.databaseId)
        assertEquals(original.id, MdbxNativeReference.decode(result.mdbxNativeRef)!!.objectId)
        assertTrue(f.mdbx.nativeBrowser(source.databaseId).objects.isEmpty())
        val moved = f.mdbx.nativeObject(target.databaseId, original.id)
        assertEquals(Json.parseToJsonElement(payload), Json.parseToJsonElement(moved.payload))
        Mdbx2NativeReadSessions.clear()
        val fresh = f.mdbx.loadNativePasskey(result)
        assertEquals(target.databaseId, MdbxNativeReference.decode(fresh.mdbxNativeRef)!!.databaseId)
        assertTarget(f, key, target)
    } }
    @Test fun targetWriterWaitsForConditionalSourceDeleteAndDeletionReceiptRetries() = runBlocking { fixture { f ->
        val key = seed(f); val source = f.mdbx(); val target = f.mdbx()
        f.passkeys.transferToMdbx(key.id, source.databaseId)
        val id = f.mdbx.nativeBrowser(source.databaseId).objects.keys.single()
        val captured = f.mdbx.managerCapture(source.databaseId, id).copy(retainIdentity = true)
        val groups = mutableMapOf<String,String>(); val values = listOf(captured)
        val ids = f.mdbx.managerBatch.copy(target.databaseId, values, null, groups)
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        var observer: kotlinx.coroutines.Deferred<Boolean>? = null
        try {
            f.mdbx.managerBatch.deleteAfterCopy(source.databaseId, target.databaseId, ids, values, null, groups) {
                observer = async(kotlinx.coroutines.Dispatchers.IO) {
                    entered.complete(Unit)
                    Mdbx2VaultSessionExecutor(f.context, f.db.localMdbxDatabaseDao(), f.security)
                        .withNativeReadVault(target.databaseId) { _, _ ->
                            val path = f.db.localMdbxDatabaseDao().getDatabaseById(source.databaseId)!!.filePath
                            uniffi.mdbx_ffi.openVault(path, "Synthetic transfer fixture password", "lease-observer").use {
                                it.getObjectSummary(id)!!.deleted
                            }
                        }
                }
                entered.await(); kotlinx.coroutines.delay(100)
                assertFalse(observer!!.isCompleted)
            }
            assertTrue(observer!!.await())
            Mdbx2NativeReadSessions.clear()
            f.mdbx.managerBatch.deleteAfterCopy(source.databaseId, target.databaseId, ids, values, null, groups)
            f.mdbx.managerBatch.complete(target.databaseId, ids)
            assertEquals(1, f.mdbx.nativeBrowser(target.databaseId).objects.size)
        } finally { captured.clear() }
    } }
    @Test fun sharedListViewModelHonorsCopyAndMove() = runBlocking { fixture { f ->
        val key = seed(f)
        val model = takagi.ru.monica.viewmodel.PasskeyViewModel(f.passkeys,
            strings = takagi.ru.monica.utils.StringResolver { _, _ -> "Synthetic transfer failure" })
        try {
            for (copy in listOf(true, false)) {
                val target = f.mdbx()
                val result = model.transferPasskey(key.copy(mdbxDatabaseId = target.databaseId), copy)
                assertTrue(result.exceptionOrNull()?.javaClass?.simpleName, result.isSuccess)
                assertEquals(copy, f.db.passkeyDao().getPasskeyByRecordId(key.id) != null)
                assertTarget(f, key, target)
            }
        } finally { model.viewModelScope.cancel() }
    } }

    @Test fun bitwardenCopyRetainsSharedCipherAndUnsupportedMoveHasNoSideEffects() = runBlocking { fixture { f ->
        val local = seed(f); val vault = f.bitwarden()
        val cipherId = java.util.UUID.randomUUID().toString()
        f.db.passkeyDao().update(local.copy(bitwardenVaultId = vault.databaseId, bitwardenCipherId = cipherId, syncStatus = "SYNCED"))
        val target = f.mdbx()
        assertTrue(runCatching { f.passkeys.transferToMdbx(local.id, target.databaseId, copy = true) }.isFailure)
        assertTrue(f.mdbx.nativeBrowser(target.databaseId).objects.isEmpty())
        f.syncSharedLogin(vault, cipherId)
        val source = requireNotNull(f.db.passkeyDao().getPasskeyByRecordId(local.id))
        val loginId = f.importedPasswords(vault).single().id
        f.passkeys.transferToMdbx(source.id, target.databaseId, copy = true)
        assertTarget(f, source, target)
        assertEquals(source, f.db.passkeyDao().getPasskeyByRecordId(source.id))
        assertNotNull(f.db.passwordEntryDao().getPasswordEntryById(loginId))
        val rejected = f.mdbx()
        assertTrue(runCatching { f.passkeys.transferToMdbx(source.id, rejected.databaseId) }.isFailure)
        assertEquals(source, f.db.passkeyDao().getPasskeyByRecordId(source.id))
        assertTrue(f.mdbx.nativeBrowser(rejected.databaseId).objects.isEmpty())
        assertNotNull(f.db.passwordEntryDao().getPasswordEntryById(loginId))
    } }
}
