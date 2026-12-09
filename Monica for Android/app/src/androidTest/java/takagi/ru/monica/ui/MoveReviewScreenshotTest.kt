package takagi.ru.monica.ui

import android.graphics.Color as AndroidColor
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.domain.entrymapping.*
import takagi.ru.monica.ui.password.*
import takagi.ru.monica.utils.ScreenshotProtectionUtil

@SdkSuppress(minSdkVersion = 29)
class MoveReviewScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(ordinary: Boolean, forced: Boolean) {
        val host = compose.activity
        val report = MappingDegradationReport(listOf(
            MappingDegradation(1, "Synthetic entry A", EntryFieldRole.ICON, BitwardenTarget),
            MappingDegradation(2, "Synthetic entry B", EntryFieldRole.ICON, BitwardenTarget),
        ))
        val prompt = MappingDegradationGatePrompt(buildMappingDegradationSummary(report), false, false, CompletableDeferred())
        compose.runOnUiThread {
            if (ordinary) ScreenshotProtectionUtil.enableScreenshotProtection(host)
            else ScreenshotProtectionUtil.disableScreenshotProtection(host)
            if (forced) ScreenshotProtectionUtil.acquireForcedProtection(host.window)
        }
        try {
            // Only the dialog uses this color. Inspect Android's composited display including
            // separate windows; Compose node capture alone would not exercise FLAG_SECURE.
            val marker = AndroidColor.rgb(139, 246, 200)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme(surface = Color(marker))) {
                    MappingDegradationConfirmDialog(prompt, onConfirm = {}, onDismiss = {})
                }
            }
            fun markerSamples(): Int {
                val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                var pixels = 0
                if (image != null) try {
                    for (y in 0 until image.height step 5) for (x in 0 until image.width step 5) {
                        val v = image.getPixel(x, y)
                        if (kotlin.math.abs(AndroidColor.red(v) - 139) <= 3 &&
                            kotlin.math.abs(AndroidColor.green(v) - 246) <= 3 &&
                            kotlin.math.abs(AndroidColor.blue(v) - 200) <= 3) pixels++
                    }
                } finally { image.recycle() }
                return pixels
            }
            fun checkCapture() {
                compose.waitForIdle()
                val committed = CountDownLatch(1)
                compose.waitUntil(5_000) {
                    compose.runOnUiThread {
                        val dialog = WindowInspector.getGlobalWindowViews().singleOrNull {
                            it !== host.window.decorView && it.isShown && it.hasWindowFocus()
                        } ?: return@runOnUiThread false
                        val flags = (dialog.layoutParams as WindowManager.LayoutParams).flags
                        assertEquals("Focused dialog FLAG_SECURE", ordinary || forced,
                            flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                        dialog.viewTreeObserver.registerFrameCommitCallback { committed.countDown() }
                        dialog.postInvalidateOnAnimation()
                        true
                    }
                }
                assertTrue("Dialog did not submit a frame", committed.await(4, TimeUnit.SECONDS))
                if (ordinary || forced) assertEquals("Protected dialog pixels", 0, markerSamples())
                else compose.waitUntil(3_000) { markerSamples() > 100 }
            }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("move_confirm_dialog", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("move_confirm_proceed").assertIsDisplayed()
            checkCapture()
            compose.onNodeWithTag("move_confirm_expand").performScrollTo().performClick()
            compose.onNodeWithTag("move_confirm_detail_0", useUnmergedTree = true).assertExists()
            checkCapture()
        } finally {
            compose.runOnUiThread {
                if (forced) ScreenshotProtectionUtil.releaseForcedProtection(host.window)
                ScreenshotProtectionUtil.disableScreenshotProtection(host)
            }
        }
    }

    @Test fun reviewIsCapturableWhenProtectionIsOff() = capture(false, false)
    @Test fun reviewIsHiddenWhenOrdinaryProtectionIsOn() = capture(true, false)
    @Test fun reviewIsHiddenWhenHostForcesProtection() = capture(false, true)
}
