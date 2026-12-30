package takagi.ru.monica.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.password.PasswordListAggregateConfig
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.utils.*
import takagi.ru.monica.viewmodel.*

/** Actual password-list pipeline with synthetic, in-memory entries and isolated settings. */
class PasswordEmptyStateTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: PasswordDatabase
    private lateinit var security: SecurityManager
    private lateinit var settings: SettingsManager
    private lateinit var previous: PageAdjustmentSettingsSnapshot
    private lateinit var model: PasswordViewModel
    private val models = mutableListOf<ViewModel>()
    private var mounted by mutableStateOf(true)
    private var scale by mutableFloatStateOf(1f)
    private var dark by mutableStateOf(false)
    private val emptyTag = "password-list-empty-state"

    @Before fun prepare() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        security = SecurityManager(context)
        val master = "Synthetic empty-list fixture password"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        check(security.unlockVaultWithPassword(master))
        security.markVaultAuthenticated()
        settings = SettingsManager(context)
        previous = settings.exportPageAdjustmentSettings()
        settings.updatePasswordListQuickFiltersEnabled(false)
        settings.updatePasswordListCategoryQuickFiltersEnabled(false)
        settings.updatePasswordListQuickFoldersEnabled(false)
        settings.updatePasswordListQuickFolderPathBannerEnabled(false)
        database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
    }

    @After fun restore() {
        compose.runOnIdle { mounted = false }
        models.forEach { it.viewModelScope.cancel() }
        runBlocking { settings.importPageAdjustmentSettings(previous) }
        database.close()
        SessionManager.markLocked()
    }

    private fun show() {
        fun <T : ViewModel> keep(value: T): T = value.also { models += it }
        val strings = AppLocaleStringResolver(context)
        val passwords = PasswordRepository(database.passwordEntryDao(), categoryDao = database.categoryDao(),
            bitwardenFolderDao = database.bitwardenFolderDao(), passwordArchiveSyncMetaDao = database.passwordArchiveSyncMetaDao())
        val items = SecureItemRepository(database.secureItemDao())
        val encryptor = SensitiveValueEncryptor { it }
        model = keep(PasswordViewModel(passwords, security, strings = strings)).also {
            it.restoreAuthenticatedUiState(); it.setCategoryFilter(CategoryFilter.All)
        }
        val settingsModel = keep(SettingsViewModel(settings))
        val keepass = keep(LocalKeePassViewModel(context.applicationContext as Application, database.localKeePassDatabaseDao(), security))
        val totp = keep(TotpViewModel(items, passwords, strings = strings, sensitiveValueEncryptor = encryptor))
        val cards = keep(BankCardViewModel(items, strings = strings, sensitiveValueEncryptor = encryptor))
        val documents = keep(DocumentViewModel(items, strings = strings, sensitiveValueEncryptor = encryptor))
        val addresses = keep(BillingAddressViewModel(items))
        val notes = keep(NoteViewModel(items, strings = strings))
        val passkeys = keep(PasskeyViewModel(PasskeyRepository(database.passkeyDao()), strings = strings))
        compose.setContent {
            if (mounted) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        PasswordListContent(viewModel = model, settingsViewModel = settingsModel, securityManager = security,
                            keepassDatabases = emptyList(), mdbxDatabases = emptyList(), bitwardenVaults = emptyList(),
                            localKeePassViewModel = keepass, stackCardMode = StackCardMode.ALWAYS_EXPANDED,
                            onRenameCategory = {}, onDeleteCategory = {}, onPasswordClick = {},
                            onSelectionModeChange = { _, _, _, _, _, _, _, _ -> },
                            aggregateConfig = PasswordListAggregateConfig(PasswordPageContentType.entries.toList(), emptySet(), {},
                                totp, cards, documents, addresses, notes, passkeys, {}, {}, {}, {}, {}, {}))
                    }
                }
            }
        }
    }

    private fun awaitText(resource: Int) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(context.getString(resource)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(context.getString(resource)).assertIsDisplayed()
        compose.onAllNodesWithTag(emptyTag, useUnmergedTree = true).assertCountEquals(1)
    }

    private fun capture(name: String) {
        val output = File(context.filesDir, "password-empty/$name.png")
        output.parentFile!!.mkdirs()
        output.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun emptyWithoutHeadersTracksInsertDeleteAndSearch() {
        show()
        awaitText(R.string.no_passwords_saved)
        compose.onNodeWithText(context.getString(R.string.no_passwords_description)).assertIsDisplayed()
        capture("empty")
        val entry = PasswordEntry(id = 1, title = "Synthetic visible entry", username = "", password = "", website = "")
        runBlocking { database.passwordEntryDao().insertPasswordEntry(entry) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(entry.title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(emptyTag, useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { model.updateSearchQuery("missing synthetic query") }
        awaitText(R.string.no_results)
        compose.onNodeWithText(context.getString(R.string.no_passwords_description)).assertDoesNotExist()
        capture("search")
        compose.runOnIdle { model.updateSearchQuery("") }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(entry.title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(emptyTag, useUnmergedTree = true).assertDoesNotExist()
        runBlocking { database.passwordEntryDao().deletePasswordEntry(entry) }
        awaitText(R.string.no_passwords_saved)
    }

    @Test fun emptyWithHeadersAndCategoryRemainsReadableAtLargeFont() {
        val category = Category(id = 987, name = "Synthetic empty category")
        runBlocking {
            settings.updatePasswordListQuickFiltersEnabled(true)
            database.categoryDao().insert(category)
        }
        show()
        awaitText(R.string.no_passwords_saved)
        compose.runOnIdle { scale = 1.5f; dark = true; model.setCategoryFilter(CategoryFilter.Custom(category.id)) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(category.name).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(category.name).assertIsDisplayed()
        awaitText(R.string.no_results)
        val searchHint = context.getString(R.string.passkey_no_search_results_hint)
        compose.onNodeWithText(context.getString(R.string.no_passwords_description)).assertDoesNotExist()
        compose.onNodeWithText(searchHint).assertDoesNotExist()
        capture("headers-category-dark-large")
        compose.runOnIdle { model.updateSearchQuery("missing") }
        awaitText(R.string.passkey_no_search_results_hint)
        compose.onNodeWithText(context.getString(R.string.no_results)).assertIsDisplayed()
        compose.runOnIdle { model.updateSearchQuery("") }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(searchHint).fetchSemanticsNodes().isEmpty() }
        awaitText(R.string.no_results)
        compose.runOnIdle { model.setCategoryFilter(CategoryFilter.All) }
        awaitText(R.string.no_passwords_saved)
    }

    @Test fun lockedListKeepsUnlockStatusInsteadOfEmptyMessage() {
        show()
        awaitText(R.string.no_passwords_saved)
        compose.runOnIdle { SessionManager.markLocked() }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("database-unlock").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(emptyTag, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("database-unlock").assertIsDisplayed()
    }
}
