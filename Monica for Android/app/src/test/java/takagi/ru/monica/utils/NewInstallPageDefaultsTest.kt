package takagi.ru.monica.utils

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34], manifest = Config.NONE, application = Application::class)
class NewInstallPageDefaultsTest {
    @get:Rule val temp = TemporaryFolder()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val context by lazy {
        object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = temp.root
        }
    }
    private val file get() = context.preferencesDataStoreFile("settings")

    private fun installation(first: Long, updated: Long) {
        val pm = app.packageManager
        val info = pm.getPackageInfo(app.packageName, 0)
        info.firstInstallTime = first
        info.lastUpdateTime = updated
        shadowOf(pm).installPackage(info)
    }

    private suspend fun open(withDefaults: Boolean = true, action: suspend (DataStore<Preferences>) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(
                migrations = if (withDefaults) listOf(SettingsManager.NewInstallPageDefaults(context)) else emptyList(),
                scope = scope, produceFile = { file },
            )
            action(store)
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    @Test fun newInstallationExposesTheRequestedPagesAndAnImportedLayoutCanReplaceThem() = runBlocking {
        installation(100, 100)
        val manager = SettingsManager(app)
        val page = manager.exportPageAdjustmentSettings()
        with(page) {
            assertFalse(autoFocusSearchOnStartup)
            assertEquals("HIERARCHICAL", vaultV2LayoutMode)
            assertFalse(vaultOverviewEnabled)
            assertTrue(passwordListQuickFiltersEnabled && passwordListCategoryQuickFiltersEnabled)
            assertTrue(passwordListQuickFolderPathBannerEnabled && passwordListSystemBackToParentFolderEnabled)
            assertTrue(passwordListQuickAccessEnabled)
            assertEquals(listOf("USERNAME"), passwordCardDisplayFields)
            assertTrue(passwordCardShowAuthenticator && passwordCardHideOtherContentWhenAuthenticator)
            assertEquals("AUTO", stackCardMode)
            assertEquals("smart", passwordGroupMode)
            assertEquals("relaxed", passwordWebsiteStackMatchMode)
            assertEquals("TILE", authenticatorLayoutMode)
            assertEquals(listOf("ACCOUNT_NAME"), authenticatorCardDisplayFields)
            assertFalse(authenticatorCardHideCodeByDefault)
            assertEquals("ENABLED", validatorUnifiedProgressBar)
            assertTrue(validatorSmoothProgress)
            assertEquals("WAVE", validatorProgressBarStyle)
            assertTrue(hapticFeedbackEnabled && validatorVibrationEnabled && copyNextCodeWhenExpiring)
            assertEquals(1, hapticFeedbackStrength)
        }
        assertEquals(60, manager.settingsFlow.first().clipboardAutoClearSeconds)
        assertFalse(manager.settingsFlow.first().isPlusActivated)
        assertTrue(manager.settingsFlow.first().noteGridLayout)
        manager.updateNoteGridLayout(false)
        assertFalse(withTimeout(5_000) { manager.settingsFlow.first { !it.noteGridLayout } }.noteGridLayout)
        val restored = page.copy(vaultOverviewEnabled = true, passwordListQuickFiltersEnabled = false,
            passwordWebsiteStackMatchMode = "strict", authenticatorLayoutMode = "STANDARD", copyNextCodeWhenExpiring = false)
        manager.importPageAdjustmentSettings(restored)
        assertEquals(restored, manager.exportPageAdjustmentSettings())
    }

    @Test fun upgradeWithNoFileOrLayoutKeysAndUnknownInstallationKeepLegacyFallbacks() = runBlocking {
        for ((first, updated) in listOf(100L to 200L, 0L to 0L, 100L to 0L, 0L to 200L)) {
            installation(first, updated)
            open { assertEquals(emptyPreferences(), it.data.first()) }
            assertFalse(file.exists())
        }
    }

    @Test fun restoredOrPreviouslyUsedFileIsPreservedEvenWithFreshPackageTimes() = runBlocking {
        installation(100, 100)
        // Old defaults can be represented by no keys, only an unrelated key, or a partial customization.
        val interval = androidx.datastore.preferences.core.intPreferencesKey("clipboard_auto_clear_seconds")
        val prefs = listOf(emptyPreferences(), preferencesOf(interval to 0), preferencesOf(interval to 30), preferencesOf(stringPreferencesKey("language") to "ITALIAN"),
            preferencesOf(booleanPreferencesKey("password_list_quick_filters_enabled") to false,
                stringPreferencesKey("authenticator_card_display_fields") to "",
                booleanPreferencesKey("note_grid_layout") to false,
                stringPreferencesKey("password_card_display_mode") to "TITLE_ONLY"))
        for (expected in prefs) {
            open(withDefaults = false) { store ->
                store.edit { it[stringPreferencesKey("fixture")] = "write the file" }
                store.updateData { expected }
            }
            val before = file.readBytes()
            open { assertEquals(expected, it.data.first()) }
            assertArrayEquals(before, file.readBytes())
        }
    }

    @Test fun firstWriteInANewProfileSeedsOnceAndLaterLaunchesKeepUserChanges() = runBlocking {
        installation(200, 100)
        val banner = booleanPreferencesKey("password_list_quick_folder_path_banner_enabled")
        open { store ->
            store.edit { it[stringPreferencesKey("language")] = "ITALIAN" }
            assertEquals(true, store.data.first()[banner])
            store.edit { it[banner] = false }
        }
        val before = file.readBytes()
        open { assertEquals(false, it.data.first()[banner]) }
        installation(200, 300)
        open { assertEquals(false, it.data.first()[banner]) }
        assertArrayEquals(before, file.readBytes())
    }
}
