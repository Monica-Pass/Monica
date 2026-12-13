package takagi.ru.monica.ui.screens

import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.autofill_ng.core.AutofillServiceChecker
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.SettingsManager
import java.io.File
import java.util.Locale

/** Real settings writes and screen callbacks, isolated from system settings and user vaults. */
class AutofillSettingsBehaviorDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val preferences by lazy { AutofillPreferences(context) }
    private val manager by lazy { SettingsManager(context) }
    private var focus by mutableIntStateOf(0)
    private var mounted by mutableStateOf(true)
    private var installed = false
    private var blockedFields = 0
    private var blockedTargets = 0
    private val launched = mutableListOf<Intent>()
    private val permissions = mutableListOf<String>()
    private var grantPermission = false
    private val original = linkedMapOf<Int, Boolean>()
    private data class Toggle(val title: Int, val read: Flow<Boolean>, val write: suspend (Boolean) -> Unit)
    private val toggles by lazy { listOf(
        Toggle(R.string.autofill_v2_enable_service, preferences.isAutofillEnabled, preferences::setAutofillEnabled),
        Toggle(R.string.autofill_inline_suggestions, preferences.isInlineSuggestionsEnabled, preferences::setInlineSuggestionsEnabled),
        Toggle(R.string.password_suggestion_title, preferences.isPasswordSuggestionEnabled, preferences::setPasswordSuggestionEnabled),
        Toggle(R.string.autofill_v2_strict_match, preferences.isBitwardenStrictModeEnabled, preferences::setBitwardenStrictModeEnabled),
        Toggle(R.string.autofill_v2_subdomain_match, preferences.isBitwardenSubdomainMatchEnabled, preferences::setBitwardenSubdomainMatchEnabled),
        Toggle(R.string.autofill_identity_enhancement, preferences.isIdentityEnhancementEnabled, preferences::setIdentityEnhancementEnabled),
        Toggle(R.string.autofill_v2_respect_off, preferences.isV2RespectAutofillOffEnabled, preferences::setV2RespectAutofillOffEnabled),
        Toggle(R.string.autofill_save_enable, preferences.isRequestSaveDataEnabled, preferences::setRequestSaveDataEnabled),
        Toggle(R.string.autofill_save_update_duplicate, preferences.isAutoUpdateDuplicatePasswordsEnabled, preferences::setAutoUpdateDuplicatePasswordsEnabled),
        Toggle(R.string.autofill_save_show_notification, preferences.isShowSaveNotificationEnabled, preferences::setShowSaveNotificationEnabled),
        Toggle(R.string.autofill_save_smart_title, preferences.isSmartTitleGenerationEnabled, preferences::setSmartTitleGenerationEnabled),
        Toggle(R.string.autofill_save_app_info, preferences.isAutoSaveAppInfoEnabled, preferences::setAutoSaveAppInfoEnabled),
        Toggle(R.string.autofill_save_website_info, preferences.isAutoSaveWebsiteInfoEnabled, preferences::setAutoSaveWebsiteInfoEnabled),
        Toggle(R.string.autofill_auto_copy_otp, preferences.isAutoCopyOtpEnabled, preferences::setAutoCopyOtpEnabled),
        Toggle(R.string.autofill_v2_blacklist, preferences.isBlacklistEnabled, preferences::setBlacklistEnabled),
        Toggle(R.string.ime_key_vibration_title, preferences.imeKeyboardOptions.map { it.keyVibrationEnabled }, preferences::setImeKeyVibrationEnabled),
        Toggle(R.string.ime_scramble_pin_title, preferences.imeKeyboardOptions.map { it.scramblePin }, preferences::setImeScramblePin),
        Toggle(R.string.ime_hide_pin_preview_title, preferences.imeKeyboardOptions.map { it.hidePinPreview }, preferences::setImeHidePinPreview),
        Toggle(R.string.autofill_auth_required, manager.settingsFlow.map { it.autofillAuthRequired }, manager::updateAutofillAuthRequired),
        Toggle(R.string.autofill_keep_unlocked, manager.settingsFlow.map { it.autofillKeepUnlocked }, manager::updateAutofillKeepUnlocked),
        Toggle(R.string.live_notification_fill, preferences.isActiveFillNotificationEnabled, preferences::setActiveFillNotificationEnabled),
        Toggle(R.string.autofill_show_otp_notification, preferences.isOtpNotificationEnabled, preferences::setOtpNotificationEnabled),
    ) }
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I,
            options: ActivityOptionsCompat?) {
            permissions += input as String
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, grantPermission as O)
        }
    }
    private val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
    private lateinit var localized: android.content.Context

    @Before fun prepare() {
        assertTrue(runBlocking { SecureStorageStartup.prepareForEntry(context) } is SecureStartupResult.Ready)
        runBlocking { toggles.forEach { original[it.title] = it.read.first() } }
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(5_000) { compose.activity.hasWindowFocus() && !compose.activity.isChangingConfigurations &&
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
    }
    @After fun restore() {
        if (installed) { compose.runOnIdle { mounted = false }; compose.waitForIdle() }
        runBlocking { toggles.forEach { toggle -> original[toggle.title]?.let { toggle.write(it) } } }
    }
    private fun values() = runBlocking { toggles.associate { it.title to it.read.first() } }
    private fun show(language: Locale = Locale.ENGLISH, scale: Float = 1f, night: Boolean = false,
        restartOnFocus: Boolean = true, isHyperOs: Boolean = takagi.ru.monica.utils.DeviceUtils.isHyperOS()) {
        val config = Configuration(context.resources.configuration).apply { setLocale(language); fontScale = scale }
        localized = context.createConfigurationContext(config)
        val intercepting = object : ContextWrapper(localized) {
            override fun startActivity(intent: Intent) { launched += Intent(intent) }
            override fun startActivity(intent: Intent, options: android.os.Bundle?) { launched += Intent(intent) }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContext provides intercepting, LocalConfiguration provides config,
                LocalResources provides localized.resources, LocalLayoutDirection provides
                    if (config.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
                LocalDensity provides Density(LocalDensity.current.density * .9f, scale),
                LocalActivityResultRegistryOwner provides owner,
                LocalSettingsSearchNavigation provides SettingsSearchNavigation(focus) {}) {
                MonicaTheme(darkTheme = night) {
                    if (mounted) key(if (restartOnFocus) focus else 0) {
                        AutofillSettingsV2Screen({}, { blockedFields++ }, { blockedTargets++ }, isHyperOs)
                    }
                }
            }
        }
        installed = true
    }
    private fun locate(title: Int): SemanticsNodeInteraction {
        compose.runOnIdle { focus = title }
        val row = compose.onNodeWithText(localized.getString(title))
        compose.waitUntil(5_000) { compose.onAllNodesWithText(localized.getString(title)).fetchSemanticsNodes().isNotEmpty() }
        return row.performScrollTo().assertIsDisplayed()
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.uiAutomation.waitForIdle(300, 5000)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(context.getExternalFilesDir(null), "autofill-layout-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test fun regroupedSwitchesPersistIndependentlyAndDoNotRewriteSourceScopes() {
        val sources = runBlocking { preferences.v2DefaultScope.first() to preferences.saveCheckScope.first() }
        runBlocking { manager.updateAutofillAuthRequired(true) }
        show()
        for (toggle in toggles.filter { it.title !in setOf(R.string.live_notification_fill, R.string.autofill_show_otp_notification,
            R.string.autofill_auth_required) }) {
            val before = values()
            locate(toggle.title).assertIsToggleable().performClick()
            compose.waitUntil(5_000) { runBlocking { toggle.read.first() } != before[toggle.title] }
            assertEquals("Only the selected preference may change: ${localized.getString(toggle.title)}",
                before + (toggle.title to !before.getValue(toggle.title)), values())
            compose.runOnIdle { focus = 0 }
            locate(toggle.title).assertIsToggleable()
            assertEquals(!before.getValue(toggle.title), runBlocking { toggle.read.first() })
            locate(toggle.title).performClick()
            compose.waitUntil(5_000) { values() == before }
        }
        assertEquals(sources, runBlocking { preferences.v2DefaultScope.first() to preferences.saveCheckScope.first() })
    }

    @Test fun authenticationParentControlsVisibilityWithoutChangingRetentionChoice() {
        runBlocking { manager.updateAutofillAuthRequired(true); manager.updateAutofillKeepUnlocked(true) }
        show()
        locate(R.string.autofill_auth_required).performClick()
        compose.waitUntil(5_000) { !runBlocking { manager.settingsFlow.first().autofillAuthRequired } }
        compose.onNodeWithText(localized.getString(R.string.autofill_keep_unlocked)).assertDoesNotExist()
        assertTrue(runBlocking { manager.settingsFlow.first().autofillKeepUnlocked })
        locate(R.string.autofill_auth_required).performClick()
        locate(R.string.autofill_keep_unlocked).assertIsOn()
    }

    @Test fun notificationPermissionResultsAndOtpNavigationKeepTheirOriginalEffects() {
        assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED,
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS))
        runBlocking { preferences.setActiveFillNotificationEnabled(false); preferences.setOtpNotificationEnabled(false) }
        show()
        locate(R.string.live_notification_fill).performClick()
        compose.waitUntil(5_000) { permissions.size == 1 }
        assertFalse(runBlocking { preferences.isActiveFillNotificationEnabled.first() })
        grantPermission = true
        locate(R.string.live_notification_fill).performClick()
        compose.waitUntil(5_000) { runBlocking { preferences.isActiveFillNotificationEnabled.first() } }
        assertEquals(listOf(android.Manifest.permission.POST_NOTIFICATIONS, android.Manifest.permission.POST_NOTIFICATIONS), permissions)
        locate(R.string.live_notification_fill).performClick()
        compose.waitUntil(5_000) { !runBlocking { preferences.isActiveFillNotificationEnabled.first() } }
        assertEquals(2, permissions.size)
        locate(R.string.autofill_show_otp_notification).performClick()
        compose.waitUntil(5_000) { runBlocking { preferences.isOtpNotificationEnabled.first() } }
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, launched.single().action)
        assertEquals(context.packageName, launched.single().getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test fun systemAndManagementRowsKeepTheirDestinationsAndCallbacks() {
        show(isHyperOs = false)
        compose.onNodeWithText(localized.getString(R.string.hyperos_compatibility_title)).assertDoesNotExist()
        locate(R.string.autofill_v2_set_system_service).performClick()
        assertEquals(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, launched.last().action)
        assertEquals("package:${context.packageName}", launched.last().dataString)
        locate(R.string.ime_manage_input_methods).performClick()
        assertEquals(Settings.ACTION_INPUT_METHOD_SETTINGS, launched.last().action)
        locate(R.string.autofill_system_passkey_settings).performClick()
        assertTrue(launched.last().action in listOf(Settings.ACTION_CREDENTIAL_PROVIDER, Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS))
        locate(R.string.autofill_protection_entry_title).performClick()
        assertEquals("takagi.ru.monica.autofill_ng.protection.AutofillProtectionActivity", launched.last().component?.className)
        locate(R.string.hardware_key_trusted_browsers).performClick()
        assertEquals("takagi.ru.monica.passkey.TrustedBrowsersActivity", launched.last().component?.className)
        locate(R.string.autofill_blocked_fields_manage).performClick(); assertEquals(1, blockedFields)
        locate(R.string.autofill_save_blocked_targets_manage).performClick(); assertEquals(1, blockedTargets)
        locate(R.string.default_manager_title).performClick()
        compose.onNodeWithTag("default_manager_apply").assertExists()
    }

    @Test fun hyperOsShortcutVerifiesAndReturnsToAutofillWithoutChangingSettings() {
        val args = InstrumentationRegistry.getArguments()
        Assume.assumeTrue(android.os.Process.myUid() / 100000 > 0 &&
            args.getString("autofillIsolatedUser") == "true" && args.getString("isolatedPackage") == context.packageName)
        val password = requireNotNull(args.getString("testMasterPassword"))
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword(password))
        val before = runBlocking { manager.settingsFlow.first() to preferences.isHyperOsSaveCompatibilityEnabled.first() }
        assertFalse(before.first.disablePasswordVerification)
        show(Locale.SIMPLIFIED_CHINESE, isHyperOs = true)
        val entry = compose.onNodeWithTag("autofill_hyperos_compatibility_entry")
        val page = compose.onNodeWithTag("hyperos_compatibility_screen")
        val dialog = compose.onNode(isDialog())
        entry.performScrollTo().assertIsDisplayed().assertTextContains(localized.getString(R.string.hyperos_compatibility_title))
        capture("zh-hyperos-shortcut")
        entry.performClick()
        dialog.assertExists()
        page.assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.cancel)).performClick()
        dialog.assertDoesNotExist()
        page.assertDoesNotExist()

        fun verify() {
            entry.performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(password)
            compose.onNodeWithText(localized.getString(R.string.confirm)).performClick()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("hyperos_compatibility_screen").fetchSemanticsNodes().isNotEmpty() }
            page.assertIsDisplayed()
            compose.onNodeWithTag("hyperos_diagnostics_entry").assertIsDisplayed()
            compose.onNodeWithTag("developer_hyperos_compatibility_entry").assertDoesNotExist()
        }
        verify()
        compose.onNodeWithContentDescription(localized.getString(R.string.back)).performClick()
        entry.assertIsDisplayed()
        verify()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        entry.assertIsDisplayed()
        assertEquals(before, runBlocking { manager.settingsFlow.first() to preferences.isHyperOsSaveCompatibilityEnabled.first() })
        assertTrue(launched.isEmpty())
    }

    @Test fun hyperOsShortcutRevokesPendingVerificationOnPauseOrLock() {
        Assume.assumeTrue(android.os.Process.myUid() / 100000 > 0 &&
            InstrumentationRegistry.getArguments().getString("autofillIsolatedUser") == "true")
        show(isHyperOs = true)
        val entry = compose.onNodeWithTag("autofill_hyperos_compatibility_entry")
        val dialog = compose.onNode(isDialog())
        entry.performScrollTo().performClick()
        dialog.assertExists()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        dialog.assertDoesNotExist()
        entry.performScrollTo().performClick()
        dialog.assertExists()
        compose.runOnIdle { SecurityManager.clearRuntimeUnlockCache() }
        dialog.assertDoesNotExist()
        compose.onNodeWithTag("hyperos_compatibility_screen").assertDoesNotExist()
        entry.assertIsDisplayed()
    }

    @Test fun chineseLightLayoutKeepsTopAndLowerGroupsReachable() {
        show(Locale.SIMPLIFIED_CHINESE)
        capture("zh-light-top")
        locate(R.string.autofill_identity_enhancement); capture("zh-light-matching")
        locate(R.string.autofill_save_enable); capture("zh-light-save")
        locate(R.string.ime_key_vibration_title); capture("zh-light-keyboard")
        locate(R.string.autofill_blocked_fields_manage); capture("zh-light-exclusions")
    }

    @Test fun searchReopensCollapsedGroupsWithoutRemountingOrChangingPreferences() {
        show(restartOnFocus = false)
        val before = values()
        val sources = runBlocking { preferences.v2DefaultScope.first() to preferences.saveCheckScope.first() }
        val sections = listOf(
            R.string.autofill_match_settings_title to R.string.autofill_identity_enhancement,
            R.string.autofill_save_behavior_title to R.string.autofill_save_website_info,
            R.string.autofill_section_exclusions to R.string.autofill_blocked_fields_manage,
        )
        for ((section, target) in sections) {
            compose.runOnIdle { focus = 0 }
            compose.onNodeWithContentDescription(localized.getString(R.string.autofill_section_collapse,
                localized.getString(section))).performScrollTo().performClick()
            compose.onNodeWithText(localized.getString(target)).assertDoesNotExist()
            compose.runOnIdle { focus = target }
            // Do not call performScrollTo: the production search anchor must bring the row into view.
            compose.waitUntil(5_000) { compose.onAllNodesWithText(localized.getString(target))
                .fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(localized.getString(target)).assertIsDisplayed()
        }
        assertEquals(before, values())
        assertEquals(sources, runBlocking { preferences.v2DefaultScope.first() to preferences.saveCheckScope.first() })
    }

    @Test fun landscapeChineseKeepsSystemAndLowerActionsReachable() {
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(5_000) { compose.activity.hasWindowFocus() && !compose.activity.isChangingConfigurations &&
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        show(Locale.SIMPLIFIED_CHINESE)
        capture("zh-landscape-top")
        locate(R.string.autofill_v2_set_system_service).assertHasClickAction()
        locate(R.string.autofill_save_enable).assertIsToggleable(); capture("zh-landscape-save")
        val savedScope = runBlocking { preferences.saveCheckScope.first() }
        compose.onNodeWithTag("autofill-save-scope-setting").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("autofill-save-scope-custom").performClick()
        compose.onNodeWithTag("autofill-save-scope-local").performScrollTo().performClick()
        capture("zh-landscape-save-sheet")
        compose.onNodeWithTag("autofill-save-scope-save").assertIsDisplayed()
        compose.onNodeWithTag("autofill-save-scope-cancel").assertIsDisplayed().performClick()
        assertEquals(savedScope, runBlocking { preferences.saveCheckScope.first() })
        locate(R.string.autofill_blocked_fields_manage).assertHasClickAction()
    }

    @Test fun largeArabicDarkLayoutPreservesReadableActionsAndRtl() {
        show(Locale.forLanguageTag("ar"), 1.5f, true)
        capture("ar-dark-top")
        locate(R.string.autofill_identity_enhancement); capture("ar-dark-matching")
        locate(R.string.ime_key_vibration_title).assertIsToggleable(); capture("ar-dark-keyboard")
    }

    @Test fun setupGuidanceDisappearsWhenAutofillIsEnabled() {
        val disabled = AutofillServiceChecker.ServiceStatus(
            isServiceDeclared = true, isSystemEnabled = false, isAppEnabled = true,
            recommendations = listOf("Synthetic setup recommendation"),
        )
        var status by mutableStateOf(disabled)
        var openedSettings = false
        compose.setContent {
            MonicaTheme {
                if (mounted) AutofillStatusHeroCard(status, { openedSettings = true }, {})
            }
        }
        installed = true
        compose.onNodeWithText(context.getString(R.string.autofill_check_enable_system)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.autofill_status_go_to_settings)).performClick()
        assertTrue(openedSettings)
        compose.onNodeWithText(context.getString(R.string.autofill_status_recommendations_title)).performClick()
        compose.onNodeWithText("Synthetic setup recommendation").assertIsDisplayed()

        compose.runOnIdle { status = disabled.copy(isSystemEnabled = true, recommendations = emptyList()) }
        compose.onNodeWithText(context.getString(R.string.autofill_status_enabled)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.autofill_status_enabled_desc)).assertIsDisplayed()
        compose.onNodeWithText("Synthetic setup recommendation").assertDoesNotExist()
        listOf(R.string.autofill_status_recommendations_title, R.string.autofill_status_troubleshoot,
            R.string.autofill_status_go_to_settings, R.string.autofill_status_all_functional,
            R.string.autofill_status_summary_compatibility_issues, R.string.autofill_status_notices_title).forEach {
            compose.onNodeWithText(context.getString(it)).assertDoesNotExist()
        }

        compose.runOnIdle { status = disabled.copy(isSystemEnabled = true, isAppEnabled = false) }
        compose.onNodeWithText(context.getString(R.string.autofill_status_summary_app_disabled)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.autofill_status_go_to_settings)).assertDoesNotExist()
        compose.onNodeWithText("Synthetic setup recommendation").assertDoesNotExist()
    }

    @Test fun sectionMotionMovesFollowingContentAndHonorsReducedMotion() {
        var animations by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides animations) {
                MonicaTheme {
                    if (mounted) Column {
                        AutofillExpressiveSection("Synthetic section", Icons.Outlined.Settings,
                            AutofillSectionTone.PRIMARY, initiallyExpanded = false,
                            modifier = Modifier.testTag("section")) {
                            Text("Synthetic body", Modifier.height(120.dp))
                        }
                        Text("Following section", Modifier.testTag("following"))
                    }
                }
            }
        }
        installed = true
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun height() = compose.onNodeWithTag("section").fetchSemanticsNode().boundsInRoot.height
        fun click() = compose.onNodeWithText("Synthetic section").performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        fun frame(millis: Long) { compose.mainClock.advanceTimeBy(millis); compose.waitForIdle() }
        val collapsed = height()
        click()
        val samples = mutableListOf<Float>()
        repeat(18) {
            frame(16)
            samples += height()
            assertEquals(compose.onNodeWithTag("section").fetchSemanticsNode().boundsInRoot.bottom,
                compose.onNodeWithTag("following").fetchSemanticsNode().boundsInRoot.top, 1f)
        }
        frame(1000)
        val expanded = height()
        assertTrue(expanded > collapsed + 50f)
        assertTrue("Expansion must contain intermediate measured heights", samples.any { it > collapsed + 2f && it < expanded - 2f })
        click(); frame(1000)
        assertEquals(collapsed, height(), 1f)
        compose.onNodeWithText("Synthetic body").assertDoesNotExist()
        compose.runOnIdle { animations = false }
        // Recomposition and AnimatedVisibility disposal require two test-clock frames even
        // with Enter/ExitTransition.None; no elapsed animation is needed between endpoints.
        frame(32); click(); frame(32)
        assertEquals(expanded, height(), 1f)
        frame(64)
        assertEquals(expanded, height(), 1f)
        click(); frame(32)
        assertEquals(collapsed, height(), 1f)
        compose.mainClock.autoAdvance = true
    }
}
