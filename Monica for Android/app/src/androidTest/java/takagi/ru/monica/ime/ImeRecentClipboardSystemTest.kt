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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.AutofillPreferences
import takagi.ru.monica.autofill_ng.fixture.AutofillFormFixtureActivity

/** Uses Android's real IME window, InputConnection and a separate fixture application process. */
class ImeRecentClipboardSystemTest {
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
    private fun absent(tag: String) {
        val deadline = android.os.SystemClock.uptimeMillis() + 5000
        while (find(tag) != null && android.os.SystemClock.uptimeMillis() < deadline) android.os.SystemClock.sleep(30)
        assertNull("Unexpected clipboard suggestion: $tag", find(tag))
    }
    private fun imeTexts(): String {
        fun text(node: AccessibilityNodeInfo): String = buildString {
            if (!node.refresh()) return@buildString
            append(node.text?.toString().orEmpty()); append(node.contentDescription?.toString().orEmpty())
            for (i in 0 until node.childCount) node.getChild(i)?.let { append(text(it)) }
        }
        // The accessibility cache can retain nodes from the previous preview after a field change.
        return find("ime_recent_clipboard")?.let(::text).orEmpty()
    }
    private fun capture(name: String) {
        File(instrumentation.targetContext.filesDir, "ime-clipboard-$name.png").outputStream().use {
            checkNotNull(automation.takeScreenshot()).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun withKeyboard(block: () -> Unit) {
        // Explicit isolation requirement: never replace an owner's clipboard during this suite.
        require(testUser > 0) { "Run clipboard tests in a disposable Android user" }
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
        // Semantics appear before the IME finishes sliding into place. Resolve coordinates only
        // after that animation, otherwise the old toolbar location can hit a letter key instead.
        automation.waitForIdle(200, 5000)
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

    @Test fun realImeUpdatesPastesDismissesAndMasksTheCurrentClip() = withKeyboard {
        tap("copy-one")
        waitFor("ime_clipboard_paste")
        assertTrue(imeTexts().contains("Recent clipboard example"))
        capture("system-preview")
        tap("ime_clipboard_paste")
        waitFor("first-field") { it.text?.toString() == "Recent clipboard example" }
        absent("ime_recent_clipboard")
        val clipboard = instrumentation.targetContext.getSystemService(android.content.ClipboardManager::class.java)
        assertEquals("Recent clipboard example", clipboard.primaryClip!!.getItemAt(0).text.toString())

        tap("copy-two")
        waitFor("ime_clipboard_paste")
        assertTrue(imeTexts().contains("Second example"))
        assertFalse(imeTexts().contains("Recent clipboard example"))
        tap("ime_clipboard_dismiss")
        absent("ime_recent_clipboard")
        shell("input keyevent KEYCODE_BACK")
        tap("second-field")
        waitFor("q")
        absent("ime_recent_clipboard")
        assertEquals("Second example", clipboard.primaryClip!!.getItemAt(0).text.toString())

        tap("copy-sensitive")
        waitFor("ime_clipboard_paste")
        assertFalse(imeTexts().contains("synthetic-private-example"))
        capture("system-sensitive")
        tap("ime_clipboard_paste")
        waitFor("second-field") { it.text?.toString() == "synthetic-private-example" }
        absent("ime_recent_clipboard")

        tap("copy-one")
        waitFor("ime_clipboard_paste")
        tap("password-field")
        waitFor("password-field") { it.isFocused && it.isPassword }
        automation.waitForIdle(200, 5000)
        waitFor("ime_clipboard_paste")
        capture("system-password-field")
        assertFalse(imeTexts().contains("Recent clipboard example"))
        tap("copy-multiple")
        absent("ime_recent_clipboard")
        tap("copy-two")
        waitFor("ime_clipboard_paste")
        tap("clear-clipboard")
        absent("ime_recent_clipboard")

        shell("input keyevent KEYCODE_BACK")
        tap("copy-two")
        absent("ime_recent_clipboard")
        tap("first-field")
        waitFor("ime_clipboard_paste")
        tap("ime_clipboard_paste")
        waitFor("first-field") { it.text?.toString() == "Recent clipboard exampleSecond example" }
    }

    @Test fun stoppedOrReplacedClipboardCannotBePastedByAnOldAction() = withKeyboard {
        var suggestion: ImeClipboardSuggestion? = null
        var allowed = true
        var committed: String? = null
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val controller = ImeRecentClipboard(instrumentation.targetContext, scope, { allowed }, { suggestion = it })
        fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
        try {
            tap("copy-one")
            val clipboard = instrumentation.targetContext.getSystemService(android.content.ClipboardManager::class.java)
            val deadline = android.os.SystemClock.uptimeMillis() + 5000
            while (clipboard.primaryClip?.getItemAt(0)?.text?.toString() != "Recent clipboard example" &&
                android.os.SystemClock.uptimeMillis() < deadline) android.os.SystemClock.sleep(30)
            assertEquals("Recent clipboard example", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            main { controller.start() }
            val original = requireNotNull(suggestion).token
            tap("copy-two")
            main {
                controller.paste(original) { committed = it; true }
                assertNull(committed)
                controller.refresh()
            }
            val replacement = requireNotNull(suggestion).token
            main {
                allowed = false
                controller.paste(replacement) { committed = it; true }
                assertNull(committed)
                assertNull(suggestion)
                allowed = true
                controller.refresh()
                controller.stop()
                controller.paste(replacement) { committed = it; true }
                assertNull(suggestion)
                assertNull(committed)
                controller.start()
                controller.paste(replacement) { false }
                assertNotNull(suggestion) // A rejected editor commit does not consume the suggestion.
                controller.dismiss(replacement)
                controller.stop()
                controller.start()
                assertNull(suggestion)
            }
        } finally {
            main { controller.stop() }
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }
}
