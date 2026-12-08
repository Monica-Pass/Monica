package takagi.ru.monica.passkey.hardware

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.State
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.passkey.*

/** Uses the emulator's real installed Chromium certificate, never a production allowlist override. */
@SdkSuppress(minSdkVersion = 34)
class HardwareBrowserTrustDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs get() = context.getSharedPreferences("trusted_browsers", 0)
    private var original: String? = null
    private lateinit var preference: HardwarePasskeyPreferenceFixture
    private lateinit var browser: TrustedBrowsers.Item
    @Before fun setup() {
        original = prefs.getString("records", null)
        prefs.edit().remove("records").commit()
        preference = HardwarePasskeyPreferenceFixture(context)
        HardwarePasskeyPreferences.setEnabled(context, true)
        browser = TrustedBrowsers.installedBrowsers(context).first { it.packageName == "com.android.chromium" }
        assertFalse(browser.builtIn)
        assertNotNull(browser.certificateSha256)
    }
    @After fun restore() {
        prefs.edit().apply { if (original == null) remove("records") else putString("records", original) }.commit()
        preference.restore()
    }
    @Test fun actualBrowserRowGrantsAndRevokesOnlyHardwareOriginAccess() {
        val signing = context.packageManager.getPackageInfo(browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(browser.packageName, signing, "https://example.com")
        assertNull(PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true))
        ActivityScenario.launch<TrustedBrowsersActivity>(Intent(context, TrustedBrowsersActivity::class.java)).use {
            compose.waitUntil(5000) { compose.onAllNodesWithTag("trusted-browser-${browser.packageName}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("trusted-browser-${browser.packageName}").performScrollTo().performClick()
            compose.waitUntil(5000) { PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true) == "https://example.com" }
            assertNull(PasskeyBrowserOrigin.read(context, caller))
            compose.onNodeWithTag("trusted-browser-${browser.packageName}").performClick()
            compose.waitUntil(5000) { PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true) == null }
        }
    }
    @Test fun returningFromSettingsRevalidatesPreviouslyAcceptedProviderRequest() {
        assertTrue(TrustedBrowsers.setTrusted(context, browser, true))
        val signing = context.packageManager.getPackageInfo(browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = android.service.credentials.CallingAppInfo(browser.packageName, signing, "https://example.com")
        val json = """{"challenge":"AQIDBA","rp":{"id":"example.com","name":"Example"},"user":{"id":"BQYH","name":"fixture"},"pubKeyCredParams":[{"type":"public-key","alg":-7}]}"""
        val request = CreatePublicKeyCredentialRequest(json, clientDataHash = ByteArray(32))
        val intent = Intent(context, HardwareSecurityKeyActivity::class.java).setAction(HardwareSecurityKeyActivity.ACTION_CREATE)
            .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST", android.service.credentials.CreateCredentialRequest(caller, request.type, request.credentialData))
        ActivityScenario.launch<HardwareSecurityKeyActivity>(intent).use { scenario ->
            compose.waitUntil(5000) { var ready = false; scenario.onActivity { ready = state(it).request != null }; ready }
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.onActivity { assertNull(state(it).request) }
            assertTrue(TrustedBrowsers.setTrusted(context, browser, false))
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntil(5000) { var ready = false; scenario.onActivity { ready = state(it).requestError == R.string.hardware_key_error_not_trusted }; ready }
            scenario.onActivity { assertNull(state(it).request) }
            compose.onNodeWithTag("hardware-perform").assertIsNotEnabled()
            compose.onNodeWithTag("hardware-error").assertExists()
        }
    }
    private fun state(activity: HardwareSecurityKeyActivity): HardwareKeyUiState =
        (HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate").apply { isAccessible = true }.get(activity) as State<*>).value as HardwareKeyUiState
}
