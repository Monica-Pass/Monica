package takagi.ru.monica.ui.screens

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

/** MuMu may rotate back from its landscape launcher after ActivityScenario resumes. */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.awaitVaultPortraitHost() {
    runOnUiThread { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    waitUntil(5_000) {
        activity.hasWindowFocus() && !activity.isChangingConfigurations &&
            activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    }
}

/** Check the real IME window, not a stale/zero-height insets visibility flag. */
internal fun AndroidComposeTestRule<*, ComponentActivity>.awaitVaultImeTop(): Int {
    val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
    val serviceInfo = automation.serviceInfo
    serviceInfo.flags = serviceInfo.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
    automation.serviceInfo = serviceInfo
    var top = -1
    waitUntil(5_000) {
        val window = automation.windows.firstOrNull {
            it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD
        }
        val bounds = android.graphics.Rect()
        window?.getBoundsInScreen(bounds)
        top = bounds.top
        window != null && bounds.height() > 0 && top > 0
    }
    return top
}

internal fun androidx.compose.ui.test.SemanticsNodeInteraction.assertAboveVaultIme(top: Int) {
    val coordinates = fetchSemanticsNode().layoutInfo.coordinates
    val bottom = coordinates.localToScreen(androidx.compose.ui.geometry.Offset(0f, coordinates.size.height.toFloat())).y
    org.junit.Assert.assertTrue("Action bottom $bottom must be above IME top $top", bottom <= top + 1f)
}
