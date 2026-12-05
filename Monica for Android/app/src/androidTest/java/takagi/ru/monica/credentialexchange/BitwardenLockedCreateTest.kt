package takagi.ru.monica.credentialexchange

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenEditorAuthorization
import takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore
import takagi.ru.monica.bitwarden.sync.BitwardenMutationSyncBridge
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.*

class BitwardenLockedCreateTest {
    private val master = "Batch328-synthetic-master!"
    private fun scenario(block: suspend (TransferFixture, Long, BitwardenRepository, PasswordViewModel) -> Unit): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is takagi.ru.monica.security.SecureStartupResult.Ready)
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        check(security.unlockVaultWithPassword(master));security.markVaultAuthenticated()
        val f = TransferFixture()
        val bw = BitwardenRepository.getInstance(context)
        val oldAuto = bw.isAutoSyncEnabled;val oldNever = bw.isNeverLockEnabled
        bw.isAutoSyncEnabled = false;bw.isNeverLockEnabled = false
        val model = PasswordViewModel(f.passwords, security, context = context,
            customFieldRepository = CustomFieldRepository(f.db.customFieldDao()),
            strings = takagi.ru.monica.utils.AppLocaleStringResolver(context))
        try {
            val id = requireNotNull(f.bitwarden().databaseId);bw.forceLock(id)
            block(f, id, bw, model)
        } finally {
            model.viewModelScope.cancel();f.close()
            bw.isAutoSyncEnabled = oldAuto;bw.isNeverLockEnabled = oldNever
        }
    }

    private suspend fun save(f: TransferFixture, id: Long, model: PasswordViewModel): List<SavedPasswordCredential> {
        val done = CompletableDeferred<List<SavedPasswordCredential>>()
        withContext(Dispatchers.Main) {
            model.saveCredentialsAcrossTargets(PasswordEntry(title = f.prefix, username = "", password = "", website = "https://synthetic.example.invalid"),
                listOf(PasswordCredentialDraft(username = "synthetic-user", password = "synthetic-pending-secret")),
                listOf(StorageTarget.Bitwarden(id, null)),
                listOf(CustomFieldDraft(title = "Synthetic hidden", value = "synthetic-field", isProtected = true))) { done.complete(it) }
        }
        return withTimeout(15_000) { done.await() }
    }

    @Test fun lockedCreationWaitsForUnlockThenRetriesAndUploadsOnlyOnce() = scenario { f, id, bw, model ->
        val requested = mutableListOf<Long>()
        BitwardenMutationSyncBridge.register(f) { synchronized(requested) { requested += it };true }
        val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
        f.db.bitwardenVaultDao().update(vault.copy(syncEnabled = true))
        bw.isAutoSyncEnabled = true
        val created = save(f, id, model).single().firstPasswordId
        val before = requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(created))
        assertTrue(before.password.startsWith("MDK|"));assertNull(before.bitwardenCipherId)
        assertTrue(before.bitwardenLocalModified);assertFalse(bw.isVaultUnlocked(id))
        assertTrue(requireNotNull(f.db.bitwardenVaultDao().getVaultById(id)).isLocked)
        assertTrue(requested.isEmpty());assertEquals(0, f.server.requestCount)
        assertTrue(bw.sync(id) is BitwardenRepository.SyncResult.Error)
        assertEquals(0, f.server.requestCount)
        assertTrue(bw.unlock(id, "wrong-synthetic") is BitwardenRepository.UnlockResult.Error)
        assertTrue(requested.isEmpty())
        assertTrue(bw.unlock(id, "Synthetic transfer fixture password") is BitwardenRepository.UnlockResult.Success)
        assertEquals(listOf(id), requested)
        f.remote.rejectWrites = true
        bw.sync(id)
        assertNull(requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(created)).bitwardenCipherId)
        assertEquals(before.password, requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(created)).password)
        f.remote.rejectWrites = false
        assertTrue(bw.sync(id) is BitwardenRepository.SyncResult.Success)
        val after = requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(created))
        assertFalse(after.bitwardenCipherId.isNullOrEmpty())
        assertEquals("synthetic-pending-secret", f.security.decryptData(after.password))
        val wire = f.remote.created.single()
        assertEquals("synthetic-pending-secret", BitwardenCrypto.decryptToString(wire.getJSONObject("login").getString("password"), f.vaultKey))
        assertFalse(wire.toString().contains("synthetic-pending-secret"))
        bw.sync(id)
        assertEquals(1, f.remote.created.size)
    }

    @Test fun disabledAutomaticSyncKeepsLocalCreateAfterUnlock() = scenario { f, id, bw, model ->
        val requested = mutableListOf<Long>()
        BitwardenMutationSyncBridge.register(f) { requested += it;true }
        save(f,id,model)
        bw.unlock(id,"Synthetic transfer fixture password")
        assertTrue(requested.isEmpty());assertEquals(0,f.server.requestCount)
        assertTrue(f.db.passwordEntryDao().hasLocalEntriesPendingUpload(id))
    }

    @Test fun lockedMainWithoutRequestAuthorizationCannotCreate() = scenario { f,id,_,model ->
        SessionManager.markLocked()
        check(f.security.unlockVaultWithPassword(master))
        assertTrue(save(f,id,model).isEmpty())
        assertFalse(f.db.passwordEntryDao().hasLocalEntriesPendingUpload(id))
    }

    @Test fun closingRequestRollsBackPendingRowAndFields() = scenario { f,id,_,_ ->
        SessionManager.markLocked();check(f.security.unlockVaultWithPassword(master))
        val auth = BitwardenEditorAuthorization(f.context,f.security) { true }
        try {
            val store = BitwardenPasswordHistoryStore(f.context,editorAuthorization = auth)
            assertTrue(runCatching {
                store.commitPendingLoginCreate(id,SessionManager.lockGeneration.value) {
                    val row=f.db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title=f.prefix,username="",password=f.security.encryptData("synthetic"),website="",bitwardenVaultId=id))
                    f.db.customFieldDao().replaceFieldsForEntry(row,listOf(CustomFieldDraft(title="field",value="synthetic").toCustomField(row,0)))
                    auth.close()
                }
            }.isFailure)
            assertFalse(f.db.passwordEntryDao().hasLocalEntriesPendingUpload(id))
        } finally { auth.close() }
    }

    @Test fun accountReplacementDuringPendingCreateRollsBack() = scenario { f,id,_,_ ->
        val before=requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
        val store=BitwardenPasswordHistoryStore(f.context)
        assertTrue(runCatching {
            store.commitPendingLoginCreate(id,SessionManager.lockGeneration.value) {
                f.db.bitwardenVaultDao().update(before.copy(accountKey="replaced-synthetic"))
            }
        }.isFailure)
        assertEquals(before,f.db.bitwardenVaultDao().getVaultById(id))
    }

    @Test fun pendingCreatePermissionDoesNotPermitExistingRecordEdits() = scenario { f,id,_,model ->
        val rowId=save(f,id,model).single().firstPasswordId
        val row=requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(rowId))
        val store=BitwardenPasswordHistoryStore(f.context)
        assertTrue(runCatching { store.persistPasswordTransition(row,row.copy(password=f.security.encryptData("changed")),"synthetic-pending-secret") }.isFailure)
        assertTrue(runCatching { store.commitLocalCreate(id) { error("Requires existing vault authorization") } }.isFailure)
        assertEquals(row,f.db.passwordEntryDao().getPasswordEntryById(rowId))
    }
}
