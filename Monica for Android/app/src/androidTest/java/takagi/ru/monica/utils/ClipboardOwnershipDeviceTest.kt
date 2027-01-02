package takagi.ru.monica.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class ClipboardOwnershipDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun returnFromAnotherAppRechecksOwnershipAfterBackgroundAccessWasDenied() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedClipboard") == "true")
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val activity = compose.activity
        val manager = activity.getSystemService(ClipboardManager::class.java)
        val ui = instrumentation.uiAutomation
        val other = instrumentation.context.packageName
        val marker = java.util.UUID.randomUUID().toString()
        compose.waitUntil(5000) { activity.hasWindowFocus() }
        assumeTrue("Never overwrite an existing clipboard", !manager.hasPrimaryClip())
        try {
            for (replace in listOf(false, true)) {
                compose.runOnIdle {
                    ClipboardUtils.copyToClipboard(activity, marker, "Test", 2, true)
                    activity.startActivity(android.content.Intent(instrumentation.context,
                        takagi.ru.monica.ime.ImeClipboardFixtureActivity::class.java))
                }
                compose.waitUntil(5000) { !activity.hasWindowFocus() && ui.rootInActiveWindow?.packageName == other }
                try {
                    if (replace) {
                        val button = ui.rootInActiveWindow.findAccessibilityNodeInfosByText("copy-one").single()
                        assertTrue(button.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                    }
                    SystemClock.sleep(2300)
                    assertNull("Background reads must be restricted for this scenario", manager.primaryClipDescription)
                } finally {
                    if (ui.rootInActiveWindow?.packageName == other) ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                }
                compose.waitUntil(5000) { activity.hasWindowFocus() }
                if (replace) {
                    SystemClock.sleep(850)
                    assertEquals("Recent clipboard example", manager.primaryClip?.getItemAt(0)?.text?.toString())
                } else compose.waitUntil(4000) { !manager.hasPrimaryClip() }
            }
        } finally {
            ClipboardUtils.cancelPendingAutoClear()
            val clip = manager.primaryClip
            if (clip?.getItemAt(0)?.text == marker || (clip?.description?.label == "Synthetic IME fixture" &&
                    clip.getItemAt(0).text == "Recent clipboard example")) manager.clearPrimaryClip()
        }
    }

    @Test fun realClipboardKeepsReplacementAndExpiresOnlyTheOwnedClip() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolatedClipboard") == "true")
        val activity = compose.activity
        val manager = activity.getSystemService(ClipboardManager::class.java)
        compose.waitUntil(5000) { activity.hasWindowFocus() }
        assumeTrue("Never overwrite an existing clipboard", !manager.hasPrimaryClip())
        val marker = java.util.UUID.randomUUID().toString()
        fun copy() = compose.runOnIdle { ClipboardUtils.copyToClipboard(activity, marker, "Test", 1, true) }
        try {
            copy()
            assertTrue(manager.primaryClipDescription!!.extras!!.getBoolean("android.content.extra.IS_SENSITIVE"))
            manager.setPrimaryClip(ClipData.newPlainText("Test", marker))
            SystemClock.sleep(1250)
            assertEquals(marker, manager.primaryClip?.getItemAt(0)?.text?.toString())
            copy()
            compose.waitUntil(4000) { !manager.hasPrimaryClip() }
            assertTrue(activity.hasWindowFocus())
        } finally {
            ClipboardUtils.cancelPendingAutoClear()
            if (manager.primaryClip?.getItemAt(0)?.text?.toString() == marker) {
                if (android.os.Build.VERSION.SDK_INT >= 28) manager.clearPrimaryClip()
                else manager.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }
}
