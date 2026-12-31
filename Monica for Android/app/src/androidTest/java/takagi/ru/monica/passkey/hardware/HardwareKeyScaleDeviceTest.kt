package takagi.ru.monica.passkey.hardware

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.utils.SettingsManager

/** Measures the actual standalone Activity, including persisted settings and recreation. */
class HardwareKeyScaleDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings get() = SettingsManager(context)
    private lateinit var original: AppSettings
    private lateinit var hardwarePreference: HardwarePasskeyPreferenceFixture

    @Before fun prepare() = runBlocking {
        original = settings.settingsFlow.first()
        hardwarePreference = HardwarePasskeyPreferenceFixture(context)
        HardwarePasskeyPreferences.setEnabled(context, true)
        settings.updateReduceAnimations(true)
        settings.updateInterfaceScalePercent(80)
    }

    @After fun restore() = runBlocking {
        settings.updateInterfaceScalePercent(original.interfaceScalePercent)
        original.interfaceScaleDisplayPercent?.let { settings.updateInterfaceScaleDisplayPercent(it) }
        settings.updateReduceAnimations(original.reduceAnimations)
        hardwarePreference.restore()
    }

    @Test fun standalonePageAppliesSavedScaleLiveChangesAndRecreation() {
        ActivityScenario.launch<HardwareSecurityKeyActivity>(
            Intent(context, HardwareSecurityKeyActivity::class.java)
        ).use { scenario ->
            val smallWidth = assertScale(scenario, 0.8f)
            runBlocking { settings.updateInterfaceScaleDisplayPercent(130) }
            val largeWidth = assertScale(scenario, 1.17f)
            assertEquals("Navigation target must physically resize with the page", 1.17f / 0.8f,
                largeWidth / smallWidth, 0.08f)
            scenario.recreate()
            assertScale(scenario, 1.17f)
            var usb = ""
            scenario.onActivity { usb = it.getString(R.string.hardware_key_find_usb) }
            compose.onNodeWithText(usb).performScrollTo().assertIsDisplayed().assertIsEnabled()
        }
    }

    @Test fun providerWindowScalesWithoutAuthorizingMissingRequests() {
        runBlocking { settings.updateInterfaceScaleDisplayPercent(90) }
        for (action in listOf(HardwareSecurityKeyActivity.ACTION_CREATE, HardwareSecurityKeyActivity.ACTION_GET)) {
            ActivityScenario.launch<HardwareSecurityKeyActivity>(
                Intent(context, HardwareSecurityKeyActivity::class.java).setAction(action)
            ).use { scenario ->
                assertScale(scenario, 0.81f)
                compose.onNodeWithTag("hardware-error").assertIsDisplayed()
                compose.onNodeWithTag("hardware-perform").assertDoesNotExist()
            }
        }
    }

    @Test fun pinDialogRetainsPageDensityAndSystemFontScale() {
        ActivityScenario.launch<HardwareSecurityKeyActivity>(
            Intent(context, HardwareSecurityKeyActivity::class.java)
        ).use { scenario ->
            assertScale(scenario, 0.8f)
            var expectedDensity = 0f
            var expectedFontScale = 0f
            var pinLabel = ""
            scenario.onActivity {
                expectedDensity = it.resources.displayMetrics.density * 0.8f
                expectedFontScale = it.resources.configuration.fontScale
                pinLabel = it.getString(R.string.hardware_key_new_pin)
                @Suppress("UNCHECKED_CAST")
                val state = HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate")
                    .apply { isAccessible = true }.get(it) as MutableState<HardwareKeyUiState>
                state.value = state.value.copy(info = DeviceInfo(options = mapOf("clientPin" to false)),
                    transport = "usb", pinDialog = true)
            }
            compose.onNode(isDialog()).assertIsDisplayed()
            val density = compose.onNodeWithText(pinLabel, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().layoutInfo.density
            assertEquals(expectedDensity, density.density, 0.01f)
            assertEquals(expectedFontScale, density.fontScale, 0.01f)
        }
    }

    @Test fun enlargedPinDialogKeepsFieldsAndCancelReachable() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand(command)).bufferedReader().use { it.readText().trim() }
        val savedFont = shell("settings get system font_scale")
        try {
            shell("settings put system font_scale 1.5")
            runBlocking { settings.updateInterfaceScaleDisplayPercent(130) }
            ActivityScenario.launch<HardwareSecurityKeyActivity>(
                Intent(context, HardwareSecurityKeyActivity::class.java)
            ).use { scenario ->
                assertScale(scenario, 1.17f)
                var pinLabel = ""; var confirmLabel = ""; var saveLabel = ""; var cancelLabel = ""
                scenario.onActivity {
                    assertEquals(1.5f, it.resources.configuration.fontScale, 0.01f)
                    pinLabel = it.getString(R.string.hardware_key_new_pin)
                    confirmLabel = it.getString(R.string.hardware_key_confirm_pin)
                    saveLabel = it.getString(R.string.hardware_key_save_pin)
                    cancelLabel = it.getString(R.string.hardware_key_cancel)
                    @Suppress("UNCHECKED_CAST")
                    val state = HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate")
                        .apply { isAccessible = true }.get(it) as MutableState<HardwareKeyUiState>
                    state.value = state.value.copy(info = DeviceInfo(options = mapOf("clientPin" to false)),
                        transport = "usb", pinDialog = true)
                }
                compose.onNode(hasSetTextAction() and hasText(pinLabel)).performScrollTo()
                    .assertIsDisplayed().performTextInput("123456")
                compose.onNode(hasSetTextAction() and hasText(confirmLabel)).performScrollTo()
                    .assertIsDisplayed().performTextInput("123456")
                compose.onNodeWithText(saveLabel).assertIsDisplayed().assertIsEnabled()
                compose.onNodeWithText(cancelLabel).assertIsDisplayed().performClick()
                compose.onNode(isDialog()).assertDoesNotExist()
                scenario.onActivity {
                    @Suppress("UNCHECKED_CAST")
                    val state = HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate")
                        .apply { isAccessible = true }.get(it) as MutableState<HardwareKeyUiState>
                    assertEquals("", state.value.newPin)
                    assertEquals("", state.value.confirmPin)
                }
            }
        } finally { shell("settings put system font_scale $savedFont") }
    }

    private fun assertScale(scenario: ActivityScenario<HardwareSecurityKeyActivity>, multiplier: Float): Float {
        var back = ""
        var baseDensity = 0f
        var fontScale = 0f
        scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            back = it.getString(R.string.hardware_key_back)
            baseDensity = it.resources.displayMetrics.density
            fontScale = it.resources.configuration.fontScale
        }
        val expected = baseDensity * multiplier
        var observed: Float? = null
        try {
            compose.waitUntil(5_000) {
                observed = compose.onAllNodesWithContentDescription(back).fetchSemanticsNodes().singleOrNull()
                    ?.layoutInfo?.density?.density
                observed?.let { kotlin.math.abs(it - expected) < 0.01f } == true
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                putString("stream", "HARDWARE_SCALE expected=$expected observed=$observed systemFont=$fontScale\n")
            })
        }
        val node = compose.onNodeWithContentDescription(back).assertIsDisplayed().assertHasClickAction().fetchSemanticsNode()
        assertEquals("System font accessibility scale must be retained", fontScale, node.layoutInfo.density.fontScale, 0.01f)
        assertTrue(node.boundsInWindow.width > 0f)
        return node.boundsInWindow.width
    }
}
