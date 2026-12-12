package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.quickSetupTabOrder
import takagi.ru.monica.data.quickSetupVisibleTabs
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.SettingsViewModel

class QuickSetupDatabaseNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db by lazy { PasswordDatabase.getDatabase(context) }
    private val settings by lazy { SettingsManager(context) }
    private val model by lazy { SettingsViewModel(settings) }
    private val created = mutableListOf<Long>()
    private var closed = 0
    private var original: StorageTarget? = null
    private var originalCompleted = false
    private var isolated = false

    @Before fun isolatedVault() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allCreateIsolated") == "true" && args.getString("isolatedPackage") == context.packageName)
        isolated = true
        runBlocking {
            check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
            original = settings.allCreateDefaultDatabaseFlow.first()
            originalCompleted = settings.settingsFlow.first().quickSetupCompleted
            assertFalse(db.allCreateDatabaseRegistrations().first().hasMultiple)
        }
    }

    private fun register(): Long = runBlocking {
        db.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name = "Setup QA", filePath = "setup-test.kdbx")).also { created.add(it) }
    }

    private fun mount(fontScale: Float = 1f, onKeePass: () -> Unit = {}): StateRestorationTester {
        val restore = StateRestorationTester(compose)
        val security = SecurityManager(context)
        restore.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MonicaTheme(darkTheme = fontScale > 1f) {
                    QuickSetupScreen(model, security, { closed++ }, { closed++ }, {}, {}, {}, {}, {}, onKeePass, {}, {})
                }
            }
        }
        return restore
    }
    private fun next() = compose.onNodeWithTag("quick_setup_next").performClick()
    private fun back() = compose.onNodeWithTag("quick_setup_back").performClick()
    private fun page(name: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("quick_setup_$name").fetchSemanticsNodes().size == 1
        }
        compose.waitForIdle()
        if (InstrumentationRegistry.getArguments().getString("captureSetup") == "true" &&
            name in setOf("WELCOME", "PRESET", "DEFAULT_DATABASE", "READY")) {
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(context.cacheDir, "setup-$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
    private fun importPage() {
        for (step in listOf("WELCOME", "PRESET", "BOTTOM_NAV", "CUSTOMIZE", "SECURITY")) { page(step); next() }
        page("DATA_IMPORT")
    }
    private fun choose(key: String) = compose.onNodeWithTag("quick_setup_database_$key").performScrollTo().performClick()
    private fun saved() = runBlocking { settings.allCreateDefaultDatabaseFlow.first() }

    @Test fun localOnlySkipsDatabaseInBothDirectionsAndKeepsOldPreference() {
        val removed = StorageTarget.KeePass(9_999_999L, null)
        runBlocking { settings.setAllCreateDefaultDatabase(removed) }
        mount()
        importPage()
        next(); page("READY")
        compose.onNodeWithTag("quick_setup_ready_edit_DEFAULT_DATABASE").assertDoesNotExist()
        back(); page("DATA_IMPORT")
        next(); page("READY"); next()
        compose.waitUntil(8_000) { closed == 1 }
        assertEquals(removed, saved())
    }

    @Test fun importedRootIsStagedThroughRecreationAndUsedForTheNextAllCreate() {
        runBlocking { settings.setAllCreateDefaultDatabase(null) }
        var id = -1L
        val restoration = mount(fontScale = 1.4f) { id = register() }
        importPage()
        compose.onNodeWithTag("quick_setup_route_KEEPASS").performScrollTo().performClick()
        assertTrue(id > 0)
        next(); page("DEFAULT_DATABASE")
        compose.onNodeWithTag("quick_setup_database_remember").assertIsSelected()
        choose("keepass_$id")
        assertNull(saved())
        back(); page("DATA_IMPORT"); next(); page("DEFAULT_DATABASE")
        compose.onNodeWithTag("quick_setup_database_remember").assertIsSelected()
        choose("keepass_$id")
        restoration.emulateSavedInstanceStateRestore()
        page("DEFAULT_DATABASE")
        compose.onNodeWithTag("quick_setup_database_keepass_$id").assertIsSelected()
        assertNull(saved())
        next(); page("READY")
        val target = StorageTarget.KeePass(id, null)
        assertEquals(target, saved())
        assertEquals(target, runBlocking { settings.allCreateLocationFlow(db).first() })
        compose.onNodeWithTag("quick_setup_ready_edit_DEFAULT_DATABASE").performScrollTo().performClick()
        page("DEFAULT_DATABASE"); choose("remember"); next(); page("READY")
        assertNull(saved())
    }

    @Test fun choosingAPresetKeepsTheSavedNoteLayoutAndTheNoteSwitchUpdatesIt() {
        val previous = runBlocking { settings.settingsFlow.first() }
        try {
            // A returning user explicitly chose list view; applying the paged preset only changes navigation.
            runBlocking { settings.updateNoteGridLayout(false) }
            mount()
            page("WELCOME"); next(); page("PRESET")
            compose.onNodeWithTag("quick_setup_preset_PAGED").performScrollTo().performClick()
            next(); page("BOTTOM_NAV"); next(); page("CUSTOMIZE")
            compose.onNodeWithTag("quick_setup_section_NOTES").performScrollTo().performClick()
            val tiles = compose.onNodeWithTag("quick_setup_switch_note_tiles")
            tiles.performScrollTo().assertIsOff().performClick()
            compose.waitUntil(8_000) { model.settings.value.noteGridLayout }
            tiles.assertIsOn()
        } finally {
            runBlocking {
                settings.updateNoteGridLayout(previous.noteGridLayout)
                settings.updateQuickSetupNavigation(previous.quickSetupTabOrder(), previous.quickSetupVisibleTabs())
                settings.updateAutoHideBottomNavWhenSingleTab(previous.autoHideBottomNavWhenSingleTab)
            }
        }
    }

    @Test fun removedDraftIsNotSavedAndTheUserCanStillGoBack() {
        val id = register()
        runBlocking { settings.setAllCreateDefaultDatabase(StorageTarget.MonicaLocal(null)) }
        mount()
        importPage(); next(); page("DEFAULT_DATABASE")
        choose("keepass_$id")
        runBlocking { db.localKeePassDatabaseDao().deleteDatabaseById(id) }
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("quick_setup_database_unavailable_notice").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("quick_setup_next").assertIsNotEnabled()
        back(); page("DATA_IMPORT")
        assertEquals(StorageTarget.MonicaLocal(null), saved())
        next(); page("READY")
    }

    @After fun restore() {
        if (!isolated) return
        model.viewModelScope.cancel()
        runBlocking {
            created.forEach { db.localKeePassDatabaseDao().deleteDatabaseById(it) }
            settings.setAllCreateDefaultDatabase(original)
            settings.updateQuickSetupCompleted(originalCompleted)
        }
    }
}
