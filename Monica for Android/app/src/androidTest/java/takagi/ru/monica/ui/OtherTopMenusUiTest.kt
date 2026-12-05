package takagi.ru.monica.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.steam.ui.SteamScreen
import takagi.ru.monica.ui.screens.*
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.*
import takagi.ru.monica.viewmodel.*
import java.io.File

/** Real page callers, not copies of their menu contents. Disposable application/user only. */
class OtherTopMenusUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val models = mutableListOf<ViewModel>()
    private lateinit var database: PasswordDatabase
    private lateinit var settings: SettingsManager
    private lateinit var original: AppSettings
    private lateinit var security: SecurityManager
    private lateinit var passwords: PasswordViewModel
    private var visible by mutableStateOf(true)
    private var settingsOpens = 0
    private var standalone by mutableStateOf(false)

    private fun <T : ViewModel> keep(model: T): T = model.also { models += it }

    @Before fun prepare() = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0)
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        security = SecurityManager(context)
        database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        settings = SettingsManager(context)
        original = settings.settingsFlow.first()
        settings.updateCategorySelectionUiMode(CategorySelectionUiMode.CHIP_MENU)
        passwords = keep(PasswordViewModel(PasswordRepository(database.passwordEntryDao()), security,
            strings = AppLocaleStringResolver(context)))
    }

    @After fun restore() {
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        models.forEach { it.viewModelScope.cancel() }
        runBlocking {
            settings.updateCategorySelectionUiMode(original.categorySelectionUiMode)
            settings.updateNoteGridLayout(original.noteGridLayout)
        }
        database.close()
    }

    private fun menuText(resource: Int) = compose.onNode(
        hasText(context.getString(resource)) and hasAnyAncestor(isPopup()))

    private fun openMenu() {
        compose.onNodeWithContentDescription(context.getString(R.string.more_options)).performClick()
        compose.onNode(isPopup()).assertIsDisplayed()
    }

    private fun capture(name: String) {
        val file = File(context.filesDir, "top-menu/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun walletTypeFilterAndSettingsKeepTheirCallbacks() {
        val repository = SecureItemRepository(database.secureItemDao())
        val strings = AppLocaleStringResolver(context)
        val cards = keep(BankCardViewModel(repository, strings = strings, sensitiveValueEncryptor = SensitiveValueEncryptor { it }))
        val documents = keep(DocumentViewModel(repository, strings = strings, sensitiveValueEncryptor = SensitiveValueEncryptor { it }))
        val addresses = keep(BillingAddressViewModel(repository))
        var tab by mutableStateOf(CardWalletTab.ALL)
        compose.setContent { if (visible) MonicaTheme {
            CardWalletScreen(cards, documents, addresses, passwords, {}, {}, {}, tab, { tab = it },
                { _, _, _, _, _, _ -> }, { _, _, _, _, _, _, _ -> },
                showStandaloneSettingsEntry = standalone, onOpenStandaloneSettings = { settingsOpens++ })
        } }
        assertEquals(CategorySelectionUiMode.CHIP_MENU, runBlocking { settings.settingsFlow.first().categorySelectionUiMode })
        openMenu(); capture("wallet")
        menuText(R.string.nav_settings).assertDoesNotExist()
        menuText(R.string.timeline_trash_title).assertIsDisplayed()
        // The supported filter mode keeps card types in the category menu.
        menuText(R.string.nav_documents_short).assertDoesNotExist()
        Espresso.pressBack()
        compose.onNodeWithContentDescription(context.getString(R.string.category)).performClick()
        menuText(R.string.nav_documents_short).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(CardWalletTab.DOCUMENTS, tab) }
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.runOnIdle { standalone = true }
        openMenu()
        menuText(R.string.nav_settings).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, settingsOpens) }
        compose.onNode(isPopup()).assertDoesNotExist()
    }

    @Test fun noteLayoutQuickActionPersistsAndSettingsStillOpens() {
        val notes = keep(NoteViewModel(SecureItemRepository(database.secureItemDao()), strings = AppLocaleStringResolver(context)))
        val model = keep(SettingsViewModel(settings))
        val bitwarden = keep(BitwardenViewModel(context.applicationContext as Application))
        runBlocking { settings.updateNoteGridLayout(false) }
        compose.setContent { if (visible) MonicaTheme {
            NoteListScreen(notes, model, {}, securityManager = security, passwordViewModel = passwords,
                bitwardenViewModel = bitwarden, showStandaloneSettingsEntry = standalone,
                onOpenStandaloneSettings = { settingsOpens++ })
        } }
        openMenu(); capture("notes")
        menuText(R.string.authenticator_layout_tile).performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.waitUntil(10_000) { model.settings.value.noteGridLayout }
        assertTrue(runBlocking { settings.settingsFlow.first().noteGridLayout })
        compose.runOnIdle { standalone = true }
        openMenu()
        menuText(R.string.authenticator_layout_standard).assertIsDisplayed()
        menuText(R.string.nav_settings).performClick()
        compose.runOnIdle { assertEquals(1, settingsOpens) }
        compose.onNode(isPopup()).assertDoesNotExist()
    }

    @Test fun steamSectionsAndQuickSettingsRemainReachable() {
        compose.setContent { if (visible) MonicaTheme {
            SteamScreen(showStandaloneSettingsEntry = standalone, onOpenStandaloneSettings = { settingsOpens++ })
        } }
        openMenu(); capture("steam")
        menuText(R.string.steam_add_account_button).assertIsDisplayed()
        menuText(R.string.steam_section_confirmations).performScrollTo().performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.runOnIdle { standalone = true }
        openMenu()
        menuText(R.string.refresh).assertIsDisplayed()
        menuText(R.string.nav_settings).performClick()
        compose.runOnIdle { assertEquals(1, settingsOpens) }
        compose.onNode(isPopup()).assertDoesNotExist()
        openMenu(); Espresso.pressBack()
        compose.onNode(isPopup()).assertDoesNotExist()
    }
}
