package takagi.ru.monica.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager

class AllCreateDatabaseInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings = SettingsManager(context)
    private val db by lazy { PasswordDatabase.getDatabase(context) }
    private val row = "all_create_default_database_setting"
    private val sheet = "all_create_default_database_sheet"
    private val prefix = "all_create_default_database_option_"

    @Before fun isolatedProfile() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allCreateIsolated") == "true" &&
            args.getString("isolatedPackage") == context.packageName)
    }

    private fun openSheet() {
        compose.waitUntil(8_000) { compose.onAllNodes(hasTestTag(row) and isEnabled())
            .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        compose.onNodeWithTag(row).performScrollTo().performClick()
        compose.onNodeWithTag(sheet).assertExists()
    }

    @Test fun settingsSelectsRegisteredRootsAndDismissDoesNotChangeThem() {
        val kp = runBlocking { db.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name = "QA KeePass", filePath = "test-only.kdbx")) }
        val md = runBlocking { db.localMdbxDatabaseDao().insertDatabase(LocalMdbxDatabase(name = "QA MDBX", filePath = "test-only.mdbx", engineType = MdbxEngineType.RUST_MDBX2.name)) }
        val bw = runBlocking { db.bitwardenVaultDao().insert(BitwardenVault(
            email = "test-create@example.invalid", accountKey = "create-settings-${java.util.UUID.randomUUID()}")) }
        val lastFolder = runBlocking { db.categoryDao().insert(Category(name = "QA folder")) }
        val last = StorageTarget.MonicaLocal(lastFolder)
        runBlocking { settings.setAllCreateDefaultDatabase(null); settings.rememberCreatedLocation(last) }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                MonicaTheme(darkTheme = true) { SyncBackupScreen(onNavigateBack = {}) }
            }
        }
        for ((key, expected) in listOf("local" to StorageTarget.MonicaLocal(null), "mdbx_$md" to StorageTarget.Mdbx(md),
            "keepass_$kp" to StorageTarget.KeePass(kp, null), "bitwarden_$bw" to StorageTarget.Bitwarden(bw, null),
            "remember" to null)) {
            openSheet()
            if (key == "local" && InstrumentationRegistry.getArguments().getString("allCreateCapture") == "true") {
                compose.waitForIdle()
                val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                java.io.File(context.cacheDir, "all-create-setting.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
            compose.onNodeWithTag(sheet).performScrollToNode(hasTestTag(prefix + key))
            compose.onNodeWithTag(prefix + key).performClick()
            compose.waitUntil(8_000) { compose.onAllNodesWithTag(sheet).fetchSemanticsNodes().isEmpty() }
            runBlocking {
                assertEquals(expected, SettingsManager(context).allCreateDefaultDatabaseFlow.first())
                assertEquals(expected ?: last, settings.allCreateLocationFlow(db).first())
            }
        }
        openSheet()
        compose.onNodeWithTag("all_create_default_database_close").performClick()
        assertEquals(last, runBlocking { settings.allCreateLocationFlow(db).first() })
    }

    @Test fun removedDefaultFallsBackToLastValidLocationAndThenToLocal() = runBlocking {
        val md = db.localMdbxDatabaseDao().insertDatabase(LocalMdbxDatabase(name = "QA removed", filePath = "absent.mdbx", engineType = MdbxEngineType.RUST_MDBX2.name))
        val kp = db.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name = "QA last", filePath = "absent.kdbx"))
        val last = StorageTarget.KeePass(kp, "Accounts:work")
        settings.setAllCreateDefaultDatabase(StorageTarget.Mdbx(md, "folder"))
        settings.rememberCreatedLocation(last)
        assertEquals(StorageTarget.Mdbx(md), settings.allCreateLocationFlow(db).first())
        db.localMdbxDatabaseDao().deleteDatabaseById(md)
        assertEquals(last, settings.allCreateLocationFlow(db).first())
        db.localKeePassDatabaseDao().deleteDatabaseById(kp)
        assertEquals(StorageTarget.MonicaLocal(null), settings.allCreateLocationFlow(db).first())
        // A missing registration is never silently rewritten into a fixed local preference.
        assertEquals(StorageTarget.Mdbx(md), settings.allCreateDefaultDatabaseFlow.first())
    }
}
