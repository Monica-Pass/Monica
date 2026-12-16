package takagi.ru.monica.ui

import android.graphics.Color as AndroidColor
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.utils.ScreenshotProtectionUtil
import takagi.ru.monica.utils.SettingsManager

@SdkSuppress(minSdkVersion = 29)
class VerificationScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val marker = AndroidColor.rgb(139, 246, 200)

    @Test fun verificationTracksScreenshotSetting() = checkDialog(destructive = false)
    @Test fun deletionTracksScreenshotSetting() = checkDialog(destructive = true)

    private fun checkDialog(destructive: Boolean) {
        val host = compose.activity
        val settings = SettingsManager(host.applicationContext)
        val original = runBlocking { settings.settingsFlow.first().screenshotProtectionEnabled }
        fun protect(enabled: Boolean) = runBlocking { settings.updateScreenshotProtectionEnabled(enabled) }
        try {
            protect(false)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme(surfaceContainerLowest = Color(marker))) {
                    M3IdentityVerifyDialog(
                        title = "Synthetic verification", message = "Test item", passwordValue = "",
                        onPasswordChange = {}, onDismiss = {}, onConfirm = {}, confirmText = "Confirm",
                        destructiveConfirm = destructive,
                    )
                }
            }
            compose.onNodeWithTag("delete_password").assertIsDisplayed()
            assertProtection(false)
            protect(true)
            assertProtection(true)
            protect(false)
            assertProtection(false)
            compose.runOnUiThread { ScreenshotProtectionUtil.acquireForcedProtection(host.window) }
            try {
                assertProtection(true)
            } finally {
                compose.runOnUiThread { ScreenshotProtectionUtil.releaseForcedProtection(host.window) }
            }
            assertProtection(false)
        } finally {
            protect(original)
        }
    }

    private fun assertProtection(expected: Boolean) {
        val hostView = compose.activity.window.decorView
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                val dialog = WindowInspector.getGlobalWindowViews().singleOrNull {
                    it !== hostView && it.isShown && it.hasWindowFocus()
                } ?: return@runOnUiThread false
                val flags = (dialog.layoutParams as WindowManager.LayoutParams).flags
                (flags and WindowManager.LayoutParams.FLAG_SECURE != 0) == expected
            }
        }
        // Only the dialog has this color. Capture the composited display, including separate windows.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(5_000) {
            val image = automation.takeScreenshot() ?: return@waitUntil false
            try {
                var samples = 0
                for (y in 0 until image.height step 8) for (x in 0 until image.width step 8) {
                    if (image.getPixel(x, y) == marker) samples++
                }
                if (expected) samples == 0 else samples > 100
            } finally {
                image.recycle()
            }
        }
    }
}
