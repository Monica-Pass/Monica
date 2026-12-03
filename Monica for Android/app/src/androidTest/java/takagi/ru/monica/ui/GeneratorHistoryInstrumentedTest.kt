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
import kotlinx.serialization.decodeFromString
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

    @Test fun everyGeneratedResultIsRecordedAndCopyPromotesItsExistingRow() = runBlocking {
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
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().any { it.password == displayed && it.usage == "GENERATED" } } }
            val displayedRecord = history.historyFlow.first().first { it.password == displayed }
            val generatedCount = history.historyFlow.first().size
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.copy)).performClick()
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().any { it.id == displayedRecord.id && it.usage == "COPIED" } } }
            assertEquals(generatedCount, history.historyFlow.first().size)
            for (type in listOf(GeneratorType.PASSWORD, GeneratorType.PASSPHRASE, GeneratorType.PIN)) {
                compose.runOnIdle { generator.updateSelectedGenerator(type) }
                compose.waitUntil(5000) { when (type) {
                    GeneratorType.PASSWORD -> generator.passwordResult.value.isNotEmpty()
                    GeneratorType.PASSPHRASE -> generator.passphraseResult.value.isNotEmpty()
                    GeneratorType.PIN -> generator.pinResult.value.isNotEmpty()
                    else -> false
                } }
                compose.waitForIdle()
                compose.waitUntil(5000) { runBlocking { history.historyFlow.first().any { it.type == type.name && it.usage == "GENERATED" } } }
                assertEquals("COPIED", history.historyFlow.first().single { it.id == displayedRecord.id }.usage)
            }
            // Opening a prefilled new-entry editor is not a successful save.
            compose.onNodeWithTag("generator_result").performClick()
            compose.onNodeWithText(context.getString(takagi.ru.monica.R.string.generator_create_password)).performClick()
            compose.waitForIdle()
            androidx.test.espresso.Espresso.pressBack()
            compose.waitForIdle()
            assertTrue(history.historyFlow.first().none { it.usage == "USED" })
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

    @Test fun generatedRecordsPromoteWithoutDuplicatesAndSurviveReloadAndBackup() = withHistory { history, _ ->
        val id = "synthetic-generation"
        history.recordGeneration(id, "Generated-exact!", "PIN", "PIN")
        val original = history.historyFlow.first().single()
        assertEquals("GENERATED", original.usage)
        history.recordGeneration(id, original.password, "PIN", "PIN", "COPIED")
        history.markHistoryUsage(original, "USED")
        history.markHistoryUsage(original, "COPIED")
        history.recordGeneration(id, original.password, "PIN", "PIN")
        val used = PasswordHistoryManager(context).historyFlow.first().single()
        assertEquals(original.copy(usage = "USED"), used)
        val exported = kotlinx.serialization.json.Json.decodeFromString<List<PasswordGenerationHistory>>(history.exportHistoryJson())
        history.clearHistory(); history.importHistory(exported)
        assertEquals(listOf(used), history.historyFlow.first())
    }

    @Test fun generationQueueKeepsImmediateCopyOrderedAndMarksOnlySuccessfulUse() = withHistory { history, _ ->
        val generator = GeneratorViewModel()
        try {
            compose.runOnIdle {
                generator.recordGeneratedHistory(history, "Immediate-copy", "PIN", "PIN")
                generator.recordCopiedHistory(history, "Immediate-copy", "PIN", "PIN")
            }
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().singleOrNull()?.usage == "COPIED" } }
            val record = history.historyFlow.first().single()
            compose.runOnIdle { generator.recordHistoryUsed(history, generator.currentHistoryId("Immediate-copy", "PIN")) }
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().single().usage == "USED" } }
            assertEquals(record.copy(usage = "USED"), history.historyFlow.first().single())
        } finally { generator.viewModelScope.cancel() }
    }

    @Test fun legacyPlainHistoryMigratesEncryptedAndFilterUsagePersists() = withHistory { history, _ ->
        @Suppress("UNCHECKED_CAST")
        val store = Class.forName("takagi.ru.monica.data.PasswordHistoryManagerKt")
            .getDeclaredMethod("getPasswordHistoryDataStore", android.content.Context::class.java)
            .apply { isAccessible = true }.invoke(null, context) as DataStore<Preferences>
        val key = stringPreferencesKey("password_generation_history")
        store.edit { it[key] = """[{"password":"Legacy-synthetic","timestamp":42,"packageName":"generator","type":"PIN"}]""" }
        val legacy = history.historyFlow.first().single()
        assertEquals("LEGACY", legacy.usage)
        assertEquals("", legacy.id)
        assertFalse(store.data.first()[key]!!.contains("Legacy-synthetic"))
        val preferences = HistoryFilterPreferences(context)
        val before = preferences.filterSettings.first()
        try {
            val filter = HistoryFilterSettings.only("PIN").copy(usage = "GENERATED")
            preferences.updateFilterSettings(filter)
            assertEquals(filter, HistoryFilterPreferences(context).filterSettings.first())
            assertFalse(filter.shouldShow(legacy))
            assertTrue(HistoryFilterSettings().shouldShow(legacy))
        } finally { preferences.updateFilterSettings(before) }
    }

    @Test fun unusedGenerationHasSeparateCapacityFromRetainedHistory() = withHistory { history, _ ->
        val retained = (1..50).map { PasswordGenerationHistory("Copied-$it", it.toLong(),
            type = "PIN", id = "copied-$it", usage = "COPIED") }
        history.importHistory(retained)
        repeat(55) { history.recordGeneration("generated-$it", "Generated-$it", "PIN", "PIN") }
        val records = PasswordHistoryManager(context).historyFlow.first()
        assertEquals(100, records.size)
        assertEquals(retained, records.filter { it.usage == "COPIED" })
        assertEquals(50, records.count { it.usage == "GENERATED" })
        assertEquals("Generated-54", records.first().password)
    }

    @Test fun promotingOlderGeneratedRecordSurvivesFullRetainedQuota() = withHistory { history, _ ->
        val generated = PasswordGenerationHistory("Old-unused", 1, type = "PIN", id = "old", usage = "GENERATED")
        val copied = (2..51).map { PasswordGenerationHistory("Copied-$it", it.toLong(), type = "PIN", id = "copy-$it", usage = "COPIED") }
        history.importHistory(copied + generated)
        history.markHistoryUsage(generated, "COPIED")
        val records = history.historyFlow.first()
        assertEquals(50, records.size)
        assertEquals(generated.copy(usage = "COPIED"), records.first())
        assertEquals(1, records.count { it.id == generated.id })
    }

    @Test fun exactDeleteAndLateUsageDoNotAffectTimestampSiblingOrResurrect() = withHistory { history, _ ->
        val first = PasswordGenerationHistory("First-secret", 10, type = "PIN")
        val second = first.copy(password = "Second-secret")
        history.importHistory(listOf(first, second))
        history.markHistoryUsage(first, "COPIED")
        assertEquals(listOf(first.copy(usage = "COPIED"), second), history.historyFlow.first())
        history.deleteHistory(first)
        history.markHistoryUsage(first, "USED")
        assertEquals(listOf(second), history.historyFlow.first())
    }

    @Test fun lockingRejectsAutomaticHistoryAndLatePromotionWithoutChangingBytes() = withHistory { history, security ->
        history.recordGeneration("lock-fixture", "Lock-secret", "PIN", "PIN")
        val row = history.historyFlow.first().single()
        val file = context.filesDir.resolve("datastore/password_history.preferences_pb")
        val before = file.readBytes()
        try {
            SessionManager.markLocked()
            assertTrue(runCatching { history.recordGeneration("late", "Late-secret", "PIN", "PIN") }.isFailure)
            assertTrue(runCatching { history.markHistoryUsage(row, "USED") }.isFailure)
            assertTrue(runCatching { history.deleteHistory(row) }.isFailure)
            assertArrayEquals(before, file.readBytes())
        } finally {
            check(security.unlockVaultWithPassword(InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!"))
            SessionManager.markUnlocked()
        }
        assertEquals(listOf(row), history.historyFlow.first())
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
        assertTrue(runCatching { history.recordGeneration("new", "New-synthetic", "PIN", "PIN") }.isFailure)
        assertEquals(damaged, store.data.first()[key])
        assertTrue(runCatching { history.markHistoryUsage("new", "USED") }.isFailure)
        assertEquals(damaged, store.data.first()[key])
    }

    @Test fun stableCardsKeepFullViewCopySaveAndDeleteBoundToEachRecord() = sheetCase(false, 1f)
    @Test fun stableCardsSupportLargeTextAndDarkTheme() = sheetCase(true, 1.5f)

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

    @Test fun importedTimestampSiblingsKeepTheirUiIdentityAfterDeletionAndPromotion() {
        val first = PasswordGenerationHistory("First-synthetic", 10, type = "PIN")
        val second = first.copy(password = "Second-synthetic")
        val keys = takagi.ru.monica.ui.screens.buildKeyedHistoryRecords(listOf(first, second))
        assertNotEquals(keys[0].first, keys[1].first)
        assertEquals(keys[1].first, takagi.ru.monica.ui.screens.buildKeyedHistoryRecords(listOf(second)).single().first)
        assertEquals(keys[0].first, takagi.ru.monica.ui.screens.buildKeyedHistoryRecords(listOf(first.copy(usage = "COPIED"))).single().first)
        assertFalse(keys.any { it.first.contains("synthetic") })
    }

    @Test fun usageAndTypeFiltersCombineAndLockDismissesOpenMenu() = historyOverlayCase(false)
    @Test fun lockDismissesFullValueWithoutOutgoingSecret() = historyOverlayCase(true)

    private fun historyOverlayCase(viewFull: Boolean) = withHistory { history, security ->
        history.recordGeneration("pending", "Pending-synthetic", "PIN", "PIN")
        history.recordGeneration("copied", "Copied-synthetic", "PIN", "PIN", "COPIED")
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        val records = history.historyFlow.first()
        try {
            compose.setContent {
                val scope = rememberCoroutineScope()
                var filter by remember { mutableStateOf(HistoryFilterSettings()) }
                MonicaTheme { GeneratorHistorySheet(true, {}, records, filter, { filter = it }, history, scope, context, passwords) }
            }
            compose.onNodeWithTag("history-usage-GENERATED").performClick()
            compose.onNodeWithText("Pending-synthetic").assertIsDisplayed()
            compose.onNodeWithText("Copied-synthetic").assertDoesNotExist()
            compose.onNodeWithTag("generator-history-filters").performScrollToNode(hasTestTag("history-filter-PIN"))
            compose.onNodeWithTag("history-filter-PIN").performClick()
            compose.onNodeWithText("Pending-synthetic").assertIsDisplayed()
            compose.onNodeWithText("Copied-synthetic").assertDoesNotExist()
            compose.onNodeWithTag("generator-history-row-${records.single { it.id == "pending" }.timestamp}").performClick()
            compose.onNodeWithTag("history-record-menu").assertIsDisplayed()
            if (viewFull) {
                compose.onNodeWithTag("history-menu-view").performClick()
                compose.onNodeWithTag("history-full-value-dialog").assertIsDisplayed()
            }
            compose.mainClock.autoAdvance = false
            compose.runOnIdle { SessionManager.markLocked() }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("generator-history-sheet").assertDoesNotExist()
            compose.onNodeWithTag("history-record-menu").assertDoesNotExist()
            compose.onNodeWithTag("history-full-value-dialog").assertDoesNotExist()
            compose.onNodeWithText("Pending-synthetic").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            check(security.unlockVaultWithPassword(InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "GeneratorHistory-synthetic-332!"))
            SessionManager.markUnlocked()
            passwords.viewModelScope.cancel(); db.close()
        }
    }

    private fun capture(tag: String, name: String) {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        context.filesDir.resolve(name).outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun sheetCase(dark: Boolean, scale: Float) = withHistory { history, security ->
        val secret = "Synthetic-long-".repeat(16) + "\nExact-空白- !"
        val older = PasswordGenerationHistory("Older-synthetic", 1000, packageName = "generator", type = "PIN")
        val latest = PasswordGenerationHistory(secret, 1001, packageName = "generator", type = "PASSPHRASE", id = "long", usage = "GENERATED")
        history.importHistory(listOf(latest, older))
        val records = history.historyFlow.first()
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordViewModel(PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao()),
            security, customFieldRepository = CustomFieldRepository(db.customFieldDao()), strings = AppLocaleStringResolver(context))
        val variant = if (dark) "dark-large" else "light"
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
            val row = compose.onNodeWithTag("generator-history-row-1001")
            row.assertIsDisplayed()
            val bounds = row.fetchSemanticsNode().boundsInRoot
            assertEquals(bounds.height, compose.onNodeWithTag("generator-history-row-1000").fetchSemanticsNode().boundsInRoot.height, 1f)
            compose.onNodeWithText(secret.replace('\n', ' ')).assertExists()
            compose.onNodeWithContentDescription(context.getString(takagi.ru.monica.R.string.show_password)).assertDoesNotExist()
            capture("generator-history-sheet", "history-sheet-$variant.png")
            row.performClick()
            capture("history-record-menu", "history-menu-$variant.png")
            compose.onNodeWithTag("history-menu-view").performClick()
            compose.onNodeWithTag("history-full-value-dialog").assertIsDisplayed()
            compose.onNodeWithText(secret).assertExists()
            capture("history-full-value-dialog", "history-value-$variant.png")
            compose.onNodeWithTag("history-full-value-copy").performClick()
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().single { it.id == "long" }.usage == "COPIED" } }
            compose.runOnIdle {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                assertEquals(secret, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            }
            compose.onNodeWithTag("history-full-value-close").performClick()
            assertEquals(bounds.height, row.fetchSemanticsNode().boundsInRoot.height, 1f)
            assertEquals(2, history.historyFlow.first().size)
            row.performClick()
            compose.onNodeWithTag("history-menu-save").performClick()
            compose.waitUntil(10000) { runBlocking { db.passwordEntryDao().getAllPasswordEntriesSync().size == 1 && history.historyFlow.first().single { it.id == "long" }.usage == "USED" } }
            val saved = db.passwordEntryDao().getAllPasswordEntriesSync().single()
            assertEquals(secret, security.decryptData(saved.password))
            assertEquals(bounds.height, row.fetchSemanticsNode().boundsInRoot.height, 1f)
            row.performClick()
            compose.onNodeWithTag("history-menu-save").assertIsNotEnabled()
            compose.onNodeWithTag("history-menu-copy").performClick()
            assertEquals("USED", history.historyFlow.first().single { it.id == "long" }.usage)
            row.performClick()
            compose.onNodeWithTag("history-menu-delete").performClick()
            compose.waitUntil(5000) { runBlocking { history.historyFlow.first().size == 1 } }
            row.assertDoesNotExist()
            compose.onNodeWithText("Older-synthetic").assertIsDisplayed()
            assertEquals(1, db.passwordEntryDao().getAllPasswordEntriesSync().size)
        } finally { passwords.viewModelScope.cancel(); db.close() }
    }
}
