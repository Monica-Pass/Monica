package takagi.ru.monica.credentialexchange

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.LocalUiSecurityManager
import takagi.ru.monica.ui.screens.AddEditPasswordInitialDraft
import takagi.ru.monica.ui.screens.AddEditPasswordScreen
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

/** Exercises the shared editor used by both independent autofill Activities. */
class BitwardenAutofillEditorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun warmApplicationSavesIntoBitwardenFolder() = scenario(cold = false)
    @Test fun authenticatedAutofillSavesWithoutUnlockingMainApplication() = scenario(cold = true)
    @Test fun mainApplicationCanCreateWhileBitwardenIsExplicitlyLocked() = scenario(cold = false, locked = true)
    @Test fun authenticatedAutofillCreatesWhileBothApplicationAndBitwardenAreLocked() = scenario(cold = true, locked = true)

    private fun scenario(cold: Boolean, locked: Boolean = false) = runBlocking {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        check(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
            takagi.ru.monica.security.SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        val fixture = TransferFixture()
        val bw = BitwardenRepository.getInstance(context)
        val previousNever = bw.isNeverLockEnabled
        val previousAuto = bw.isAutoSyncEnabled
        bw.isNeverLockEnabled = true
        bw.isAutoSyncEnabled = false
        val model = PasswordViewModel(PasswordRepository(fixture.db.passwordEntryDao(),
            categoryDao = fixture.db.categoryDao(), bitwardenFolderDao = fixture.db.bitwardenFolderDao()),
            security, customFieldRepository = CustomFieldRepository(fixture.db.customFieldDao()),
            context = context, strings = AppLocaleStringResolver(context))
        var open by mutableStateOf(true)
        try {
            val target = fixture.bitwarden()
            val id = requireNotNull(target.databaseId)
            val folder = "autofill-synthetic-folder"
            fixture.db.bitwardenFolderDao().insert(BitwardenFolder(vaultId = id,
                bitwardenFolderId = folder, name = "Synthetic autofill folder", revisionDate = "2026-01-01T00:00:00Z"))
            if (cold) {
                SessionManager.markLocked()
                check(security.unlockVaultWithPassword(password))
                assertFalse(SessionManager.isUnlocked.value)
                assertFalse(bw.isVaultUnlocked(id))
                assertFalse(requireNotNull(fixture.db.bitwardenVaultDao().getVaultById(id)).isLocked)
            }
            if (locked) {
                bw.forceLock(id)
                bw.isNeverLockEnabled = false
            }
            var saved: Long? = null
            compose.setContent {
                CompositionLocalProvider(LocalUiSecurityManager provides security) {
                    MaterialTheme {
                        if (open) AddEditPasswordScreen(model, passwordId = null,
                            nativeEditorAuthorization = if (cold) ({ true }) else null,
                            initialStorageExplicit = true, initialBitwardenVaultId = id,
                            initialBitwardenFolderId = folder,
                            initialDraft = AddEditPasswordInitialDraft(title = "${fixture.prefix}-autofill",
                                username = "synthetic-user", password = "Synthetic-autofill-password!"),
                            onSaveCompleted = { saved = it }, onNavigateBack = {})
                    }
                }
            }
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("password_editor_save").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("password_editor_save").assertIsEnabled().performClick()
            try { compose.waitUntil(8_000) { saved != null } }
            catch (failure: Throwable) {
                val count = fixture.db.passwordEntryDao().getLocalEntriesPendingUpload(id).size
                throw AssertionError("Save completion missing; pending rows=$count; " +
                    compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(), failure)
            }
            val row = fixture.importedPasswords(target).single()
            assertEquals(saved, row.id)
            assertEquals(folder, row.bitwardenFolderId)
            assertEquals("Synthetic-autofill-password!", security.decryptData(row.password))
            assertNull(row.bitwardenCipherId)
            assertTrue(row.bitwardenLocalModified)
            assertEquals(0, fixture.server.requestCount)
            if (locked) {
                assertTrue(requireNotNull(fixture.db.bitwardenVaultDao().getVaultById(id)).isLocked)
                assertFalse(bw.isVaultUnlocked(id))
            }
            if (cold) {
                assertFalse("Autofill must not unlock the main app", SessionManager.isUnlocked.value)
                assertFalse("Autofill must not publish a global Bitwarden session", bw.isVaultUnlocked(id))
            }
        } finally {
            compose.runOnIdle { open = false }
            model.viewModelScope.cancel()
            fixture.close()
            bw.isNeverLockEnabled = previousNever
            bw.isAutoSyncEnabled = previousAuto
        }
    }
}
