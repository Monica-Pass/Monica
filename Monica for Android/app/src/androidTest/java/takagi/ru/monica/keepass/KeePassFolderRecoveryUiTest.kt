package takagi.ru.monica.keepass

import android.app.Application
import android.os.Process
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.PasswordListContent
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.screens.KeePassNativeManagerScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.*

class KeePassFolderRecoveryUiTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** Optional prepare/reopen invocations exercise the same selection on either side of am force-stop. */
    @Test fun manageTwoFoldersThenReopenThePasswordPage() = runBlocking {
        val user = Process.myUid() / 100000
        check(user > 0) { "Use an isolated Android test user" }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        // ActivityScenario can route a secondary user's intent to the owner on MuMu.
        val launched = instrumentation.uiAutomation.executeShellCommand(
            "am start -W --user $user -n ${ctx.packageName}/androidx.activity.ComponentActivity")
        ParcelFileDescriptor.AutoCloseInputStream(launched).bufferedReader().use { check("Status: ok" in it.readText()) }
        val host = compose.runOnUiThread {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<ComponentActivity>().single { it.javaClass == ComponentActivity::class.java }
        }
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("folderPhase", "both")
        require(phase in setOf("prepare", "reopen", "both"))
        val run = args.getString("folderFixture")?.let(UUID::fromString) ?: UUID.randomUUID()
        val name = "folder_filter_${run.toString().replace("-", "")}"
        val marker = ctx.getSharedPreferences(name, 0)
        check(SecureStorageStartup.prepareWithRetry(ctx) is SecureStartupResult.Ready)
        val unlocked = SessionManager.isUnlocked.value
        SessionManager.markUnlocked()
        val security = SecurityManager(ctx)
        val room = PasswordDatabase.getDatabase(ctx)
        val dao = room.localKeePassDatabaseDao()
        val settings = SettingsManager(ctx)
        val local = LocalKeePassViewModel(ctx.applicationContext as Application, dao, security)
        val settingsModel = SettingsViewModel(settings)
        var database by mutableStateOf<LocalKeePassDatabase?>(null)
        var passwords by mutableStateOf<PasswordViewModel?>(null)
        val models = mutableListOf<PasswordViewModel>()
        var manager by mutableStateOf(false)
        var keepForReopen = false
        val formerPath = "Personal"
        fun text(id: Int) = host.getString(id)
        fun waitText(value: String) = compose.waitUntil(20_000) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
        fun file(db: LocalKeePassDatabase): File = File(ctx.filesDir, db.filePath).canonicalFile.also {
            check(db.name == name && it.parentFile == File(ctx.filesDir, "keepass").canonicalFile && it.name == "$name.kdbx")
        }
        fun digest(db: LocalKeePassDatabase) = MessageDigest.getInstance("SHA-256")
            .digest(file(db).readBytes()).joinToString("") { "%02x".format(it) }
        fun passwordModel() = PasswordViewModel(PasswordRepository(room.passwordEntryDao(), categoryDao = room.categoryDao()),
            security, context = ctx, localKeePassDatabaseDao = dao, strings = AppLocaleStringResolver(ctx),
            runStartupMaintenance = false).also { it.restoreAuthenticatedUiState(); models += it }

        try {
            compose.runOnUiThread { host.setContent {
                MonicaTheme {
                    val db = database
                    val vm = passwords
                    if (db != null && manager) KeePassNativeManagerScreen(db, local, {}, {})
                    else if (db != null && vm != null) PasswordListContent(viewModel = vm, settingsViewModel = settingsModel,
                        securityManager = security, keepassDatabases = listOf(db), mdbxDatabases = emptyList(),
                        bitwardenVaults = emptyList(), localKeePassViewModel = local, stackCardMode = StackCardMode.ALWAYS_EXPANDED,
                        onRenameCategory = {}, onDeleteCategory = {}, onPasswordClick = {},
                        onSelectionModeChange = { _, _, _, _, _, _, _, _ -> })
                }
            } }
            if (phase != "reopen") {
                check(!marker.contains("id") && dao.getAllDatabases().first().none { it.name == name })
                val old = settings.settingsFlow.first()
                check(marker.edit().putString("type", old.lastPasswordCategoryFilterType)
                    .putString("primary", old.lastPasswordCategoryFilterPrimaryId?.toString())
                    .putString("secondary", old.lastPasswordCategoryFilterSecondaryId?.toString())
                    .putString("path", old.lastPasswordCategoryFilterText).putString("uuid", old.lastPasswordCategoryFilterGroupUuid)
                    .putInt("pid", Process.myPid()).commit())
                local.createDatabase(name, "Synthetic Folder Test", KeePassStorageLocation.INTERNAL,
                    creationOptions = KeePassDatabaseCreationOptions(kdfAlgorithm = KeePassKdfAlgorithm.AES_KDF, transformRounds = 1))
                val db = withTimeout(20_000) { dao.getAllDatabases().first { rows -> rows.any { it.name == name } }.single { it.name == name } }
                check(marker.edit().putLong("id", db.id).commit())
                compose.runOnIdle { database = db; manager = true }
                for (folder in listOf(formerPath, "Work")) {
                    compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription(text(R.string.add)).fetchSemanticsNodes().isNotEmpty() }
                    compose.onNodeWithContentDescription(text(R.string.add)).performClick()
                    compose.onNodeWithText(text(R.string.keepass_native_create_group)).performClick()
                    compose.onNode(hasText(text(R.string.folder_name)) and hasSetTextAction()).performTextReplacement(folder)
                    compose.onNodeWithText(text(R.string.create)).performClick()
                    compose.waitUntil(20_000) { compose.onAllNodes(hasText(text(R.string.folder_name)) and hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
                    waitText(folder)
                }
                compose.runOnIdle { manager = false }
                for (folder in listOf(formerPath, "Work")) {
                    val browser = local.openNativeBrowser(db.id).getOrThrow()
                    val group = browser.groups.single { it.name == folder }
                    local.createNativeEntry(db.id, group.identity.groupUuid, listOf(KeePassFieldChange("Title", "Login in $folder"),
                        KeePassFieldChange("UserName", "fixture"), KeePassFieldChange("Password", "synthetic", true)),
                        browser.sourceRevision.sha256).getOrThrow()
                }
                // This is what older path-only shortcuts persist. It works while that path is unique.
                settings.updateLastPasswordCategoryFilter("keepass_group", db.id, text = formerPath)
                val vm = passwordModel()
                withTimeout(10_000) { vm.categoryFilter.first { it == CategoryFilter.KeePassGroupFilter(db.id, formerPath) } }
                compose.runOnIdle { passwords = vm }
                waitText("Login in Personal")
                compose.onNodeWithText("Login in Work").assertDoesNotExist()
                compose.runOnIdle { passwords = null }
                val browser = local.openNativeBrowser(db.id).getOrThrow()
                val personal = browser.groups.single { it.name == formerPath }
                local.renameNativeGroup(db.id, personal.identity.groupUuid, "Renamed", browser.sourceRevision.sha256).getOrThrow()
                check(marker.edit().putString("sha", digest(db)).putString("folder", personal.identity.groupUuid.toString()).commit())
                if (phase == "prepare") { keepForReopen = true; return@runBlocking }
                KeePassKdbxService.invalidateProcessCache(db.id)
            } else {
                assertNotEquals(marker.getInt("pid", -1), Process.myPid())
            }
            val db = requireNotNull(dao.getDatabaseById(marker.getLong("id", -1)))
            assertEquals(marker.getString("sha", null), digest(db))
            val restored = passwordModel()
            withTimeout(10_000) { restored.categoryFilter.first { it == CategoryFilter.KeePassGroupFilter(db.id, formerPath) } }
            compose.runOnIdle { database = db; passwords = restored }
            waitText(text(R.string.kp_list_reselect_folder))
            compose.onNodeWithText("Login in Work").assertDoesNotExist()
            compose.onNodeWithText("Login in Personal").assertDoesNotExist()
            compose.onNodeWithText(text(R.string.move_folder_database_root_target)).performClick()
            assertEquals(CategoryFilter.KeePassDatabase(db.id), restored.categoryFilter.value)
            val uuid = requireNotNull(marker.getString("folder", null))
            compose.runOnIdle { restored.setCategoryFilter(CategoryFilter.KeePassGroupFilter(db.id, formerPath, uuid)) }
            waitText("Login in Personal")
            compose.onNodeWithText("Login in Work").assertDoesNotExist()
            assertEquals(marker.getString("sha", null), digest(db))
        } finally {
            compose.runOnIdle { database = null; passwords = null; manager = false }
            for (model in models + local + settingsModel) model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            if (!keepForReopen && marker.contains("type")) {
                settings.updateLastPasswordCategoryFilter(requireNotNull(marker.getString("type", null)),
                    marker.getString("primary", null)?.toLong(), marker.getString("secondary", null)?.toLong(),
                    marker.getString("path", null), marker.getString("uuid", null))
                dao.getDatabaseById(marker.getLong("id", -1))?.let { db ->
                    val original = file(db)
                    KeePassKdbxService.invalidateProcessCache(db.id)
                    dao.deleteDatabaseById(db.id)
                    check(original.delete())
                }
                ctx.deleteSharedPreferences(name)
            }
            if (!unlocked) SessionManager.markLocked()
            compose.runOnUiThread { host.finish() }
        }
    }
}
