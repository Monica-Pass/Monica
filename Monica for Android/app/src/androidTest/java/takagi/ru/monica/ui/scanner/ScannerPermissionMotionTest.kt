package takagi.ru.monica.ui.scanner

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

class ScannerPermissionMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun shortLargeRtlPermissionPageCanScrollToBothActions() {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge();compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(10000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        var requested = 0; var back = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,2f),
                LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    QrScannerPermissionView({ requested++ }, { back++ })
                }
            }
        }
        compose.onNodeWithTag(QrScannerTestTags.PERMISSION_GRANT_BUTTON).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag(QrScannerTestTags.PERMISSION_BACK_BUTTON).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1,requested);assertEquals(1,back) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()!!
        File(context.filesDir,"scanner-m3e-permission-large-rtl.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }

    @Test fun pressedShapeHasIntermediateFrameAndReducedMotionSettlesImmediately() {
        var pressed by mutableStateOf(false)
        var reduced by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides true,LocalExpansionAnimationsEnabled provides !reduced) {
                MaterialTheme {
                    Box(Modifier.size(100.dp).testTag("shape")) {
                        Surface(modifier = Modifier.size(100.dp),
                            shape = rememberScannerInteractiveShape(ScannerCornerRadii.uniform(45.dp),pressed),
                            color = androidx.compose.ui.graphics.Color.Black) {}
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        val initial = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.runOnIdle { pressed=true };compose.mainClock.advanceTimeBy(64)
        val middle = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.mainClock.advanceTimeBy(1200)
        val end = pixels(compose.onNodeWithTag("shape").captureToImage())
        assertFalse(initial.contentEquals(middle));assertFalse(middle.contentEquals(end))
        compose.runOnIdle { reduced=true;pressed=false };compose.mainClock.advanceTimeByFrame()
        val snapped = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.mainClock.advanceTimeBy(300)
        assertArrayEquals(snapped,pixels(compose.onNodeWithTag("shape").captureToImage()))
        assertFalse(end.contentEquals(snapped))
    }
    private fun pixels(image: ImageBitmap): IntArray {
        val p=image.toPixelMap()
        return IntArray(image.width*image.height) { i -> p[i%image.width,i/image.width].toArgb() }
    }
}
