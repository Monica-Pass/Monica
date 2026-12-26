package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.accountsync.*
import takagi.ru.monica.notifications.LoginService
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import takagi.ru.monica.ui.main.layout.AdaptiveMainScaffold
import takagi.ru.monica.ui.main.navigation.BottomNavItem
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assert
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.SettingsViewModel

class SettingsSearchInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = SettingsManager(context)
    private val model = SettingsViewModel(manager)
    private val store = androidx.lifecycle.ViewModelStore().apply { put("settings-search", model) }
    private lateinit var nav: NavHostController
    private lateinit var searchNavigation: SettingsSearchNavigation
    private var destructiveCalls = 0
    private var parentBackCalls = 0
    private lateinit var backDispatcher: OnBackPressedDispatcher

    @After fun finish() {
        compose.runOnIdle { store.clear() }
    }

    @Composable private fun Root(showTopBar: Boolean = true) {
        SettingsScreen(
            viewModel = model,
            onNavigateBack = { nav.popBackStack() },
            onResetPassword = { destructiveCalls++ },
            onSecurityQuestions = { destructiveCalls++ },
            onNavigateToMasterPasswordLocking = {},
            onSecurityAnalysis = { nav.navigate(Screen.SecurityAnalysis.route) },
            onNavigateToDeveloperSettings = { nav.navigate(Screen.DeveloperSettings.route) },
            onNavigateToOpenSourceLicenses = { nav.navigate(Screen.OpenSourceLicenses.route) },
            onClearAllData = { _, _, _, _, _, _ -> destructiveCalls++ },
            showTopBar = showTopBar,
        )
    }

    private fun show(dark: Boolean = false, large: Boolean = false, plus: Boolean = false, showTopBar: Boolean = true, dock: Boolean = false) {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        val localized = context.createConfigurationContext(configuration)
        compose.setContent {
            backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            BackHandler { parentBackCalls++ }
            nav = rememberNavController()
            val navigation = rememberSettingsSearchNavigation(nav)
            searchNavigation = navigation
            val density = LocalDensity.current.density
            val resultRegistryOwner = checkNotNull(LocalActivityResultRegistryOwner.current)
            val source = androidx.compose.runtime.remember(nav) {
                object : AccountSource {
                    override val navigate: (String) -> Unit = { nav.navigate(it) }
                    override val providers = mapOf(R.string.keepass_webdav_database_badge to "webdav", R.string.filter_bitwarden to "vault")
                    @Composable override fun notices() = listOf(
                        LoginNotice(LoginService.Bitwarden, 1, "Chrome · Windows 11"),
                        LoginNotice(LoginService.Steam, 1, "Steam Deck · Gaming Mode"),
                    )
                    @Composable override fun accounts() = listOf(
                        SyncAccount(R.string.keepass_webdav_database_badge, "cloud", "demo@example.org", "webdav", listOf(
                            SyncItem("Monica.kdbx", R.string.sync_status_synced_short, "webdav") {},
                            SyncItem("Work.mdbx", R.string.sync_status_synced_short, "webdav", TargetKind.MDBX) {},
                            SyncItem("Backup", R.string.sync_status_failed_short, "webdav", TargetKind.BACKUP, sync = null),
                        )),
                        SyncAccount(R.string.filter_bitwarden, "demo", "demo@example.net", "vault"),
                    )
                }
            }
            CompositionLocalProvider(
                LocalAccounts provides if (dock) source else null,
                LocalActivityResultRegistryOwner provides resultRegistryOwner,
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalDensity provides Density(density, if (large) 1.5f else 1f),
                LocalSettingsSearchNavigation provides navigation,
                takagi.ru.monica.ui.LocalReduceAnimations provides true, // MainActivity disables shared transitions.
            ) {
                MonicaTheme(darkTheme = dark) {
                    Box(Modifier.width(if (large) 320.dp else if (dock) 360.dp else 390.dp).fillMaxHeight()) {
                        NavHost(navController = nav, startDestination = "search-test") {
                            composable(ACCOUNTS_ROUTE) { AccountSyncScreen { nav.popBackStack() } }
                            composable("search-test") {
                                if (dock) {
                                    AdaptiveMainScaffold(true, listOf(BottomNavItem.Passwords, BottomNavItem.Authenticator,
                                        BottomNavItem.Passkey, BottomNavItem.CardWallet, BottomNavItem.Notes, BottomNavItem.Settings),
                                        BottomNavItem.Settings, {}) { insets ->
                                        Box(Modifier.padding(insets)) { Root(false) }
                                    }
                                } else Root(showTopBar)
                            }
                            composable(Screen.Settings.route) { Root(showTopBar) }
                            composable(Screen.DeveloperSettings.route) {
                                DeveloperSettingsScreen(model, onNavigateBack = { nav.popBackStack() }, onNavigateToLogs = {})
                            }
                            composable(Screen.OpenSourceLicenses.route) { OpenSourceLicensesScreen({ nav.popBackStack() }, {}) }
                            composable(Screen.AutofillSettings.route) {
                                AutofillSettingsV2Screen(
                                    onNavigateBack = { nav.popBackStack() },
                                    onNavigateToBlockedFields = {},
                                    onNavigateToSaveBlockedTargets = {},
                                )
                            }
                            composable(Screen.IconSettings.route) { IconSettingsScreen(model, onNavigateBack = { nav.popBackStack() }) }
                            composable(Screen.PasswordFieldCustomization.route) { PasswordFieldCustomizationScreen(model, onNavigateBack = { nav.popBackStack() }) }
                            composable(Screen.MasterPasswordLockingSettings.route) {
                                MasterPasswordLockingSettingsScreen(model, { nav.popBackStack() }, {}, {})
                            }
                            composable(Screen.BottomNavSettings.route) { BottomNavSettingsScreen(model, { nav.popBackStack() }) }
                            composable(Screen.Extensions.route) { ExtensionsScreen(onNavigateBack = { nav.popBackStack() }, isPlusActivated = plus) }
                            composable(Screen.FolderBackup.route) { FolderBackupScreen({ nav.popBackStack() },
                                takagi.ru.monica.repository.PasswordRepository(takagi.ru.monica.data.PasswordDatabase.getDatabase(androidx.compose.ui.platform.LocalContext.current).passwordEntryDao()),
                                takagi.ru.monica.repository.SecureItemRepository(takagi.ru.monica.data.PasswordDatabase.getDatabase(androidx.compose.ui.platform.LocalContext.current).secureItemDao())) }
                            composable(Screen.SyncBackup.route) { SyncBackupScreen(onNavigateBack = { nav.popBackStack() }) }
                            composable(Screen.PageAdjustmentCustomization.route) {
                                PageAdjustmentCustomizationScreen(model, { nav.popBackStack() }, {}, {}, {}, {}, {})
                            }
                            composable(Screen.AddButtonCustomization.route) { AddButtonCustomizationScreen(model, { nav.popBackStack() }) }
                            composable(Screen.PasswordListCustomization.route) { PasswordListCustomizationScreen(model, { nav.popBackStack() }) }
                            composable(Screen.PasswordCardAdjustment.route) { PasswordCardAdjustmentScreen(model, { nav.popBackStack() }) }
                            composable(Screen.AuthenticatorCardAdjustment.route) { AuthenticatorCardAdjustmentScreen(model, { nav.popBackStack() }) }
                            composable(Screen.SecurityAnalysis.route) { Box(Modifier.testTag("security_analysis_destination")) }
                        }
                    }
                }
            }
        }
    }

    @Test fun dockAndSwipe() = checkDock(false)

    @Test fun dockAndSwipeLarge() = checkDock(true)

    private fun checkDock(large: Boolean) {
        val suffix = if (large) "-large" else ""
        fun snapshot(name: String) {
            if (InstrumentationRegistry.getArguments().getString("capture") == "true") capture("$name$suffix.png")
        }
        show(dark = true, large = large, dock = true)
        compose.onNodeWithTag("sync_manage").assertIsDisplayed()
        snapshot("dock")
        val dock = compose.onNodeWithTag("sync_dock")
        val hero = compose.onNodeWithTag("settings_plus_card")
        val before = hero.fetchSemanticsNode().positionInRoot.y
        val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        dock.performTouchInput {
            if (large) {
                swipe(center, center - Offset(12.dp.toPx(), 120.dp.toPx()), 220)
            } else {
                down(center)
                moveTo(center - Offset(0f, touchSlop * .75f), 120L)
                moveTo(center - Offset(0f, 24.dp.toPx()), 120L)
                moveTo(center - Offset(0f, 120.dp.toPx()))
                up()
            }
        }
        compose.onNodeWithTag("sync_overview").assertDoesNotExist()
        check(hero.fetchSemanticsNode().positionInRoot.y < before)
        dock.performTouchInput {
            if (large) {
                swipe(center, center - Offset(190.dp.toPx(), 0f))
            } else {
                down(center)
                advanceEventTime(210L)
                moveTo(center - Offset(0f, 30.dp.toPx()))
                moveTo(center - Offset(0f, 240.dp.toPx()))
                up()
            }
        }
        compose.onNodeWithTag("sync_overview").assertIsDisplayed()
        compose.onNodeWithTag("overview_review_login").assertIsDisplayed()
        val steamRequest = compose.onNodeWithTag("overview_review_steam")
        if (!steamRequest.isDisplayed()) steamRequest.performScrollTo()
        steamRequest.assertIsDisplayed()
        compose.onNodeWithTag("overview_manage").assertExists()
        compose.onNodeWithTag("overview_sync_all").assertExists()
        snapshot("overview")
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithTag("sync_overview").assertDoesNotExist()
        openSearch()
        compose.onNodeWithTag("settings_search_input").assertIsDisplayed()
        snapshot("search")
        compose.onNodeWithTag("settings_search_bar").performTouchInput { swipe(center, center + Offset(22.dp.toPx(), 0f)) }
        compose.onNodeWithTag("settings_search_input").assertIsDisplayed()
        compose.onNodeWithTag("settings_search_bar").performTouchInput { swipe(center, center + Offset(90.dp.toPx(), 0f)) }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        compose.onNodeWithTag("sync_manage").performClick()
        compose.onNodeWithText("demo@example.org").performClick()
        compose.onNodeWithText("Monica.kdbx").assertIsDisplayed()
        compose.onNodeWithText("Work.mdbx").assertIsDisplayed()
        snapshot("accounts")
        compose.onNodeWithTag("account_add").performClick()
        compose.onNodeWithTag("account_providers").assertIsDisplayed()
    }

    private fun openSearch() {
        // A resumed Activity can precede registration of its first Compose root.
        // Wait for an actual search control before querying the new hierarchy.
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab")
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() ||
                compose.onAllNodesWithTag("settings_search_input")
                    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        if (compose.onAllNodesWithTag("settings_search_input").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("settings_search_fab").assertIsDisplayed().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("settings_search_input").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun query(text: String) {
        openSearch()
        compose.onNodeWithTag("settings_search_input").performTextReplacement(text)
    }

    private fun hasToggleableState() = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    private fun recordSearchFailure(label: String, block: () -> Unit) {
        try { block() } catch (error: Throwable) {
            File(context.filesDir, "settings-search-failure-$label.txt").writeText(error.stackTraceToString())
            throw error
        }
    }


    @Test fun versionDialogOpensLicensesThroughSettingsNavigation() {
        show()
        query("版本")
        compose.onNodeWithTag("settings_search_result_version").performClick()
        compose.onNodeWithText("版本", useUnmergedTree = false).performScrollTo().performClick()
        compose.onNodeWithTag("version-open-licenses").performScrollTo().performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.OpenSourceLicenses.route }
        compose.onNodeWithTag("licenses-back").performClick()
        compose.onNodeWithTag("version-info-dialog").assertDoesNotExist()
        assertEquals(0, destructiveCalls)
    }

    @Test fun licenseSearchOpensRealSubpageAndReturnsToQuery() {
        show(large = true)
        query("许可证")
        compose.onNodeWithTag("settings_search_result_open_source_licenses").performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.OpenSourceLicenses.route }
        compose.onNodeWithTag("licenses-back").performClick()
        compose.onNodeWithTag("settings_search_input").assertTextContains("许可证")
        assertEquals(0, destructiveCalls)
    }

    @Test fun everyDefinitionIsSearchableInEverySupportedLanguageWithoutReadingUserData() {
        val tags = listOf("en", "zh-CN", "zh-Hant-HK", "zh-Hant-TW", "lzh", "vi", "ja", "ko", "de", "fr", "es", "it", "ru", "pl", "pt-BR", "pt-PT")
        for (tag in tags) {
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            })
            val resourcesOnly = object : android.content.ContextWrapper(localized) {
                override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences =
                    error("Search must not read preferences: $name")
                override fun getFilesDir(): File = error("Search must not read stored user data")
                override fun getDatabasePath(name: String): File = error("Search must not read databases: $name")
            }
            for (plus in listOf(false, true)) {
                val entries = settingsSearchEntries(resourcesOnly, plus)
                val definitions = Setting.entries.filter { !it.legacyOnly && (!it.plusOnly || plus) }
                assertEquals("$tag: every UI definition must be indexed", definitions.size, entries.size)
                assertEquals(entries.size, entries.distinctBy { it.id }.size)
                for (setting in definitions) {
                    val id = localized.resources.getResourceEntryName(setting.titleRes)
                    val title = localized.getString(setting.titleRes)
                    val result = entries.single { it.id == id }
                    assertEquals(title, result.title)
                    assertTrue("$tag: missing title $id", searchSettings(entries, title).any { it.id == id })
                    if (result.summary.isNotBlank()) assertTrue("$tag: missing description $id",
                        searchSettings(entries, result.summary).any { it.id == id })
                    assertTrue(result.route.isNotBlank())
                }
            }
        }
    }

    @Test fun folderBackupSearchOpensUnconfiguredPageWithoutChangingSettings() {
        check(context.packageName.contains("folderbackup"))
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val security = takagi.ru.monica.security.SecurityManager(context)
            if (!security.isMasterPasswordSet()) check(security.setMasterPassword("Synthetic local master 332!"))
            check(security.unlockVaultWithPassword("Synthetic local master 332!"))
            takagi.ru.monica.security.SessionManager.markUnlocked()
            takagi.ru.monica.backup.FolderBackupRunner.foreground = true
            security.removeProtectedString("folder_backup_v1")
        }
        show(large = true)
        query("文件夹")
        compose.onNodeWithTag("settings_search_result_folder_backup_title").performClick()
        compose.onNodeWithTag("folder_backup_password").performScrollTo().assertIsDisplayed()
        assertEquals(Screen.FolderBackup.route, nav.currentDestination?.route)
        compose.onNodeWithTag("cloud_backup_back").performClick()
        compose.onNodeWithTag("settings_search_input").assertTextContains("文件夹")
        assertEquals(0, destructiveCalls)
    }

    @Test fun previouslyOmittedSettingsAndProtectedChildHaveTheirOwnResults() {
        val entries = settingsSearchEntries(context)
        for (id in listOf("autofill_keep_unlocked", "autofill_v2_blacklist", "autofill_v2_default_keepass_title",
            "autofill_v2_default_bitwarden_title", "autofill_v2_default_mdbx_title", "lan_title",
            "hyperos_hook_reset", "hyperos_drift_title", "update_auto_check", "icon_settings_password_page_title")) {
            val entry = entries.singleOrNull { it.id == id }
            assertTrue("Missing setting: $id", entry != null)
            assertTrue(searchSettings(entries, entry!!.title).any { it.id == id })
        }
        assertEquals(R.string.developer_settings, entries.single { it.id == "hyperos_hook_reset" }.focusTitleRes)
        assertEquals(Screen.Settings.route, entries.single { it.id == "hyperos_hook_reset" }.route)
    }

    @Test fun prfSearchOpensTheRealSwitchWithoutChangingTheChoice() {
        val prefs = takagi.ru.monica.autofill_ng.AutofillPreferences(context)
        val before = runBlocking { prefs.createPasskeysWithPrfEnabled.first() }
        show()
        query("PRF")
        compose.onNodeWithTag("settings_search_result_passkey_prf_setting").performScrollTo().performClick()
        compose.waitUntil(10000) { nav.currentDestination?.route == Screen.AutofillSettings.route }
        val row = compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true)
        row.assertIsDisplayed()
        assertEquals(before, runBlocking { prefs.createPasskeysWithPrfEnabled.first() })
        capture("settings-search-prf-opt-in.png")
    }

    @Test fun hiddenConditionalSettingLocatesItsParentWithoutEnablingIt() {
        val before = runBlocking { manager.settingsFlow.first() }.autofillAuthRequired
        try {
            runBlocking { manager.updateAutofillAuthRequired(false) }
            show()
            val zh = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
            query(zh.getString(R.string.autofill_keep_unlocked))
            compose.onNodeWithTag("settings_search_result_autofill_keep_unlocked").performScrollTo().performClick()
            compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.AutofillSettings.route }
            compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
            assertEquals(false, runBlocking { manager.settingsFlow.first() }.autofillAuthRequired)
            capture("settings-search-hidden-child.png")
            compose.runOnIdle { nav.popBackStack() }
            compose.onNodeWithTag("settings_search_input").assertTextContains(zh.getString(R.string.autofill_keep_unlocked))
        } finally { runBlocking { manager.updateAutofillAuthRequired(before) } }
    }

    @Test fun hyperOsCatalogIncludesAliasesAndLocalizedChildTitles() {
        val childTitles = listOf(R.string.hyperos_diagnostics_title, R.string.hyperos_module_title,
            R.string.default_manager_title, R.string.autofill_hyperos_save_compatibility,
            R.string.reduce_animations, R.string.hyperos_hook_reset, R.string.hyperos_hook_settings,
            R.string.hyperos_hook_chooser, R.string.hyperos_hook_hybrid, R.string.hyperos_drift_title)
        for (tag in listOf("en", "zh-CN", "zh-Hant-HK", "zh-Hant-TW", "lzh", "vi", "ja", "ko", "de", "fr", "es", "it", "ru", "pl", "pt-BR", "pt-PT")) {
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            })
            val entries = settingsSearchEntries(localized)
            val target = entries.singleOrNull { it.id == "hyperos_compatibility_title" }
            assertTrue("$tag: HyperOS compatibility is missing from the search catalog", target != null)
            assertEquals(Screen.Settings.route, target!!.route)
            assertEquals(R.string.developer_settings, target.focusTitleRes)
            assertTrue(target.path.contains(localized.getString(R.string.developer_settings)))
            val queries = listOf("hyperos", "  ＨＹＰＥＲＯＳ  ", "澎湃", "小米", "Xiaomi", "Redmi", "POCO", "LSPosed") +
                childTitles.map(localized::getString)
            for (query in queries) assertTrue("$tag: $query must find the protected HyperOS entry",
                searchSettings(entries, query).any { it.id == target.id })
            assertTrue(searchSettings(entries, "HyperOS nonexistent-setting-329").isEmpty())
        }
    }

    @Test fun hyperOsSearchLocatesProtectedEntryAndCancelPreservesQuery() = recordSearchFailure("cancel") {
        val before = runBlocking { manager.settingsFlow.first() }
        show()
        query("hyperos")
        compose.onNodeWithTag("settings_search_result_hyperos_compatibility_title").assertIsDisplayed()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        capture("settings-search-hyperos-results.png")
        compose.onNodeWithTag("settings_search_result_hyperos_compatibility_title").performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.Settings.route }
        val target = compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true)
        target.assertIsDisplayed().performClick()
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
        compose.onNodeWithText(localized.getString(R.string.verify_identity)).assertIsDisplayed()
        File(context.filesDir, "settings-search-dialog.txt").writeText(compose.onNode(isDialog()).printToString())
        assertEquals(Screen.Settings.route, nav.currentDestination?.route)
        compose.onNodeWithTag("hyperos_compatibility_screen").assertDoesNotExist()
        // Dialog-owned resources use the host Activity locale; the page context is localized above.
        compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
        assertEquals(before, runBlocking { manager.settingsFlow.first() })
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithTag("settings_search_input").assertTextContains("hyperos")
    }

    @Test fun hyperOsSearchReachesRealPageAfterPasswordVerificationInLargeText() = recordSearchFailure("verified") {
        val adaptiveFixture = context.packageName in setOf(
            "takagi.ru.monica.adaptive20261119", "takagi.ru.monica.adaptivefd20261119")
        check(context.packageName.contains("settingssearchfix") || adaptiveFixture) { "Isolated search fixture required" }
        val fixturePassword = if (adaptiveFixture) "SyntheticAdaptive329" else "SyntheticSearchPassword329"
        val security = takagi.ru.monica.security.SecurityManager(context)
        if (security.isMasterPasswordSet()) {
            assertTrue(security.verifyMasterPassword(fixturePassword))
        } else {
            assertTrue(security.setMasterPassword(fixturePassword))
        }
        val before = runBlocking { manager.settingsFlow.first() }
        val preferences = takagi.ru.monica.autofill_ng.AutofillPreferences(context)
        val saveBefore = runBlocking { preferences.isHyperOsSaveCompatibilityEnabled.first() }
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
        show(dark = true, large = true)
        query("澎湃 兼容")
        compose.onNodeWithTag("settings_search_result_hyperos_compatibility_title").assertIsDisplayed().performClick()
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed().performClick()
        compose.onNodeWithText(localized.getString(R.string.verify_identity)).assertIsDisplayed()
        File(context.filesDir, "settings-search-dialog.txt").writeText(compose.onNode(isDialog()).printToString())
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(fixturePassword)
        compose.onNodeWithText(localized.getString(R.string.confirm)).performClick()
        compose.waitUntil(20_000) { nav.currentDestination?.route == Screen.DeveloperSettings.route }
        compose.onNodeWithTag("developer_hyperos_compatibility_entry").performScrollTo().performClick()
        compose.onNodeWithTag("hyperos_compatibility_screen").assertIsDisplayed()
        compose.onNodeWithTag("hyperos_save_compatibility_setting").performScrollTo().assertIsDisplayed()
        capture("settings-search-hyperos-dark-large-target.png")
        assertEquals(before, runBlocking { manager.settingsFlow.first() })
        assertEquals(saveBefore, runBlocking { preferences.isHyperOsSaveCompatibilityEnabled.first() })
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithTag("developer_hyperos_compatibility_entry").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithTag("settings_search_input").assertTextContains("澎湃 兼容")
    }

    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(context.filesDir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test fun liveFillSearchOpensAutofillAndPreservesTheExistingPreference() {
        val preferences = takagi.ru.monica.autofill_ng.AutofillPreferences(context)
        val original = runBlocking { preferences.liveNotificationFill.first() }
        try {
            runBlocking { preferences.setLiveNotificationFill(true) }
            show()
            query("实况通知填充")
            compose.onNodeWithTag("settings_search_result_live_notification_fill").performClick()
            compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.AutofillSettings.route }
            val target = compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true)
            target.assertIsDisplayed()
            assertTrue(runBlocking { preferences.liveNotificationFill.first() })
            compose.onNodeWithText("实况通知填充").performClick()
            compose.waitUntil(5_000) { !runBlocking { preferences.liveNotificationFill.first() } }
            assertFalse(runBlocking { preferences.isActiveFillNotificationEnabled.first() })
        } finally {
            runBlocking { preferences.setLiveNotificationFill(original) }
        }
    }

    @Test fun keyboardResultNavigatesToSpecificRowWithoutTogglingAndReturnsToQuery() {
        val before = runBlocking { takagi.ru.monica.autofill_ng.AutofillPreferences(context).imeKeyboardOptions.first() }
        show()
        query("键盘 隐藏")
        compose.onNodeWithTag("settings_search_result_ime_hide_pin_preview_title").assertIsDisplayed()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        capture("settings-search-keyboard-results.png")
        compose.onNodeWithTag("settings_search_result_ime_hide_pin_preview_title").performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.AutofillSettings.route }
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
        capture("settings-search-keyboard-target.png")
        assertEquals(before, runBlocking { takagi.ru.monica.autofill_ng.AutofillPreferences(context).imeKeyboardOptions.first() })
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithTag("settings_search_input").assertTextContains("键盘 隐藏")
        compose.onNodeWithTag("settings_search_result_ime_hide_pin_preview_title").assertIsDisplayed()
    }

    @Test fun destructiveResultOnlyLocatesTheOriginalEntry() {
        val before = runBlocking { manager.settingsFlow.first() }
        show()
        query("清空数据")
        compose.onNodeWithTag("settings_search_result_clear_all_data").performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.Settings.route }
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, destructiveCalls)
        assertEquals(before, runBlocking { manager.settingsFlow.first() })
        compose.onNodeWithTag("settings_search_results").assertDoesNotExist()
        val zh = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        })
        listOf(Setting.PERMISSION_MANAGEMENT_TITLE, Setting.EXTENSIONS_TITLE, Setting.DEVELOPER_SETTINGS)
            .forEachIndexed { index, setting ->
                compose.onNode(hasText(zh.getString(setting.titleRes)) and hasClickAction())
                    .performScrollTo().assertIsDisplayed()
                capture("settings-clean-$index.png")
            }
        assertEquals(0, destructiveCalls)
        compose.runOnIdle { nav.popBackStack() }
        compose.onNodeWithTag("settings_search_input").assertTextContains("清空数据")
    }

    @Test fun aliasSearchAndIconNavigationWorkInDarkNarrowLargeText() {
        show(dark = true, large = true)
        query("ＧＲＯＫ bot")
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        compose.onNodeWithTag("settings_search_result_icon_settings_app_icon_title").assertIsDisplayed()
        capture("settings-search-dark-large.png")
        compose.onNodeWithTag("settings_search_result_icon_settings_app_icon_title").performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.IconSettings.route }
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun lazyPasswordFieldSettingsLocateTheRequestedField() {
        show()
        query("账号 用户名")
        compose.onNodeWithTag("settings_search_result_separate_username_account_title").performScrollTo().performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.PasswordFieldCustomization.route }
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun editorStyleSearchOnlyNavigatesAndPreservesPreferenceInLargeText() {
        val before = runBlocking { manager.settingsFlow.first() }.passwordContentEditorEnabled
        show(dark = true, large = true)
        query("编辑样式")
        compose.onNodeWithTag("settings_search_result_entry_editor_style").assertDoesNotExist()
        assertEquals(before, runBlocking { manager.settingsFlow.first() }.passwordContentEditorEnabled)
    }

    @Test fun firstSystemFieldStillReceivesSearchFocusAfterStylePickerIsInserted() {
        val before = runBlocking { manager.settingsFlow.first() }
        show()
        query("账号 用户名")
        compose.onNodeWithTag("settings_search_result_separate_username_account_title").performScrollTo().performClick()
        compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.PasswordFieldCustomization.route }
        compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
        capture("content-search-system-field.png")
        assertEquals(before, runBlocking { manager.settingsFlow.first() })
    }

    @Test fun localizedCatalogContainsUniqueConcreteItemsAndEmptySearchHasNoControls() {
        val zh = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
        val entries = settingsSearchEntries(zh)
        val plusEntries = settingsSearchEntries(zh, isPlusActivated = true)
        val plusOnlyIds = setOf("security_analysis", "validator_vibration", "copy_next_code_when_expiring")
        val baseIds = entries.map { it.id }.toSet()
        assertTrue(baseIds.intersect(plusOnlyIds).isEmpty())
        assertTrue("password_detail_security_analysis_title" in baseIds)
        assertEquals(baseIds + plusOnlyIds, plusEntries.map { it.id }.toSet())
        listOf(entries, plusEntries).forEach { catalog ->
            assertEquals(catalog.size, catalog.distinctBy { it.id }.size)
            assertTrue(catalog.none { it.id.startsWith("dedup_") || it.route == "dedup_engine" })
            assertEquals(Screen.Extensions.route, catalog.single { it.id == "smart_deduplication" }.route)
            listOf("webdav_backup", "onedrive_backup_title", "sync_backup_bitwarden_sync_title",
                "local_keepass_database", "mdbx_ui_manager_entry_title", "export_data", "import_data").forEach { id ->
                assertEquals(id, Screen.SyncBackup.route, catalog.single { it.id == id }.route)
            }
        }
        assertEquals(Screen.AutofillSettings.route, entries.single { it.id == "ime_hide_pin_preview_title" }.route)
        assertEquals(Screen.Settings.route, entries.single { it.id == "developer_settings" }.route)
        show()
        query("不可能存在的设置项")
        compose.onNodeWithTag("settings_search_results_empty").assertIsDisplayed()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        capture("settings-search-empty.png")
    }

    @Test fun backClosesSearchBeforeDelegatingToTheParentPage() {
        show(showTopBar = false)
        query("键盘 隐藏")
        compose.onNodeWithTag("settings_search_close").assertIsDisplayed()
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        compose.onNodeWithTag("settings_search_input").assertDoesNotExist()
        compose.onNodeWithTag("settings_search_results").assertDoesNotExist()
        compose.onNodeWithTag("settings_search_close").assertDoesNotExist()
        assertEquals("search-test", nav.currentDestination?.route)
        assertEquals(0, parentBackCalls)
        capture("settings-search-back-closed.png")
        compose.runOnIdle { backDispatcher.onBackPressed() }
        assertEquals(1, parentBackCalls)
    }

    @Test fun emptyFocusedSearchAndWhitespaceCanBeClosedWithoutLeavingSettings() {
        show(showTopBar = false)
        openSearch()
        compose.onNodeWithTag("settings_search_close").assertIsDisplayed()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        compose.onNodeWithTag("settings_search_close").assertDoesNotExist()
        query("   ")
        compose.onNodeWithTag("settings_search_close").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        openSearch()
        compose.onNodeWithTag("settings_search_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        assertEquals("search-test", nav.currentDestination?.route)
        assertEquals(0, parentBackCalls)
    }

    @Test fun bottomSearchExpandsThroughAnIntermediateWidthInTheProductionHostPolicy() {
        show(showTopBar = false)
        val fab = compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        val folded = fab.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        try {
            fab.performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("settings_search_input").assertIsFocused()
            compose.mainClock.advanceTimeBy(48)
            val expanding = compose.onNodeWithTag("settings_search_bar")
            val mid = expanding.fetchSemanticsNode().boundsInRoot.width
            compose.mainClock.advanceTimeBy(800)
            val open = expanding.fetchSemanticsNode().boundsInRoot.width
            assertTrue("Search widths: $folded → $mid → $open", folded < mid && mid < open)
            compose.onNodeWithTag("settings_search_close").assertIsDisplayed().performClick()
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun searchBackArrowRemainsReachableInDarkNarrowLargeText() {
        show(dark = true, large = true, showTopBar = false)
        query("ＧＲＯＫ bot")
        capture("settings-search-back-dark-large.png")
        compose.onNodeWithTag("settings_search_close").assertIsDisplayed().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()
        compose.onNodeWithTag("settings_search_input").assertDoesNotExist()
        compose.onNodeWithTag("settings_search_results").assertDoesNotExist()
        assertEquals(0, parentBackCalls)
    }

    @Test fun ordinaryUserShowsPlusHeroAndGatesPaidSecurityOverviewAcrossEntries() {
        val beforePlus = runBlocking { manager.settingsFlow.first() }.isPlusActivated
        try {
            runBlocking { manager.updatePlusActivated(false) }
            show(showTopBar = true, plus = false)
            compose.waitUntil(5_000) { !model.settings.value.isPlusActivated }
            compose.onNodeWithTag("settings_plus_card").assertIsDisplayed()
            compose.onNodeWithTag("settings_analysis_card").assertDoesNotExist()
            compose.onNodeWithTag("settings_toolbar_security_analysis").assertDoesNotExist()
            query("安全分析")
            compose.onNodeWithTag("settings_search_result_security_analysis").assertDoesNotExist()
            compose.onNodeWithTag("settings_search_result_password_detail_security_analysis_title").assertIsDisplayed()
            query("主密码")
            compose.onNodeWithTag("settings_search_result_master_password_and_locking").assertIsDisplayed()
        } finally {
            runBlocking { manager.updatePlusActivated(beforePlus) }
        }
    }

    @Test fun plusUserSwapsHeroToSecurityAnalysisAndAllowsSearchNavigation() {
        val beforePlus = runBlocking { manager.settingsFlow.first() }.isPlusActivated
        try {
            runBlocking { manager.updatePlusActivated(true) }
            show(showTopBar = true, plus = true)
            compose.waitUntil(5_000) { model.settings.value.isPlusActivated }
            compose.onNodeWithTag("settings_analysis_card").assertIsDisplayed()
            compose.onNodeWithTag("settings_plus_card").assertDoesNotExist()
            compose.onNodeWithTag("settings_toolbar_security_analysis").assertIsDisplayed()
            query("安全分析")
            compose.onNodeWithTag("settings_search_result_security_analysis").assertIsDisplayed().performClick()
            compose.waitUntil(10_000) { nav.currentDestination?.route == Screen.SecurityAnalysis.route }
            compose.onNodeWithTag("security_analysis_destination").assertExists()
            compose.runOnIdle { nav.popBackStack() }
            compose.onNodeWithTag("settings_search_input").assertTextContains("安全分析")
        } finally {
            runBlocking { manager.updatePlusActivated(beforePlus) }
        }
    }

    @Test fun compactResultsOmitSummaryAndRedundantPrefixAndScrimDismissesSearch() {
        val zh = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        })
        show(showTopBar = false)
        openSearch()
        compose.onNodeWithTag("settings_search_scrim").assertIsDisplayed()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
        compose.onNodeWithTag("settings_search_scrim").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("settings_search_fab").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings_search_fab").assertIsDisplayed()

        val summaryQuery = zh.getString(R.string.clear_all_data_subtitle)
        query(summaryQuery)
        compose.onNodeWithTag("settings_search_result_clear_all_data").assertIsDisplayed()
        compose.onNode(
            hasText(summaryQuery) and hasAnyAncestor(hasTestTag("settings_search_results"))
        ).assertDoesNotExist()
        compose.onNode(
            hasText("${zh.getString(R.string.settings_title)} › ${zh.getString(R.string.data_management)}") and
                hasAnyAncestor(hasTestTag("settings_search_results"))
        ).assertDoesNotExist()
        compose.onAllNodes(hasToggleableState()).assertCountEquals(0)
    }

    @Test fun everyIndexedSpecificSettingHasOneVisibleTargetOnItsRealPage() {
        val zh = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) })
        show(plus = true)
        val failures = mutableListOf<String>()
        val entries = settingsSearchEntries(zh, isPlusActivated = true).filter { it.focusTitleRes != 0 }
        for (entry in entries) {
            compose.runOnIdle { searchNavigation.open(entry) }
            try {
                compose.onNode(SemanticsMatcher.expectValue(SettingsSearchTarget, true), useUnmergedTree = true).assertIsDisplayed()
            } catch (error: AssertionError) {
                failures += "${entry.id}: ${error.message}"
                capture("settings-search-failure-${entry.id}.png")
            }
            compose.runOnIdle { nav.popBackStack() }
        }
        assertEquals(0, destructiveCalls)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
