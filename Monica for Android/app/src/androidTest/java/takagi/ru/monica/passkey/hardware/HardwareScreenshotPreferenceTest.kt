package takagi.ru.monica.passkey.hardware

import android.content.Intent
import android.view.WindowManager
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.passkey.TrustedBrowsersActivity
import takagi.ru.monica.utils.SettingsManager

class HardwareScreenshotPreferenceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var settings: SettingsManager
    private lateinit var preference: HardwarePasskeyPreferenceFixture
    private var original = true
    @Before fun setup() = runBlocking {
        settings = SettingsManager(context)
        original = settings.settingsFlow.first().screenshotProtectionEnabled
        preference = HardwarePasskeyPreferenceFixture(context)
        HardwarePasskeyPreferences.setEnabled(context, true)
    }
    @After fun restore() = runBlocking {
        settings.updateScreenshotProtectionEnabled(original)
        preference.restore()
    }
    private fun enabled(value: Boolean) = runBlocking { settings.updateScreenshotProtectionEnabled(value) }
    private fun <T : android.app.Activity> assertFlag(scenario: ActivityScenario<T>, expected: Boolean) {
        compose.waitUntil(5000) {
            var matches = false
            scenario.onActivity { matches = (it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) == expected }
            matches
        }
    }
    @Test fun hardwareManagementFollowsPreferenceLiveAndAfterRecreation() {
        enabled(false)
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            assertFlag(scenario, false)
            enabled(true); assertFlag(scenario, true)
            enabled(false); assertFlag(scenario, false)
            scenario.recreate(); assertFlag(scenario, false)
            enabled(true); scenario.recreate(); assertFlag(scenario, true)
        }
    }
    @Test fun trustedBrowserActivityFollowsSamePreference() {
        enabled(true)
        ActivityScenario.launch<TrustedBrowsersActivity>(Intent(context, TrustedBrowsersActivity::class.java)).use { scenario ->
            assertFlag(scenario, true)
            enabled(false); assertFlag(scenario, false)
            scenario.recreate(); assertFlag(scenario, false)
        }
    }
    @Test fun pinDialogInheritsPreferenceAndBackgroundErasesPinFields() {
        enabled(false)
        ActivityScenario.launch<HardwareSecurityKeyActivity>(Intent(context, HardwareSecurityKeyActivity::class.java)).use { scenario ->
            assertFlag(scenario, false)
            scenario.onActivity { activity ->
                state(activity).value = state(activity).value.copy(
                    info = DeviceInfo(options = mapOf("clientPin" to true), pinUvAuthProtocols = listOf(2)),
                    pinDialog = true, pin = "synthetic", currentPin = "current-fixture", newPin = "new-fixture", confirmPin = "new-fixture")
            }
            var currentPinLabel = ""
            scenario.onActivity { currentPinLabel = it.getString(R.string.hardware_key_current_pin) }
            compose.onNodeWithText(currentPinLabel).assertExists()
            fun dialogFlag(expected: Boolean) {
                compose.waitUntil(5000) {
                    // Dialog presence is asserted separately; inspect Android's real window roots.
                    val roots = androidx.test.espresso.matcher.RootMatchers.isDialog()
                    var matched = false
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isRoot())
                        .inRoot(roots).check { root, error ->
                            if (error != null) throw error
                            val params = root.rootView.layoutParams as WindowManager.LayoutParams
                            matched = (params.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) == expected
                        }
                    matched
                }
            }
            dialogFlag(false)
            enabled(true); assertFlag(scenario, true); dialogFlag(true)
            enabled(false); assertFlag(scenario, false); dialogFlag(false)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.onActivity {
                val value = state(it).value
                assertEquals("", value.pin); assertEquals("", value.currentPin)
                assertEquals("", value.newPin); assertEquals("", value.confirmPin)
                assertFalse(value.pinDialog); assertNull(value.credentials)
            }
        }
    }
    @Suppress("UNCHECKED_CAST")
    private fun state(activity: HardwareSecurityKeyActivity) = HardwareSecurityKeyActivity::class.java
        .getDeclaredField("state\$delegate").apply { isAccessible = true }.get(activity) as MutableState<HardwareKeyUiState>
}
