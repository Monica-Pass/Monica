package takagi.ru.monica.autofill_ng

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Rect
import android.os.PowerManager
import android.text.InputType
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import takagi.ru.monica.service.MonicaAccessibilityService
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn

@RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ManualAccessibilityReturnTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var service: MonicaAccessibilityService
    private val writes = linkedMapOf<String, String>()
    private val writtenPackages = mutableListOf<String>()
    private val activeInstance = MonicaAccessibilityService::class.java.getDeclaredField("activeInstance").apply { isAccessible = true }

    @Before fun setUp() {
        ManualFillContinuation.revokeAll()
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(false)
        service = Robolectric.buildService(MonicaAccessibilityService::class.java).create().get()
        activeInstance.set(null, service)
        showWindow(context.packageName)
    }

    @After fun tearDown() {
        ManualFillContinuation.revokeAll()
        activeInstance.set(null, null)
        service.onDestroy()
    }

    private fun showWindow(pkg: String, editable: Boolean = false, url: String? = null) {
        val root = AccessibilityNodeInfo.obtain(View(context)).apply { packageName = pkg }
        if (url != null) shadowOf(root).addChild(AccessibilityNodeInfo.obtain(View(context)).apply {
            packageName = pkg
            viewIdResourceName = "$pkg:id/url_bar"
            text = url
            isVisibleToUser = true
        })
        val form = if (url == null) root else {
            val page = AccessibilityNodeInfo.obtain(View(context)).apply { className = "android.webkit.WebView" }
            shadowOf(root).addChild(page)
            AccessibilityNodeInfo.obtain(View(context)).also { shadowOf(page).addChild(it) }
        }
        if (editable) listOf("username", "password").forEachIndexed { index, id ->
            val node = AccessibilityNodeInfo.obtain(View(context)).apply {
                packageName = pkg
                viewIdResourceName = "$pkg:id/$id"
                hintText = id
                inputType = InputType.TYPE_CLASS_TEXT or if (id == "password") InputType.TYPE_TEXT_VARIATION_PASSWORD else 0
                isPassword = id == "password"
                isEditable = true
                isEnabled = true
                isVisibleToUser = true
                isFocused = index == 0
                setBoundsInScreen(Rect(0, index * 100, 400, index * 100 + 80))
            }
            shadowOf(node).setOnPerformActionListener { action, args ->
                if (action == AccessibilityNodeInfo.ACTION_SET_TEXT) {
                    writtenPackages += pkg
                    writes[id] = args.getCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE).toString()
                    true
                } else false
            }
            shadowOf(form).addChild(node)
        }
        AccessibilityNodeInfo::class.java.getDeclaredMethod("setSealed", Boolean::class.javaPrimitiveType).invoke(root, true)
        shadowOf(service).setRootInActiveWindow(root)
    }

    // Exercise the actual picker continuation and accessibility writer together.
    private suspend fun returnAndFill(target: String = "synthetic.game", domain: String? = null): Unit = suspendCoroutineUninterceptedOrReturn { continuation ->
        val picker = Robolectric.buildActivity(AutofillPickerActivityV2::class.java).get()
        val method = AutofillPickerActivityV2::class.java.declaredMethods.single { it.name == "requestManualAccessibilityFillWithRetry" }
        method.isAccessible = true
        method.invoke(picker, context, context.packageName, target, "synthetic-user", "Synthetic-secret!", false, 1, false, null, domain, "https://login.example.test", continuation)
    }

    @Test fun targetReturningAfterRotationStillReceivesCredentials() = runBlocking {
        launch {
            delay(800)
            showWindow("android")
            delay(2200)
            showWindow("synthetic.game", editable = true)
        }
        returnAndFill()
        assertEquals(mapOf("username" to "synthetic-user", "password" to "Synthetic-secret!"), writes)
        assertEquals(listOf("synthetic.game", "synthetic.game"), writtenPackages)
    }

    @Test fun anotherEditableAppIsNeverUsedWhileWaitingForTheOriginalTarget() = runBlocking {
        showWindow("synthetic.other", editable = true)
        launch { delay(300); showWindow("synthetic.game", editable = true) }
        returnAndFill()
        assertEquals(listOf("synthetic.game", "synthetic.game"), writtenPackages)
    }

    @Test fun targetControlsRecreatedAfterReturnAreResolvedAgain() = runBlocking {
        launch {
            delay(2700)
            showWindow("synthetic.game")
            delay(600)
            showWindow("synthetic.game", editable = true)
        }
        returnAndFill()
        assertEquals(mapOf("username" to "synthetic-user", "password" to "Synthetic-secret!"), writes)
    }

    @Test fun replacingTheRequestCancelsPendingWrites() = runBlocking {
        launch {
            delay(200)
            ManualFillContinuation.revokeAll()
            showWindow("synthetic.game", editable = true)
        }
        returnAndFill()
        assertTrue(writes.isEmpty())
    }

    @Test fun vaultLockCancelsPendingWritesEvenWhileDeviceRemainsUnlocked() = runBlocking {
        launch {
            delay(200)
            takagi.ru.monica.security.SecurityManager.clearRuntimeUnlockCache()
            showWindow("synthetic.game", editable = true)
        }
        returnAndFill()
        assertTrue(writes.isEmpty())
    }

    @Test fun deviceLockCancelsPendingWrites() = runBlocking {
        launch {
            delay(200)
            shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
            showWindow("synthetic.game", editable = true)
        }
        returnAndFill()
        assertTrue(writes.isEmpty())
    }

    @Test fun neverReturningTargetEndsWithoutWritingToSystemControls() = runBlocking {
        showWindow("android", editable = true)
        returnAndFill()
        assertTrue(writes.isEmpty())
    }

    @Test fun keyboardReadsOnlyTheActiveBrowsersExplicitScheme() {
        val browser = "com.android.chrome"
        showWindow(browser, url = "https://login.example.test")
        assertEquals("https", MonicaAccessibilityService.currentBrowserAddress(browser)?.scheme)
        assertEquals(null, MonicaAccessibilityService.currentBrowserAddress("org.mozilla.firefox"))
        showWindow(browser, url = "login.example.test:8080")
        assertEquals(null, MonicaAccessibilityService.currentBrowserAddress(browser))
        showWindow(browser, url = "http://login.example.test:8080")
        assertEquals("http", MonicaAccessibilityService.currentBrowserAddress(browser)?.scheme)
    }

    @Test fun tileWithoutDomainStillRequiresTheSelectedWebsite() = runBlocking {
        showWindow("com.android.chrome", editable = true, url = "https://other.example.test")
        returnAndFill("com.android.chrome")
        assertTrue(writes.isEmpty())
    }

    @Test fun returningBrowserMustStillMatchTheSelectedDomain() = runBlocking {
        showWindow("com.android.chrome", editable = true, url = "https://other.example.test")
        returnAndFill("com.android.chrome", "login.example.test")
        assertTrue(writes.isEmpty())
    }

    @Test fun returningBrowserWithOriginalDomainCanBeFilled() = runBlocking {
        showWindow("com.android.chrome", editable = true, url = "https://login.example.test/signin")
        returnAndFill("com.android.chrome", "login.example.test")
        assertEquals(mapOf("username" to "synthetic-user", "password" to "Synthetic-secret!"), writes)
    }
}
