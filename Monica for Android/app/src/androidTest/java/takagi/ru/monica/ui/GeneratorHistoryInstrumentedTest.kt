package takagi.ru.monica.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.screens.GeneratorScreen
import takagi.ru.monica.ui.screens.GeneratorHistorySheet
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.*

class GeneratorHistoryInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun onlyCopyRecordsGeneratedPasswordsAndKeepsExistingHistory() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0) { "Use an isolated synthetic user" }
        assertTrue(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) security.setMasterPassword((InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!"))
        check(security.unlockVaultWithPassword((InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!")))
        SessionManager.attachAppContext(context)
        SessionManager.updateAutoLockTimeout(5)
        SessionManager.markUnlocked()
        val history = PasswordHistoryManager(context)
        val before = history.historyFlow.first()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()),
            strings = AppLocaleStringResolver(context))
        val generator = GeneratorViewModel()
        try {
            history.clearHistory()
            compose.setContent { MonicaTheme { GeneratorScreen({}, passwords, viewModel = generator) } }
            compose.waitUntil(10000) { generator.symbolResult.value.isNotEmpty() }
            compose.waitForIdle()
            val displayed = generator.symbolResult.value
            assertTrue(history.historyFlow.first().isEmpty())
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.copy)).performClick()
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().singleOrNull()?.password == displayed } }
            for (type in listOf(GeneratorType.PASSWORD, GeneratorType.PASSPHRASE, GeneratorType.PIN)) {
                compose.runOnIdle { generator.updateSelectedGenerator(type) }
                compose.waitUntil(5000) { when (type) {
                    GeneratorType.PASSWORD -> generator.passwordResult.value.isNotEmpty()
                    GeneratorType.PASSPHRASE -> generator.passphraseResult.value.isNotEmpty()
                    GeneratorType.PIN -> generator.pinResult.value.isNotEmpty()
                    else -> false
                } }
                compose.waitForIdle()
                assertEquals(displayed, history.historyFlow.first().single().password)
            }
            compose.onNodeWithContentDescription(context.getString(takagi.ru.monica.R.string.history)).performClick()
            compose.onNodeWithTag("generator-history-sheet").assertIsDisplayed()
            assertTrue(history.exportHistoryJson().contains(displayed))
        } finally {
            generator.viewModelScope.cancel()
            passwords.viewModelScope.cancel()
            history.importHistory(before)
            db.close()
        }
    }

    private fun withHistory(block: suspend (PasswordHistoryManager, SecurityManager) -> Unit) = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) security.setMasterPassword((InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!"))
        check(security.unlockVaultWithPassword((InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!")))
        SessionManager.attachAppContext(context); SessionManager.updateAutoLockTimeout(5); SessionManager.markUnlocked()
        val manager = PasswordHistoryManager(context)
        val before = manager.historyFlow.first()
        try { manager.clearHistory(); block(manager, security) } finally { manager.importHistory(before) }
    }

    @Test fun concurrentDisplayCopyAndFillPersistOnceAndRetainOrigin() = withHistory { history, _ ->
        coroutineScope { repeat(12) { launch { history.addHistory("Synthetic-exact", "app.test", "example.test", "account") } } }
        assertEquals(1, history.historyFlow.first().size)
        history.addHistory("Synthetic-exact", "another.app", "another.test", "account")
        assertEquals(2, history.historyFlow.first().size)
        repeat(55) { history.addHistory("Synthetic-$it", "generator", type = "SYMBOL") }
        val records = PasswordHistoryManager(context).historyFlow.first()
        assertEquals(50, records.size)
        assertEquals(50, records.map { it.timestamp }.distinct().size)
        assertEquals("Synthetic-54", records.first().password)
        val raw = context.filesDir.resolve("datastore/password_history.preferences_pb").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("Synthetic-54"))
    }

    @Test fun encryptedBackupRestoresGeneratedHistoryWithOriginAndTimestamp() = withHistory { history, _ ->
        history.addHistory("Backup-synthetic-generated!", "app.test", "example.test", "account")
        val expected = history.historyFlow.first()
        val helper = takagi.ru.monica.utils.WebDavHelper(context)
        val preferences = BackupPreferences(includePasswords = false, includeAuthenticators = false,
            includeDocuments = false, includeBankCards = false, includePasskeys = false,
            includeImages = false, includeNotes = false, includeTrash = false, includeTrashAndHistory = true)
        val (archive, _) = helper.createBackupZip(emptyList(), emptyList(), preferences,
            backupEncryptionPassword = "Synthetic-history-archive!").getOrThrow()
        try {
            assertTrue(helper.restoreFromBackupFile(archive, "wrong", restoreMonicaConfig = false).isFailure)
            assertEquals(expected, history.historyFlow.first())
            history.clearHistory()
            helper.restoreFromBackupFile(archive, "Synthetic-history-archive!", restoreMonicaConfig = false).getOrThrow()
            assertEquals(expected, history.historyFlow.first())
        } finally { archive.delete() }
    }

    @Test fun unreadableHistoryRejectsAddAndDeleteWithoutReplacingCiphertext() = withHistory { history, _ ->
        @Suppress("UNCHECKED_CAST")
        val store = Class.forName("takagi.ru.monica.data.PasswordHistoryManagerKt")
            .getDeclaredMethod("getPasswordHistoryDataStore", android.content.Context::class.java)
            .apply { isAccessible = true }.invoke(null, context) as DataStore<Preferences>
        val key = stringPreferencesKey("password_generation_history")
        val damaged = "MDK|synthetic-unreadable-history"
        store.edit { it[key] = damaged }
        assertTrue(runCatching { history.addHistory("New-synthetic") }.isFailure)
        assertEquals(damaged, store.data.first()[key])
        assertTrue(runCatching { history.deleteHistory(1L) }.isFailure)
        assertEquals(damaged, store.data.first()[key])
    }

    @Test fun compactSheetKeepsCopyMenuAndDisclosureBoundToEachRecord() = sheetCase(false, 1f)
    @Test fun compactSheetSupportsLargeTextAndDarkTheme() = sheetCase(true, 1.5f)

    @Test fun visibleFiltersPersistAutofillSelectionAndResetLegacyEmptyState() = withHistory { history, security ->
        history.addHistory("Filter-symbol-synthetic", "generator", type = "SYMBOL")
        history.addHistory("Filter-autofill-synthetic", "app.test", "example.test")
        val records = history.historyFlow.first()
        val preferences = HistoryFilterPreferences(context)
        val before = preferences.filterSettings.first()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        try {
            preferences.updateFilterSettings(HistoryFilterSettings.only(""))
            compose.setContent {
                val scope = rememberCoroutineScope()
                val filters by preferences.filterSettings.collectAsState(initial = HistoryFilterSettings.only(""))
                MonicaTheme {
                    GeneratorHistorySheet(true, {}, records, filters,
                        { settings -> scope.launch { preferences.updateFilterSettings(settings) } }, history, scope, context, passwords)
                }
            }
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.generator_history_no_matches)).assertIsDisplayed()
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.no_history)).assertDoesNotExist()
            compose.onNodeWithTag("history-reset-filter").performClick()
            compose.onNodeWithTag("generator-history-row-${records[0].timestamp}").assertIsDisplayed()
            compose.onNodeWithTag("generator-history-row-${records[1].timestamp}").assertIsDisplayed()
            compose.onNodeWithTag("history-filter-AUTOFILL").performClick()
            compose.waitUntil(5000) { runBlocking { HistoryFilterPreferences(context).filterSettings.first() == HistoryFilterSettings.only("AUTOFILL") } }
            compose.onNodeWithTag("history-filter-AUTOFILL").assertIsSelected()
            compose.onNodeWithTag("history-filter-all").assertIsNotSelected()
            compose.onNodeWithTag("generator-history-row-${records[0].timestamp}").assertIsDisplayed()
            compose.onNodeWithTag("generator-history-row-${records[1].timestamp}").assertDoesNotExist()
            val bitmap = compose.onNodeWithTag("generator-history-sheet").captureToImage().asAndroidBitmap()
            context.filesDir.resolve("history-filter-autofill.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            compose.onNodeWithTag("history-filter-all").performClick()
            compose.onNodeWithTag("generator-history-row-${records[1].timestamp}").assertIsDisplayed()
        } finally { preferences.updateFilterSettings(before); passwords.viewModelScope.cancel(); db.close() }
    }

    @Test fun filteringKeepsSheetBoundsAndAnimatesEmptyToManyRows() = filterMotion(false)
    @Test fun reducedMotionFiltersImmediatelyAndLockRemovesTheSheet() = filterMotion(true)

    private fun filterMotion(reduced: Boolean) = withHistory { history, security ->
        val entries = (0 until 30).map { PasswordGenerationHistory("Synthetic-$it", 1000L + it,
            packageName = "generator", type = "SYMBOL") }
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        try {
            compose.setContent {
                val scope = rememberCoroutineScope()
                var filter by remember { mutableStateOf(HistoryFilterSettings.only("AUTOFILL")) }
                MonicaTheme {
                    CompositionLocalProvider(takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides !reduced) {
                        GeneratorHistorySheet(true, {}, entries, filter, { filter = it }, history, scope, context, passwords)
                    }
                }
            }
            val empty = context.getString(takagi.ru.monica.R.string.generator_history_no_matches)
            compose.onNodeWithText(empty).assertIsDisplayed()
            val bounds = compose.onNodeWithTag("generator-history-sheet").fetchSemanticsNode().boundsInRoot
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag("history-filter-all").performClick()
            compose.mainClock.advanceTimeBy(64)
            compose.onNodeWithTag("generator-history-row-1000").assertExists()
            if (reduced) compose.onNodeWithText(empty).assertDoesNotExist()
            else compose.onNodeWithText(empty).assertExists()
            val during = compose.onNodeWithTag("generator-history-sheet").fetchSemanticsNode().boundsInRoot
            assertEquals(bounds.height, during.height, 1f)
            assertEquals(bounds.top, during.top, 1f)
            compose.mainClock.advanceTimeBy(1200)
            compose.onNodeWithText(empty).assertDoesNotExist()
            val after = compose.onNodeWithTag("generator-history-sheet").fetchSemanticsNode().boundsInRoot
            assertEquals(bounds.height, after.height, 1f)
            compose.onNodeWithTag("history-filter-AUTOFILL").performClick()
            compose.mainClock.advanceTimeBy(32)
            compose.runOnIdle { SessionManager.markLocked() }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("generator-history-sheet").assertDoesNotExist()
            compose.onNodeWithTag("generator-history-row-1000").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            security.unlockVaultWithPassword(InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!")
            SessionManager.markUnlocked()
            passwords.viewModelScope.cancel(); db.close()
        }
    }

    private fun sheetCase(dark: Boolean, scale: Float) = withHistory { history, security ->
        history.addHistory("Older-synthetic-secret", "generator", type = "PIN")
        history.addHistory("Latest-synthetic-secret", "app.test", "a-long-synthetic-domain.example.test", "synthetic-account")
        val records = history.historyFlow.first()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        try {
            compose.setContent {
                val scope = rememberCoroutineScope()
                val entries by history.historyFlow.collectAsState(initial = records)
                val density = LocalDensity.current
                MonicaTheme(darkTheme = dark) {
                    CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                        GeneratorHistorySheet(true, {}, entries, HistoryFilterSettings(), {}, history, scope, context, passwords)
                    }
                }
            }
            val row = compose.onNodeWithTag("generator-history-row-${records.first().timestamp}")
            row.assertIsDisplayed()
            row.onChildren().filter(hasContentDescription(context.getString(takagi.ru.monica.R.string.show_password))).onFirst().performClick()
            compose.onNodeWithText("Latest-synthetic-secret").assertIsDisplayed()
            row.onChildren().filter(hasContentDescription(context.getString(takagi.ru.monica.R.string.copy_password_desc))).onFirst().performClick()
            assertEquals(2, history.historyFlow.first().size)
            val bitmap = compose.onNodeWithTag("generator-history-sheet").captureToImage().asAndroidBitmap()
            context.filesDir.resolve("history-sheet-${if (dark) "dark-large" else "light"}.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            row.onChildren().filter(hasContentDescription(context.getString(takagi.ru.monica.R.string.more_options))).onFirst().performClick()
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.save_to_vault)).assertIsDisplayed()
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.delete)).performClick()
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().size == 1 } }
            compose.onNodeWithText("Latest-synthetic-secret").assertDoesNotExist()
            compose.onNodeWithText("Older-synthetic-secret").assertDoesNotExist()
            compose.onNodeWithTag("history-filter-AUTOFILL").assertIsDisplayed()
        } finally { passwords.viewModelScope.cancel(); db.close() }
    }
}
