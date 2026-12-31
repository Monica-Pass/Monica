package takagi.ru.monica.passkey.hardware

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.passkey.TrustedBrowsersActivity
import takagi.ru.monica.utils.SettingsManager
import java.io.File

/** Real Activity/window captures with synthetic device metadata and no physical key operation. */
class HardwareKeyVisualDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private lateinit var saved: AppSettings
    private lateinit var preference: HardwarePasskeyPreferenceFixture
    private lateinit var font: String
    private fun shell(command: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText().trim() }
    @Before fun setup() = runBlocking {
        saved = SettingsManager(context).settingsFlow.first()
        preference = HardwarePasskeyPreferenceFixture(context)
        HardwarePasskeyPreferences.setEnabled(context, true)
        font = shell("settings get system font_scale")
        SettingsManager(context).updateScreenshotProtectionEnabled(false)
    }
    @After fun restore() = runBlocking {
        shell("settings put system font_scale $font")
        SettingsManager(context).apply {
            updateThemeMode(saved.themeMode)
            updateLanguage(saved.language)
            updateScreenshotProtectionEnabled(saved.screenshotProtectionEnabled)
        }
        preference.restore()
    }
    private fun configure(language: Language, theme: ThemeMode, scale: String = "1.0") = runBlocking {
        shell("settings put system font_scale $scale")
        SettingsManager(context).apply { updateLanguage(language); updateThemeMode(theme) }
    }
    private fun <T: android.app.Activity> ready(scenario: ActivityScenario<T>, landscape: Boolean = false) {
        scenario.onActivity { it.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(5000) {
            var ready = false
            scenario.onActivity { ready = it.hasWindowFocus() && !it.isChangingConfigurations &&
                (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape &&
                it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0 }
            ready
        }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        // Compose idleness does not include WindowManager's Activity enter transition.
        instrumentation.uiAutomation.waitForIdle(500, 5_000)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    @Test fun lightChineseManagementAndPinDialog() {
        configure(Language.CHINESE, ThemeMode.LIGHT)
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            ready(scenario)
            capture("hardware-334-light-disconnected")
            scenario.onActivity { state(it).value = state(it).value.copy(info = DeviceInfo(
                versions = listOf("FIDO_2_0", "FIDO_2_1"), aaguid = Aaguid(ByteArray(16) { it.toByte() }),
                firmwareVersion = 328707, options = mapOf("clientPin" to false, "rk" to true), pinUvAuthProtocols = listOf(2)), transport = "usb") }
            compose.onNodeWithTag("hardware-info-card").performScrollTo().assertIsDisplayed()
            capture("hardware-334-light-connected")
            var setPin = ""
            scenario.onActivity { setPin = it.getString(R.string.hardware_key_set_pin) }
            compose.onNodeWithText(setPin).performScrollTo().performClick()
            compose.onNode(isDialog()).assertExists()
            capture("hardware-334-light-pin-dialog")
        }
    }
    @Test fun darkArabicLargeTextKeepsManagementActionsReachable() {
        configure(Language.ARABIC, ThemeMode.DARK, "1.5")
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            ready(scenario)
            var usb = ""; var back = ""
            scenario.onActivity {
                assertEquals(android.view.View.LAYOUT_DIRECTION_RTL, it.resources.configuration.layoutDirection)
                assertEquals(1.5f, it.resources.configuration.fontScale, 0.01f)
                usb = it.getString(R.string.hardware_key_find_usb); back = it.getString(R.string.hardware_key_back)
            }
            compose.onNodeWithText(usb).performScrollTo().assertIsDisplayed().assertIsEnabled()
            capture("hardware-334-dark-arabic-large")
            compose.onNodeWithContentDescription(back).assertIsDisplayed().performClick()
        }
    }
    @Test fun landscapeManagementAndBrowserConsentRemainUsable() {
        configure(Language.ENGLISH, ThemeMode.LIGHT)
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            ready(scenario, landscape = true)
            var usb = ""
            scenario.onActivity { usb = it.getString(R.string.hardware_key_find_usb) }
            compose.onNodeWithText(usb).performScrollTo().assertIsDisplayed().assertIsEnabled()
            capture("hardware-334-landscape")
        }
        ActivityScenario.launch<TrustedBrowsersActivity>(Intent(context, TrustedBrowsersActivity::class.java)).use { scenario ->
            ready(scenario)
            compose.waitUntil(5000) { compose.onAllNodesWithTag("trusted-browser-builtin-org.mozilla.firefox").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("trusted-browser-builtin-org.mozilla.firefox").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("trusted-browser-org.mozilla.firefox").assertDoesNotExist()
            compose.onNodeWithTag("trusted-browser-software-org.mozilla.firefox").assertDoesNotExist()
            capture("hardware-334-trusted-browsers")
        }
    }
    @Test fun trustedAppsShowsSeparateScopesForInstalledBrowser() {
        configure(Language.CHINESE, ThemeMode.LIGHT)
        ActivityScenario.launch<TrustedBrowsersActivity>(Intent(context, TrustedBrowsersActivity::class.java)).use { scenario ->
            ready(scenario)
            val hardware = "trusted-browser-com.android.chromium"
            compose.waitUntil(10000) { compose.onAllNodesWithTag(hardware).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(hardware).assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithTag("trusted-browser-software-com.android.chromium").assertIsDisplayed().assertIsEnabled()
            capture("hardware-334-trusted-browsers")
        }
    }

    @Test fun trustedAppsLargeTextKeepsGuideAndDetailsReachable() {
        configure(Language.CHINESE, ThemeMode.DARK, "1.4")
        ActivityScenario.launch<TrustedBrowsersActivity>(Intent(context, TrustedBrowsersActivity::class.java)).use { scenario ->
            ready(scenario)
            val row = "trusted-browser-row-com.android.chromium"
            compose.waitUntil(10000) { compose.onAllNodesWithTag(row).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("trust-guide").performClick()
            var hint = ""
            scenario.onActivity {
                assertEquals(1.4f, it.resources.configuration.fontScale, 0.01f)
                hint = it.getString(R.string.hardware_key_trusted_browsers_hint)
            }
            compose.onNodeWithText(hint).assertIsDisplayed()
            compose.onNodeWithTag("trust-guide").performClick()
            compose.onNodeWithText(hint).assertDoesNotExist()
            compose.onNodeWithTag(row).performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("SHA-256", substring = true).performScrollTo().assertIsDisplayed()
            capture("trusted-apps-large-details")
            instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            compose.waitUntil(5000) { compose.onAllNodesWithText("SHA-256", substring = true).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("trusted-browser-software-com.android.chromium").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("trusted-browser-com.android.chromium").performScrollTo().assertIsDisplayed()
            capture("trusted-apps-large")
        }
    }

    @Test fun landscapeManagementKeepsConnectionActionReachable() {
        configure(Language.CHINESE, ThemeMode.LIGHT)
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            ready(scenario, landscape = true)
            var usb = ""; var back = ""
            scenario.onActivity {
                usb = it.getString(R.string.hardware_key_find_usb)
                back = it.getString(R.string.hardware_key_back)
            }
            compose.onNodeWithText(usb).performScrollTo().assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithContentDescription(back).assertIsDisplayed().assertHasClickAction()
            capture("hardware-334-redesign-landscape")
        }
    }
    @Suppress("UNCHECKED_CAST")
    private fun state(activity: HardwareSecurityKeyActivity) = HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate")
        .apply { isAccessible = true }.get(activity) as MutableState<HardwareKeyUiState>
}
