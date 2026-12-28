package takagi.ru.monica.credentialexchange

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenBiometrics
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenSyncService
import takagi.ru.monica.bitwarden.service.UploadResult
import takagi.ru.monica.bitwarden.ui.BitwardenSettingsScreen
import takagi.ru.monica.bitwarden.ui.authenticateBitwarden
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.BitwardenTransferConflict
import takagi.ru.monica.ui.PreparedPasswordBatchAttachments
import takagi.ru.monica.ui.completePasswordBatchBitwardenAttachments
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.reserveBitwardenTransfer
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.BiometricAuthHelper
import takagi.ru.monica.utils.BiometricPromptTestActivity
import takagi.ru.monica.viewmodel.PasswordViewModel

class BitwardenBatchUnlockTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val master = "Synthetic transfer fixture password"

    private fun scenario(block: suspend (TransferFixture, BitwardenRepository, Long) -> Unit) = runBlocking {
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val password = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        security.markVaultAuthenticated()
        val fixture = TransferFixture()
        val repository = BitwardenRepository.getInstance(context)
        val previous = repository.isNeverLockEnabled
        try {
            repository.isNeverLockEnabled = false
            block(fixture, repository, requireNotNull(fixture.bitwarden().databaseId))
        } finally {
            fixture.vaultIds.forEach { if (repository.hasBiometrics(it)) repository.disableBiometrics(it) }
            fixture.close()
            repository.isNeverLockEnabled = previous
        }
    }

    @Test fun transferRequiresEachAcknowledgementAndRejectsDuplicatePendingCreates() = scenario { f, repo, id ->
        val dao = f.db.passwordEntryDao()
        val row = PasswordEntry(title = f.prefix, username = "example", password = f.security.encryptData("test"),
            website = "", bitwardenVaultId = id, bitwardenFolderId = "")
        val pending = dao.insertPasswordEntry(row)
        val ready = dao.insertPasswordEntry(row.copy(title = f.prefix + "ready", bitwardenCipherId = f.prefix + "ok"))
        val dirty = dao.insertPasswordEntry(row.copy(bitwardenCipherId = f.prefix + "dirty", bitwardenLocalModified = true))
        val deleted = dao.insertPasswordEntry(row.copy(bitwardenCipherId = f.prefix + "deleted", isDeleted = true))
        val other = dao.insertPasswordEntry(row.copy(bitwardenVaultId = null, bitwardenCipherId = f.prefix + "other"))
        assertEquals(mapOf(ready to f.prefix + "ok"), repo.transferTargets(id, listOf(ready, pending, dirty, deleted, other)))
        val retry = row.copy(password = f.security.encryptData("test"), bitwardenFolderId = null)
        assertTrue(repo.hasTransferCollision(id, listOf(retry)))
        assertFalse(repo.hasTransferCollision(id, listOf(retry.copy(bitwardenFolderId = "separate"))))
        assertFalse(repo.hasTransferCollision(id, listOf(retry.copy(password = f.security.encryptData("other")))))
        val new = retry.copy(title = f.prefix + "new")
        assertTrue(repo.hasTransferCollision(id, listOf(new, new.copy(bitwardenFolderId = ""))))
        assertNull(dao.getPasswordEntryById(pending)?.bitwardenCipherId)
    }

    @Test fun twoConfirmedLoginsSurviveFailedPullAndRetryWithoutAttachmentErrors() = scenario { f, repo, id ->
        val model = PasswordViewModel(f.passwords, f.security, context = context,
            strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        val restoreTransport = takagi.ru.monica.repository.Mdbx2RealWebDavInstrumentedTest()
            .configureLoopbackHttpFixture(context, "http://127.0.0.1/", f.prefix)
        try {
            val dao = f.db.passwordEntryDao()
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
            val target = UnifiedMoveCategoryTarget.BitwardenVaultTarget(id)
            val originals = (1..2).map { index ->
                val row = PasswordEntry(title = f.prefix + index, username = "example", website = "",
                    password = f.security.encryptData("test"))
                row.copy(id = dao.insertPasswordEntry(row))
            }
            val release = reserveBitwardenTransfer(context, id, originals, target, emptyMap(), false, model, repo)
            try {
                model.movePasswordsToBitwardenFolderAwait(originals.map { it.id }, id, "", PasswordMoveSourceDeleteGate { true })
                assertEquals(UploadResult.Success(2, 0), BitwardenSyncService(context).uploadLocalEntries(vault, f.accessToken, f.vaultKey))
                val failedPull = java.util.concurrent.atomic.AtomicBoolean()
                f.server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        if (request.path.orEmpty().startsWith("/sync")) {
                            failedPull.set(true)
                            return MockResponse().setResponseCode(503)
                        }
                        return f.remote.dispatch(request)
                    }
                }
                assertEquals(0, completePasswordBatchBitwardenAttachments(context, originals.map { it.id to it.id },
                    originals, vault, PreparedPasswordBatchAttachments(emptyMap()), true, model, repo))
                assertTrue("The batch must survive the failed server pull", failedPull.get())
            } finally {
                release()
            }
            val saved = dao.getPasswordsByIds(originals.map { it.id })
            assertEquals(2, saved.mapNotNull { it.bitwardenCipherId }.distinct().size)
            val retry = runCatching { reserveBitwardenTransfer(context, id, saved, target, emptyMap(), true, model, repo) }
            retry.getOrNull()?.invoke()
            assertTrue(retry.exceptionOrNull() is BitwardenTransferConflict)
            assertEquals(2, f.remote.created.size)
            assertTrue(f.remote.attachmentCreates.isEmpty())
            assertEquals(0, f.remote.trashRequests.get())
        } finally {
            model.viewModelScope.cancel()
            restoreTransport()
        }
    }

    @Test fun missingBindingAndInvalidPasswordCannotAuthorizeOrReplaceAnAccount() = scenario { f, repo, id ->
        repo.forceLock(id)
        val original = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
        assertTrue(repo.unlockBiometric(id) { fail() } is BitwardenRepository.UnlockResult.Error)
        assertTrue(repo.enableBiometrics(id, "wrong") { fail() } is BitwardenRepository.UnlockResult.Error)
        assertFalse(repo.hasBiometrics(id))
        assertFalse(repo.isVaultUnlocked(id))
        assertEquals(original, f.db.bitwardenVaultDao().getVaultById(id))
        val binding = BitwardenBiometrics.binding(original)
        assertArrayEquals(binding, BitwardenBiometrics.binding(original.copy(encryptedAccessToken = "refreshed")))
        for (changed in listOf(original.copy(id = id + 1), original.copy(serverUrl = "https://example.invalid"),
            original.copy(userId = "other"), original.copy(encryptedMasterKey = "other"), original.copy(kdfIterations = 123))) {
            assertFalse(binding.contentEquals(BitwardenBiometrics.binding(changed)))
        }
        repo.isNeverLockEnabled = true
        assertTrue(repo.enableBiometrics(id, master) { fail() } is BitwardenRepository.UnlockResult.Error)
        repo.isNeverLockEnabled = false
        assertTrue(repo.unlock(id, master) is BitwardenRepository.UnlockResult.Success)
    }

    @Test fun biometricSwitchAndAccountUnlockUseSystemPrompts() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("testFingerprint") == "true")
        ActivityScenario.launch(BiometricPromptTestActivity::class.java).use { activity ->
            scenario { _, repo, id ->
                repo.forceLock(id)
                val previousActive = repo.getActiveVault()
                val previousAutoSync = repo.isAutoSyncEnabled
                repo.isAutoSyncEnabled = false
                try {
                    repo.setActiveVault(id)
                    lateinit var model: BitwardenViewModel
                    activity.onActivity { host ->
                        model = ViewModelProvider(host)[BitwardenViewModel::class.java]
                        host.setContent {
                            MonicaTheme { BitwardenSettingsScreen(model, {}, {}, {}, {}) }
                        }
                    }
                    compose.waitUntil(20_000) {
                        model.vaults.value.any { it.id == id } && model.activeVault.value?.id == id
                    }
                    fun show(tag: String) {
                        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
                    }
                    val switchTag = "bitwarden_biometric_unlock"
                    show(switchTag)
                    compose.onNodeWithTag(switchTag).assertIsOff().performClick()
                    compose.onNode(hasSetTextAction()).performTextReplacement(master)
                    compose.onNodeWithTag("delete_confirm").performClick()
                    compose.waitUntil(60_000) { repo.hasBiometrics(id) }
                    compose.waitForIdle()
                    compose.onNodeWithTag(switchTag).assertIsOn()
                    compose.onNodeWithTag("bitwarden_never_lock").assertIsNotEnabled()
                    assertFalse(repo.isVaultUnlocked(id))
                    show("bitwarden_vault_$id")
                    compose.onNodeWithTag("bitwarden_vault_title_$id", useUnmergedTree = true).performClick()
                    compose.onNodeWithTag("bitwarden_unlock_$id").performClick()
                    compose.onNodeWithTag("delete_biometric").performClick()
                    compose.waitUntil(60_000) { repo.isVaultUnlocked(id) }
                    compose.waitUntil(10_000) {
                        compose.onAllNodesWithTag("database-unlock-dialog").fetchSemanticsNodes().isEmpty()
                    }
                    show(switchTag)
                    compose.onNodeWithTag(switchTag).assertIsOn().performClick()
                    compose.waitUntil(10_000) { !repo.hasBiometrics(id) }
                } finally {
                    repo.setActiveVault(previousActive?.id?.takeUnless { it == id } ?: -1L)
                    repo.isAutoSyncEnabled = previousAutoSync
                }
            }
        }
    }

    /** Explicit opt-in fixture for a device with an enrolled test fingerprint. */
    @Test fun strongBiometricRoundTrip() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("testFingerprint") == "true")
        check(BiometricAuthHelper(context).isStrongBiometricAvailable())
        ActivityScenario.launch(BiometricPromptTestActivity::class.java).use { activity ->
            val host = AtomicReference<BiometricPromptTestActivity>()
            activity.onActivity { host.set(it) }
            scenario { f, repo, id ->
                repo.forceLock(id)
                val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
                val prompt: suspend (javax.crypto.Cipher) -> Unit = { authenticateBitwarden(host.get(), vault.email, it) }
                val cancelled = runCatching {
                    repo.enableBiometrics(id, master) { throw CancellationException() }
                }
                assertTrue(cancelled.exceptionOrNull() is CancellationException)
                assertFalse(repo.hasBiometrics(id))
                assertFalse(repo.isVaultUnlocked(id))
                assertEquals(BitwardenRepository.UnlockResult.Success, repo.enableBiometrics(id, master, prompt))
                assertTrue(repo.hasBiometrics(id))
                assertFalse(repo.isVaultUnlocked(id))
                repo.isNeverLockEnabled = true
                assertFalse(repo.isNeverLockEnabled)
                assertTrue(repo.unlockBiometric(id) {} is BitwardenRepository.UnlockResult.Error)
                assertFalse(repo.isVaultUnlocked(id))
                // Even a valid system authentication must fail for a different account on the same row.
                val enrolled = requireNotNull(f.db.bitwardenVaultDao().getVaultById(id))
                val mismatch = runCatching {
                    BitwardenBiometrics(context).verify(enrolled.copy(userId = "another-account"), prompt)
                }
                assertTrue(mismatch.exceptionOrNull() is javax.crypto.AEADBadTagException)
                assertTrue(repo.hasBiometrics(id))
                assertFalse(repo.isVaultUnlocked(id))
                assertEquals(BitwardenRepository.UnlockResult.Success, repo.unlockBiometric(id, prompt))
                assertTrue(repo.isVaultUnlocked(id))
                repo.forceLock(id)
                assertTrue(repo.unlockBiometric(id) { prompt(it); repo.forceLock(id) } is BitwardenRepository.UnlockResult.Error)
                assertFalse(repo.isVaultUnlocked(id))
                assertTrue(repo.disableBiometrics(id))
                assertTrue(repo.unlockBiometric(id) { fail() } is BitwardenRepository.UnlockResult.Error)
                assertTrue(repo.unlock(id, master) is BitwardenRepository.UnlockResult.Success)
            }
        }
    }
}
