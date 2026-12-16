package takagi.ru.monica.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecurityAnalysisScopeOption
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.PasskeySupportCatalog
import takagi.ru.monica.viewmodel.SecurityAnalysisViewModel

class SecurityAccountCopiesDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun scopeChangesAndAccountEditsRecomputeReuseWithoutChangingRows() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val dao = db.passwordEntryDao()
        val repository = PasswordRepository(dao)
        val model = SecurityAnalysisViewModel(repository, security, db.localKeePassDatabaseDao(),
            db.bitwardenVaultDao(), db.passkeyDao(), PasskeySupportCatalog(context),
            checkBreaches = { values -> values.associateWith { 0 } })
        try {
            val vault = db.bitwardenVaultDao().insert(BitwardenVault(email = "fixture@example.test",
                serverUrl = "https://vault.example.test"))
            val secret = "Synthetic!94_Example+2026"
            val local = PasswordEntry(id = 1, title = "Local", website = "example.test", username = "alice",
                password = security.encryptData(secret))
            val remote = local.copy(id = 2, title = "Remote", bitwardenVaultId = vault, bitwardenCipherId = "remote",
                website = "https://example.test/", password = security.encryptData(secret))
            dao.insertPasswordEntry(local)
            dao.insertPasswordEntry(remote)
            model.setAutoAnalysisEnabled(true)
            val copies = withTimeout(15_000) { model.analysisData.first {
                it.analysisProgress == 100 && !it.isAnalyzing && it.passwordStrengthDistribution.total == 2
            } }
            assertTrue(copies.duplicatePasswords.isEmpty())
            assertTrue(copies.duplicateUrls.isEmpty())
            val other = remote.copy(id = 3, title = "Second login", bitwardenCipherId = "third", username = "bob")
            dao.insertPasswordEntry(other)
            val mixed = withTimeout(15_000) { model.analysisData.first { it.passwordStrengthDistribution.total == 3 } }
            assertEquals(setOf(1L, 3L), mixed.duplicatePasswords.single().entries.map { it.id }.toSet())
            assertEquals(2, mixed.duplicateUrls.single().count)
            assertTrue(mixed.securityScore < copies.securityScore)
            model.selectScope(SecurityAnalysisScopeOption.bitwarden(vault).key)
            val scoped = withTimeout(15_000) { model.analysisData.first { it.passwordStrengthDistribution.total == 2 } }
            assertEquals(setOf(2L, 3L), scoped.duplicatePasswords.single().entries.map { it.id }.toSet())
            model.selectScope(SecurityAnalysisScopeOption.KEY_ALL)
            withTimeout(15_000) { model.analysisData.first { it.passwordStrengthDistribution.total == 3 } }
            dao.updatePasswordEntry(remote.copy(username = "carol"))
            withTimeout(15_000) { model.analysisData.first { it.duplicatePasswords.singleOrNull()?.count == 3 } }
            dao.updatePasswordEntry(remote.copy(password = security.encryptData(" $secret ")))
            val changed = withTimeout(15_000) { model.analysisData.first {
                it.duplicatePasswords.singleOrNull()?.count == 2 && !it.isAnalyzing
            } }
            assertEquals(3, changed.duplicateUrls.single().count)
            assertEquals(3, repository.getAllPasswordEntries().first().size)

            compose.setContent {
                MonicaTheme {
                    SecurityAnalysisScreen(mixed, true, {}, {}, {}, {}, {})
                }
            }
            compose.onNodeWithTag("issue_DUPLICATE_PASSWORDS").assert(hasText("2")).performScrollTo().performClick()
            compose.onNodeWithText(context.getString(R.string.used_in_accounts, 2)).performClick()
            compose.onNodeWithText("Local").assertIsDisplayed()
            compose.onNodeWithText("Second login").assertIsDisplayed()
            compose.onNodeWithText("Remote").assertDoesNotExist()
        } finally {
            model.viewModelScope.cancel()
            db.close()
        }
    }
}
