package takagi.ru.monica.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.GeneratorScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.GeneratorViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel

class GeneratorPatternInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun encryptedLoginsDriveBothPreviewAndRefresh() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".pickertest") &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = "Generator-test-only-35!"
        if (!security.isMasterPasswordSet()) security.setMasterPassword(master)
        check(security.unlockVaultWithPassword(master))
        SessionManager.markUnlocked()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val dao = db.passwordEntryDao()
        val passwords = PasswordViewModel(
            PasswordRepository(dao, categoryDao = db.categoryDao()), security,
            strings = AppLocaleStringResolver(context), runStartupMaintenance = false
        )
        val generator = GeneratorViewModel()
        var refresh by mutableIntStateOf(0)
        try {
            fun row(value: String) = PasswordEntry(
                title = "Synthetic", website = "example.test", username = "",
                password = security.encryptData(value)
            )
            dao.insertPasswordEntries(listOf(row("Abcdefg1234?"), row("Qrstuvw5678#")) +
                List(4) { row("0000aaAB").copy(loginType = "API_TOKEN") })
            generator.updateSymbolLength(58)
            generator.updateAnalyzeWeight(100)
            generator.updateAnalyzeCommonPasswords(true)
            generator.updateExcludeAmbiguous(true)
            generator.updateUseSymbolExclusionMode(false)
            generator.updateCustomSymbols("!")
            compose.setContent {
                MonicaTheme {
                    GeneratorScreen({}, passwords, externalRefreshRequestKey = refresh, viewModel = generator)
                }
            }
            val grouped = Regex("([A-Z][a-z]{5,6}[0-9]{3,4}!){5}")
            compose.waitUntil(10_000) {
                val result = generator.symbolResult.value
                result.length == 58 && grouped.matches(result)
            }
            val beforeLock = requireNotNull(passwords.generatorPattern().first())
            assertTrue(beforeLock.isCurrent())
            passwords.updateSearchQuery("no-matching-logins")
            val preview = generator.symbolResult.value
            compose.runOnIdle { refresh++ }
            compose.waitUntil(5_000) { generator.symbolResult.value != preview }
            assertTrue(grouped.matches(generator.symbolResult.value))
            compose.runOnIdle { generator.updateSymbolLength(12) }
            compose.waitUntil(5_000) { Regex("[A-Z][a-z]{6}[0-9]{4}!").matches(generator.symbolResult.value) }
            dao.insertPasswordEntries(List(3) { row("1234#abcdefg") })
            compose.waitUntil(5_000) { Regex("[0-9]{4}![a-z]{7}").matches(generator.symbolResult.value) }
            SessionManager.markLocked()
            assertTrue(!beforeLock.isCurrent())
            assertTrue(passwords.generatorPattern().first() == null)
        } finally {
            passwords.viewModelScope.cancel()
            generator.viewModelScope.cancel()
            SessionManager.markLocked()
            db.close()
        }
    }
}
