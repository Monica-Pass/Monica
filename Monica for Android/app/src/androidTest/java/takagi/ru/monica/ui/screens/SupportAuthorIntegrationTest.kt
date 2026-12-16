package takagi.ru.monica.ui.screens

import android.app.Activity
import android.app.Instrumentation
import android.content.pm.ActivityInfo
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.google.zxing.BarcodeFormat
import takagi.ru.monica.R
import takagi.ru.monica.ui.scanner.ZxingBarcodeDecoder

/** Optional compositor captures of this test's own activity, for independent QR decoding. */
internal fun captureSupportScreen(name: String, waitForQrFrame: Boolean = false) {
    if (InstrumentationRegistry.getArguments().getString("supportCapture") != "true") return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val deadline = SystemClock.elapsedRealtime() + 6_000
    val decoder = if (waitForQrFrame) ZxingBarcodeDecoder(listOf(BarcodeFormat.QR_CODE)) else null
    do {
        instrumentation.uiAutomation.waitForIdle(150, 3_000)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            // A newly composed destination can precede the first frame submitted by its window.
            if (decoder != null) {
                val image = if (screenshot.config == Bitmap.Config.HARDWARE)
                    requireNotNull(screenshot.copy(Bitmap.Config.ARGB_8888, false)) else screenshot
                val hasCode = try { decoder.decodeBitmap(image).isNotEmpty() }
                    finally { if (image !== screenshot) image.recycle() }
                if (!hasCode) continue
            }
            File(instrumentation.targetContext.filesDir, "support-$name.png").outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            return
        } finally { screenshot.recycle() }
    } while (SystemClock.elapsedRealtime() < deadline)
    fail("The actual window never displayed the payment QR codes")
}

class SupportAuthorIntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun waitForActivityWindow() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        val portrait = InstrumentationRegistry.getArguments().getString("supportCapture") == "true"
        if (portrait) compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(5_000) {
            var ready = false
            compose.runOnUiThread {
                val host = compose.activity
                ready = host.lifecycle.currentState == Lifecycle.State.RESUMED && host.hasWindowFocus() &&
                    host.window.decorView.width > 0 && !host.isChangingConfigurations && !host.isFinishing &&
                    (!portrait || host.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
            }
            ready
        }
    }
    private fun node(tag: String) = compose.onNodeWithTag("support_$tag")
    private fun waitForImage() = compose.waitUntil(12_000) {
        compose.onAllNodes(hasTestTag("support_qr_image_button") and hasClickAction())
            .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }

    @Test fun onlyExplicitChannelTapsIssueTheFourPaymentIntents() {
        val launched = mutableListOf<Intent>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intercept = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult {
                launched += Intent(intent)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        compose.setContent {
            MaterialTheme {
                SupportAuthorScreen(onNavigateBack = { fail("Channel tap navigated back") },
                    onRequestPermission = { _, _ -> fail("Unexpected permission") })
            }
        }
        instrumentation.addMonitor(intercept)
        try {
            waitForImage()
            node("free_amount_switch").performClick()
            waitForImage()
            node("qr_image_button").performClick()
            node("qr_zoom_image").assertIsDisplayed()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.onNode(isDialog()).assertDoesNotExist()
            node("free_amount_switch").assertIsOn()
            val channels = linkedMapOf(
                "kofi" to "https://ko-fi.com/joyinjoester",
                "afdian" to "https://afdian.com/a/JoyinJoester/plan",
                "paypal" to "https://www.paypal.com/ncp/payment/BHSYWK73CA8FW",
                "liberapay" to "https://liberapay.com/JoyinJoester",
            )
            compose.runOnIdle { assertTrue(launched.isEmpty()) }
            channels.forEach { (channel, url) ->
                node("platform_$channel").performScrollTo().performClick()
                compose.runOnIdle {
                    val intent = launched.single()
                    assertEquals(Intent.ACTION_VIEW, intent.action)
                    assertEquals(url, intent.dataString)
                    launched.clear()
                }
            }
        } finally { instrumentation.removeMonitor(intercept) }
    }

    @Test fun qrPlateAndDialogDisplayBothModesAcrossDisplayConfigurations() {
        data class Display(val name: String, val width: Int = 390, val font: Float = 1f,
                           val dark: Boolean = false, val rtl: Boolean = false)
        val displays = listOf(Display("light"), Display("dark", dark = true),
            Display("large", font = 1.5f), Display("narrow", width = 320, font = 1.5f),
            Display("rtl", rtl = true))
        var current by mutableStateOf(displays.first())
        compose.setContent {
            key(current) {
                val activity = compose.activity
                val display = current
                val density = activity.window.decorView.width.toFloat() / display.width
                val config = remember {
                    Configuration(activity.resources.configuration).apply {
                        setLocale(if (display.rtl) Locale.forLanguageTag("ar") else Locale.SIMPLIFIED_CHINESE)
                        fontScale = display.font
                        screenWidthDp = display.width
                    }
                }
                val localized = remember { activity.createConfigurationContext(config) }
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides activity,
                    LocalContext provides localized, LocalResources provides localized.resources, LocalConfiguration provides config,
                    LocalDensity provides Density(density, display.font),
                    LocalLayoutDirection provides if (display.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    MaterialTheme(colorScheme = if (display.dark) darkColorScheme() else lightColorScheme()) {
                        SupportAuthorScreen(onNavigateBack = { fail("Unexpected back") },
                            onRequestPermission = { _, _ -> fail("Unexpected permission") })
                    }
                }
            }
        }
        for (display in displays) {
            compose.runOnIdle { current = display }
            waitForImage()
            node("free_amount_switch").assertIsOff()
            for (free in listOf(false, true)) {
                if (free) { node("free_amount_switch").performClick().assertIsOn(); waitForImage() }
                node("qr_image_button").assertIsDisplayed()
                compose.waitForIdle()
                captureSupportScreen("${display.name}-${if (free) "free" else "suggested"}")
            }
            node("qr_image_button").performClick()
            node("qr_zoom_image").assertIsDisplayed()
            val localized = compose.activity.createConfigurationContext(Configuration(compose.activity.resources.configuration).apply {
                setLocale(if (display.rtl) Locale.forLanguageTag("ar") else Locale.SIMPLIFIED_CHINESE)
            })
            compose.onNodeWithText(localized.getString(R.string.support_qr_zoom_subtitle)).assertIsDisplayed()
            compose.waitForIdle()
            captureSupportScreen("${display.name}-zoom")
            node("qr_zoom_dismiss_button").performScrollTo().performClick()
            node("free_amount_switch").assertIsOn()
            if (display.name == "light" || display.name == "dark") {
                node("platform_liberapay").performScrollTo()
                compose.waitForIdle()
                captureSupportScreen("${display.name}-channels")
            }
        }
    }
}
