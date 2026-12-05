package takagi.ru.monica.ime

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.*
import org.junit.Test

/** Uses Android's real IME window, InputConnection and a separate fixture application process. */
class MonicaKeySwipeSystemTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val testUser = android.os.Process.myUid() / 100000
    private fun shell(command: String): String = automation.executeShellCommand(command).use {
        FileInputStream(it.fileDescriptor).bufferedReader().readText().trim()
    }

    private fun find(description: String): AccessibilityNodeInfo? {
        fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            // Compose can reuse a semantics node for a different digit after shuffling.
            // Refresh the OS node before reading its description and bounds.
            if (!node.refresh()) return null
            if (node.contentDescription?.toString() == description || node.viewIdResourceName == description) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it)?.let { found -> return found } }
            return null
        }
        for (window in automation.windows) window.root?.let { visit(it)?.let { found -> return found } }
        return null
    }
    private fun waitFor(description: String, predicate: (AccessibilityNodeInfo) -> Boolean = { true }): AccessibilityNodeInfo {
        val deadline = android.os.SystemClock.uptimeMillis() + 15_000
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            find(description)?.takeIf(predicate)?.let { return it }
            android.os.SystemClock.sleep(30)
        }
        File(instrumentation.targetContext.getExternalFilesDir(null), "project-ime-failure.png").outputStream().use {
            automation.takeScreenshot()?.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        error("No matching IME fixture control: $description")
    }
    private fun openFixture() {
        instrumentation.targetContext.startActivity(Intent().apply {
            component = ComponentName(instrumentation.context, ImeClipboardFixtureActivity::class.java)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        })
        waitFor("first-field")
        automation.waitForIdle(200, 5000)
    }
    private fun capture(name: String) {
        File(instrumentation.targetContext.filesDir, "ime-keycaps-$name.png").outputStream().use {
            checkNotNull(automation.takeScreenshot()).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun withKeyboard(block: () -> Unit) {
        // Explicit isolation requirement: never replace an owner's clipboard during this suite.
        require(testUser > 0) { "Run keyboard tests in a disposable Android user" }
        val serviceComponent = ComponentName(instrumentation.targetContext, MonicaInputMethodService::class.java)
        val component = serviceComponent.flattenToShortString()
        val previous = shell("settings --user $testUser get secure default_input_method")
        require(previous.matches(Regex("[A-Za-z0-9_./]+")) && previous != "null")
        val enabled = shell("settings --user $testUser get secure enabled_input_methods")
        val wasEnabled = enabled.split(':').any { ComponentName.unflattenFromString(it.substringBefore(';')) == serviceComponent }
        val oldFlags = automation.serviceInfo.flags
        try {
            automation.serviceInfo = automation.serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            }
            shell("ime enable --user $testUser $component")
            shell("ime set --user $testUser $component")
            openFixture()
            tap("first-field")
            waitFor("q")
            assertTrue(shell("pidof ${instrumentation.targetContext.packageName}:ime").isNotBlank())
            block()
        } finally {
            shell("input keyevent KEYCODE_BACK")
            shell("input keyevent KEYCODE_BACK")
            shell("ime set --user $testUser $previous")
            if (!wasEnabled) shell("ime disable --user $testUser $component")
            automation.serviceInfo = automation.serviceInfo.apply { flags = oldFlags }
        }
    }
    private fun tap(description: String) {
        val bounds = Rect().also { waitFor(description).getBoundsInScreen(it) }
        val time = android.os.SystemClock.uptimeMillis()
        fun send(action: Int) {
            val event = MotionEvent.obtain(time, android.os.SystemClock.uptimeMillis(), action,
                bounds.exactCenterX(), bounds.exactCenterY(), 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try { assertTrue("Touch on $description must be delivered", automation.injectInputEvent(event, true)) }
            finally { event.recycle() }
        }
        send(MotionEvent.ACTION_DOWN)
        android.os.SystemClock.sleep(30)
        send(MotionEvent.ACTION_UP)
    }

    private fun swipeUp(description: String) {
        val bounds = Rect().also { waitFor(description).getBoundsInScreen(it) }
        val time = android.os.SystemClock.uptimeMillis()
        val distance = 40f * instrumentation.targetContext.resources.displayMetrics.density
        fun send(action: Int, fraction: Float) {
            val event = MotionEvent.obtain(time, android.os.SystemClock.uptimeMillis(), action,
                bounds.exactCenterX(), bounds.exactCenterY() - distance * fraction, 0)
                .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try { assertTrue(automation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
        send(MotionEvent.ACTION_DOWN, 0f)
        for (step in 1..6) {
            android.os.SystemClock.sleep(25)
            send(MotionEvent.ACTION_MOVE, step / 6f)
        }
        send(MotionEvent.ACTION_UP, 1f)
    }

    @Test fun realKeyboardFlicksAllTenNumbersWithoutTypingTheLetters() = withKeyboard {
        tap("q")
        "qwertyuiop".forEach { swipeUp(it.toString()) }
        waitFor("first-field") { it.text?.toString() == "q1234567890" }
        val shift = instrumentation.targetContext.getString(takagi.ru.monica.R.string.ime_key_shift)
        tap(shift)
        tap("Q")
        swipeUp("Q")
        waitFor("first-field") { it.text?.toString() == "q1234567890Q1" }
        tap(shift)
        capture("system-letter-hints")
        tap("password-field")
        waitFor("password-field") { it.isFocused && it.isPassword }
        automation.waitForIdle(200, 5000)
        swipeUp("e")
        waitFor("password-field") { it.text?.length == 1 }
        capture("system-password")
        shell("input keyevent KEYCODE_BACK")
        tap("second-field")
        waitFor("q")
        swipeUp("p")
        waitFor("second-field") { it.text?.toString() == "0" }
    }
}
