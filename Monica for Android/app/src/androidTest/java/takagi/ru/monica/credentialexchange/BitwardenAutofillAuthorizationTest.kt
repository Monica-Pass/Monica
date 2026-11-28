package takagi.ru.monica.credentialexchange

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.*
import androidx.room.withTransaction
import androidx.lifecycle.viewModelScope
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenEditorAuthorization
import takagi.ru.monica.bitwarden.service.BitwardenPasswordHistoryStore
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager

class BitwardenAutofillAuthorizationTest {
    private fun scenario(action: suspend (TransferFixture, Long, BitwardenRepository, BitwardenEditorAuthorization) -> Unit) = runBlocking {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        val f = TransferFixture()
        val bw = BitwardenRepository.getInstance(context)
        val never = bw.isNeverLockEnabled
        bw.isNeverLockEnabled = true
        var authorization: BitwardenEditorAuthorization? = null
        try {
            val id = requireNotNull(f.bitwarden().databaseId)
            SessionManager.markLocked()
            check(security.unlockVaultWithPassword(password))
            assertFalse(SessionManager.isUnlocked.value)
            authorization = BitwardenEditorAuthorization(context, security) { true }
            action(f, id, bw, authorization)
        } finally {
            authorization?.close()
            f.close()
            bw.isNeverLockEnabled = never
        }
    }

