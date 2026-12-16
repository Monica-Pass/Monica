package takagi.ru.monica.bitwarden.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import android.view.inspector.WindowInspector
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.filters.SdkSuppress
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.R
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel

@SdkSuppress(minSdkVersion = 29)
@RunWith(AndroidJUnit4::class)
class BitwardenLoginImeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val testName = TestName()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    // Server configuration is hosted by a separate full-screen dialog. Its IME insets
    // and field positions must be measured in the same window.
    private fun keyboardTop(): Int? = compose.runOnIdle {
        val dialog = WindowInspector.getGlobalWindowViews().singleOrNull {
            it !== compose.activity.window.decorView && it.isAttachedToWindow && it.hasWindowFocus()
        } ?: return@runOnIdle null
        val insets = ViewCompat.getRootWindowInsets(dialog) ?: return@runOnIdle null
        val ime = WindowInsetsCompat.Type.ime()
        val bottom = insets.getInsets(ime).bottom
        if (insets.isVisible(ime) && bottom > 0) dialog.height - bottom else null
    }

    private fun field(tag: String) = compose.onNodeWithTag("bitwarden_server_$tag")

    private fun showSelfHostedLogin(fontScale: Float = 1f) {
        check(runBlocking { SecureStorageStartup.prepareForEntry(instrumentation.targetContext) } is SecureStartupResult.Ready)
        compose.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
            compose.activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        compose.waitUntil(10_000) { compose.activity.hasWindowFocus() }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme {
                    BitwardenLoginScreen(
                        viewModel = viewModel<BitwardenViewModel>(),
                        onNavigateBack = {},
                        onLoginSuccess = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("bitwarden_server_configure").performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.legacy_ui_bitwarden_server_self_hosted)).performScrollTo().performClick()
    }

    private fun assertAboveKeyboard(label: String) {
        val input = field(label).assertIsFocused()
        compose.waitUntil("Keyboard must open", 10_000) { keyboardTop() != null }
        compose.waitUntil("$label must be fully above the keyboard", 5_000) {
            val top = keyboardTop() ?: return@waitUntil false
            val node = input.fetchSemanticsNode()
            node.positionInWindow.y >= 0 && node.positionInWindow.y + node.size.height <= top + 1
        }
        input.assertIsDisplayed()
    }

    private fun hideKeyboard() {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(10_000) { keyboardTop() == null }
    }

    @Test
    fun selfHostedUrlRemainsVisibleWhenKeyboardOpensAndReopens() {
        showSelfHostedLogin()
        val url = field("base")
        url.performScrollTo().performClick()
        assertAboveKeyboard("base")
        url.performTextInput("https://vault.example.com")

        hideKeyboard()
        // Allow the previous tap's double-tap interval to elapse before tapping the same field.
        compose.mainClock.advanceTimeBy(android.view.ViewConfiguration.getDoubleTapTimeout().toLong() + 1)
        url.assertIsFocused().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.8f, height * 0.5f)) }
        assertAboveKeyboard("base")
    }

    @Test
    fun expandedCertificateFieldsRemainVisibleWithLargerText() {
        showSelfHostedLogin(fontScale = 1.3f)
        compose.onNodeWithText(compose.activity.getString(R.string.bitwarden_server_certificates)).performScrollTo().performClick()
        field("ca").performScrollTo().performClick()
        assertAboveKeyboard("ca")
        field("p12").performScrollTo().performClick()
        assertAboveKeyboard("p12")

        hideKeyboard()
        compose.onNodeWithText(compose.activity.getString(R.string.legacy_ui_tls_enable_mtls)).performScrollTo().performClick()
        field("p12_password").performScrollTo().performClick()
        assertAboveKeyboard("p12_password")
    }

    @After
    fun saveScreenshot() {
        instrumentation.uiAutomation.takeScreenshot()?.let { screenshot ->
            val directory = instrumentation.targetContext.getExternalFilesDir("bitwarden-ime")!!
            File(directory, "${testName.methodName}.png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            screenshot.recycle()
        }
    }
}
