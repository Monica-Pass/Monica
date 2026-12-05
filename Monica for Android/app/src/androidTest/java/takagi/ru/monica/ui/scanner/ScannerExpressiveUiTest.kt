package takagi.ru.monica.ui.scanner

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

/** Real scanner controls on compact/wide screens; all fixtures are synthetic. */
class ScannerExpressiveUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private var back = 0

    @Before fun prepare() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
    }

    @Test fun portraitPasskeyKeepsFrameAndGalleryReachable() = verify(landscape = false, font = 1f, rtl = false)
    @Test fun landscapePasskeyKeepsFrameAndGalleryReachable() = verify(landscape = true, font = 1f, rtl = false)
    @Test fun landscapeLargeRtlKeepsControlsReachable() = verify(landscape = true, font = 2f, rtl = true)
    @Test fun portraitLargeDarkKeepsControlsReachable() = verify(landscape = false, font = 2f, rtl = false)

    private fun verify(landscape: Boolean, font: Float, rtl: Boolean) {
        orient(landscape)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, font),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalReduceAnimations provides true, LocalExpansionAnimationsEnabled provides false) {
                MaterialTheme(colorScheme = if (font > 1f) darkColorScheme() else lightColorScheme()) {
                    UnifiedQrScannerScreen(onNavigateBack = { back++ })
                }
            }
        }
        compose.onNodeWithTag("scanner_frame").assertIsDisplayed()
        val gallery = compose.onNodeWithText(context.getString(R.string.qr_pick_from_gallery))
        // It may scroll in very short windows; the user's action must remain reachable.
        if (!gallery.isDisplayed()) gallery.performScrollTo()
        gallery.assertIsDisplayed()
        var pickerStarts = 0
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_GET_CONTENT) return null
                assertEquals("image/*", intent.type)
                pickerStarts++
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            gallery.performClick()
            compose.waitUntil(5000) { pickerStarts == 1 }
            compose.onNodeWithTag("scanner_frame").assertIsDisplayed()
            capture("${if (landscape) "landscape" else "portrait"}-$font-${if (rtl) "rtl" else "ltr"}")
            val backButton = compose.onNodeWithContentDescription(context.getString(R.string.go_back))
            if (!backButton.isDisplayed()) backButton.performScrollTo()
            backButton.performClick()
            compose.runOnIdle { assertEquals(1, back) }
        } finally { instrumentation.removeMonitor(monitor) }
    }

    private fun orient(landscape: Boolean) {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitUntil(10000) { compose.activity.resources.configuration.orientation ==
            if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT }
    }

    private fun capture(name: String) {
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        File(context.filesDir,"scanner-m3e-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
}