    @Test fun neverLockDisabledCannotRestoreColdVault() = scenario { _, id, bw, auth ->
        bw.isNeverLockEnabled = false
        assertTrue(runCatching { auth.prepare(id) }.isFailure)
    }
    @Test fun explicitlyLockedAccountCannotRestore() = scenario { _, id, bw, auth ->
        bw.forceLock(id)
        assertTrue(runCatching { auth.prepare(id) }.isFailure)
    }
    @Test fun closingRequestRejectsWritesEvenAfterMainAppUnlocks() = scenario { f, id, _, auth ->
        auth.prepare(id)
        auth.close()
        SessionManager.markUnlocked()
        val store = BitwardenPasswordHistoryStore(f.context, editorAuthorization = auth)
        assertTrue(runCatching { store.commitLocalCreate(id) { error("Must not run") } }.isFailure)
        assertFalse(auth.isCurrent())
    }
    @Test fun lockAndReauthenticationNeverReviveOldRequest() = scenario { f, id, _, auth ->
        auth.prepare(id)
        SessionManager.markLocked()
        check(f.security.unlockVaultWithPassword("Batch328-synthetic-master!"))
        assertFalse(auth.isCurrent())
        assertFalse(auth.isVaultCurrent(id))
    }
    @Test fun cancelDuringInsertRollsBackRowAndFields() = scenario { f, id, _, auth ->
        val store = BitwardenPasswordHistoryStore(f.context, editorAuthorization = auth)
        assertTrue(runCatching {
            store.commitLocalCreate(id) {
                f.db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = f.prefix,
                    username = "synthetic", password = f.security.encryptData("synthetic"),
                    website = "", bitwardenVaultId = id))
                auth.close()
            }
        }.isFailure)
        assertTrue(f.db.passwordEntryDao().getAllPasswordEntriesSync().none { it.bitwardenVaultId == id })
    }
    @Test fun accountKeyChangeDuringTransactionRollsBack() = scenario { f, id, _, auth ->
        val before = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
        val store = BitwardenPasswordHistoryStore(f.context, editorAuthorization = auth)
        assertTrue(runCatching {
            store.commitLocalCreate(id) {
                f.db.bitwardenVaultDao().update(before.copy(encryptedEncKey = "changed"))
            }
        }.isFailure)
        assertEquals(before, f.db.bitwardenVaultDao().getVaultById(id))
    }
    @Test fun requestOnlyEditRetainsOldPasswordHistory() = scenario { f, id, bw, auth ->
        val old = PasswordEntry(title = f.prefix, username = "synthetic", website = "",
            password = f.security.encryptData("synthetic-old"), bitwardenVaultId = id)
        val entry = old.copy(id = f.db.passwordEntryDao().insertPasswordEntry(old))
        val store = BitwardenPasswordHistoryStore(f.context, editorAuthorization = auth)
        store.prepareEditorVault(id)
        assertTrue(store.persistPasswordTransition(entry, entry.copy(password = f.security.encryptData("synthetic-new")),
            "synthetic-old", store.captureSession(id)))
        assertEquals("synthetic-old", f.security.decryptData(f.db.passwordHistoryDao().getHistoryByEntryIdSync(entry.id).single().password))
        assertFalse(SessionManager.isUnlocked.value)
        assertFalse(bw.isVaultUnlocked(id))
    }

    @Test fun syncedRequestOnlyEditReadsOriginalCipherAndPreservesExtensions() = boundEdit(true)
    @Test fun readOnlySyncedCipherRemainsUnchanged() = boundEdit(false)

    @Test fun queuedSaveCannotBorrowReplacementRequestAuthorization() = scenario { f, id, bw, _ ->
        val previousSync = bw.isAutoSyncEnabled
        bw.isAutoSyncEnabled = false
        val model = takagi.ru.monica.viewmodel.PasswordViewModel(
            f.passwords, f.security,
            customFieldRepository = takagi.ru.monica.repository.CustomFieldRepository(f.db.customFieldDao()),
            context = f.context, strings = takagi.ru.monica.utils.AppLocaleStringResolver(f.context))
        var editor: AutoCloseable? = null
        val release = CompletableDeferred<Unit>()
        try {
            coroutineScope {
                val entered = CompletableDeferred<Unit>()
                val blocker = launch(Dispatchers.IO) {
                    f.db.withTransaction { entered.complete(Unit); release.await() }
                }
                entered.await()
                val result = CompletableDeferred<List<takagi.ru.monica.viewmodel.SavedPasswordCredential>>()
                val entry = PasswordEntry(title = f.prefix, username = "", password = "", website = "")
                val credentials = listOf(takagi.ru.monica.viewmodel.PasswordCredentialDraft(
                    username = "synthetic", password = "queued-synthetic"))
                val targets = listOf(takagi.ru.monica.data.model.StorageTarget.Bitwarden(id, null))
                withContext(Dispatchers.Main) {
                    editor = model.beginNativePasswordEditor { true }
                    model.saveCredentialsAcrossTargets(entry, credentials, targets) { result.complete(it) }
                    editor!!.close()
                    editor = model.beginNativePasswordEditor { true }
                }
                release.complete(Unit)
                blocker.join()
                assertTrue("Revoked queued request must not borrow the replacement grant",
                    withTimeout(10_000) { result.await() }.isEmpty())
                assertTrue(f.db.passwordEntryDao().getAllPasswordEntriesSync().none { it.bitwardenVaultId == id })
                val fresh = CompletableDeferred<List<takagi.ru.monica.viewmodel.SavedPasswordCredential>>()
                withContext(Dispatchers.Main) {
                    model.saveCredentialsAcrossTargets(entry, credentials, targets) { fresh.complete(it) }
                }
                assertEquals(1, withTimeout(10_000) { fresh.await() }.size)
            }
        } finally {
            release.complete(Unit)
            editor?.close()
            model.viewModelScope.cancel()
            bw.isAutoSyncEnabled = previousSync
        }
    }

    private fun boundEdit(editable: Boolean) = scenario { f, id, _, auth ->
        val revision = "2026-11-28T00:00:00Z"
        val document = buildJsonObject {
            put("id", "synthetic-cold-cipher"); put("type", 1); put("revisionDate", revision)
            put("name", takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.encryptString(f.prefix, f.vaultKey))
            put("edit", editable)
            put("futureExtension", buildJsonObject { put("keep", "opaque-synthetic-value") })
            put("login", buildJsonObject {
                put("password", takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.encryptString("bound-old", f.vaultKey))
            })
        }
        val source = takagi.ru.monica.bitwarden.service.BitwardenCipherDocument.decode(document)
        val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
        val sources = takagi.ru.monica.bitwarden.service.BitwardenCipherSourceStore(f.context)
        sources.accept(vault, source, revision)
        val old = PasswordEntry(title = f.prefix, username = "synthetic", website = "",
            password = f.security.encryptData("bound-old"), bitwardenVaultId = id,
            bitwardenCipherId = source.id, bitwardenRevisionDate = revision)
        val entry = old.copy(id = f.db.passwordEntryDao().insertPasswordEntry(old))
        val store = BitwardenPasswordHistoryStore(f.context, editorAuthorization = auth)
        store.prepareEditorVault(id)
        val changed = runCatching { store.persistPasswordTransition(entry,
            entry.copy(password = f.security.encryptData("bound-new")), "bound-old", store.captureSession(id)) }
        if (editable) {
            assertEquals(true, changed.getOrThrow())
            assertEquals("bound-old", f.security.decryptData(f.db.passwordHistoryDao().getHistoryByEntryIdSync(entry.id).single().password))
        } else {
            assertTrue(changed.isFailure)
            assertEquals(entry, f.db.passwordEntryDao().getPasswordEntryById(entry.id))
            assertTrue(f.db.passwordHistoryDao().getHistoryByEntryIdSync(entry.id).isEmpty())
        }
        assertEquals(document, sources.read(vault, source.id, revision, { auth.isVaultCurrent(id) }, auth::isCurrent)?.sourceDocument)
        assertFalse(SessionManager.isUnlocked.value)
    }
}
