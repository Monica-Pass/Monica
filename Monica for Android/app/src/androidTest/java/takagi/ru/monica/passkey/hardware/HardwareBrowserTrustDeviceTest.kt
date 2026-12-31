package takagi.ru.monica.passkey.hardware

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.State
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.PendingIntentHandler
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasskeyEntry
import java.util.UUID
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
            compose.waitUntil(5000) {
                compose.onAllNodes(hasTestTag("trusted-browser-${browser.packageName}") and isEnabled() and isOn())
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("trusted-browser-${browser.packageName}").performClick()
            compose.waitUntil(5000) { PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true) == null }
        }
    }
    @Test fun customAppPickerDefaultsToSoftwareOnlyAndRemovalPersists() {
        val app = TrustedBrowsers.installedCustomAppCandidates(context).first {
            !it.builtIn && it.certificateSha256 != null
        }
        val intent = Intent(context, TrustedBrowsersActivity::class.java)
        ActivityScenario.launch<TrustedBrowsersActivity>(intent).use { scenario ->
            compose.waitUntil(5000) {
                compose.onAllNodesWithTag("trusted-browser-${browser.packageName}").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("trusted-apps-list").performScrollToNode(hasTestTag("trusted-custom-app-add"))
            compose.onNodeWithTag("trusted-custom-app-add").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement(app.packageName)
            val pick = "trusted-custom-app-pick-${app.packageName}"
            compose.waitUntil(10000) { compose.onAllNodesWithTag(pick).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(pick).performClick()
            compose.onNodeWithTag("trusted-consent-software").assertIsOn()
            compose.onNodeWithTag("trusted-consent-hardware").assertIsOff()
            compose.onNodeWithTag("trusted-consent-confirm").performClick()
            val row = "trusted-custom-app-row-${app.packageName}"
            fun hasRow() = compose.onAllNodesWithTag(row).fetchSemanticsNodes().isNotEmpty()
            compose.waitUntil(5000) { hasRow() }
            assertTrue(app.packageName in TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.SOFTWARE))
            assertFalse(app.packageName in TrustedBrowsers.trustedPackages(context))
            scenario.recreate()
            compose.waitUntil(5000) {
                compose.onAllNodesWithTag("trusted-browser-${browser.packageName}").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("trusted-apps-list").performScrollToNode(hasTestTag(row))
            compose.onNodeWithTag(row).performScrollTo().performClick()
            compose.onNodeWithTag("trusted-custom-app-remove-${app.packageName}").performScrollTo().performClick()
            compose.waitUntil(5000) { !hasRow() }
            assertFalse(app.packageName in TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.SOFTWARE))
        }
    }

    @Test fun softwareConsentCanBeCancelledAndRevokedIndependently() {
        val softwareTag = "trusted-browser-software-${browser.packageName}"
        val hardwareTag = "trusted-browser-${browser.packageName}"
        val intent = Intent(context, TrustedBrowsersActivity::class.java)
        ActivityScenario.launch<TrustedBrowsersActivity>(intent).use { scenario ->
            fun waitForRow() = compose.waitUntil(5000) {
                compose.onAllNodesWithTag(softwareTag).fetchSemanticsNodes().isNotEmpty()
            }
            waitForRow()
            compose.onNodeWithTag(softwareTag).performScrollTo().performClick()
            lateinit var cancelLabel: String
            scenario.onActivity { cancelLabel = it.getString(R.string.cancel) }
            compose.onNodeWithText(cancelLabel).performClick()
            compose.onNodeWithTag(softwareTag).assertIsOff().performClick()
            compose.onNodeWithTag("trusted-consent-confirm").performClick()
            compose.waitUntil(5000) { browser.packageName in TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.SOFTWARE) }
            scenario.recreate()
            waitForRow()
            compose.onNodeWithTag(softwareTag).assertIsOn()
            compose.onNodeWithTag(hardwareTag).assertIsOff().performScrollTo().performClick()
            compose.waitUntil(5000) { browser.packageName in TrustedBrowsers.trustedPackages(context) }
            compose.waitUntil(5000) { compose.onAllNodes(hasTestTag(softwareTag) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(softwareTag).performScrollTo().performClick()
            compose.waitUntil(5000) { browser.packageName !in TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.SOFTWARE) }
            assertTrue(browser.packageName in TrustedBrowsers.trustedPackages(context))
        }
    }

    @Test fun softwareCreationDisplaysTheAuthorizedBrowserAndOriginBeforeCancellation() {
        assertTrue(TrustedBrowsers.setTrustScopes(context, browser, hardware = false, software = true))
        val dao = PasswordDatabase.getDatabase(context).passkeyDao()
        val before = runBlocking { dao.getAllPasskeysSync() }
        val origin = "https://login.example.com"
        val signing = context.packageManager.getPackageInfo(
            browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES
        ).signingInfo!!
        val caller = android.service.credentials.CallingAppInfo(browser.packageName, signing, origin)
        val json = """{"challenge":"AQIDBA","rp":{"id":"example.com","name":"Example"},"user":{"id":"BQYH","name":"fixture","displayName":"Fixture"},"pubKeyCredParams":[{"type":"public-key","alg":-7}]}"""
        val request = CreatePublicKeyCredentialRequest(json, clientDataHash = ByteArray(32))
        val platform = android.service.credentials.CreateCredentialRequest(caller, request.type, request.credentialData)
        val intent = Intent(context, PasskeyCreateActivity::class.java)
            .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST", platform)
            .putExtra(MonicaCredentialProviderService.EXTRA_REQUEST_JSON, json)
            .putExtra(MonicaCredentialProviderService.EXTRA_RP_ID, "example.com")
            .putExtra(MonicaCredentialProviderService.EXTRA_USER_NAME, "fixture")
            .putExtra(MonicaCredentialProviderService.EXTRA_USER_DISPLAY_NAME, "Fixture")
        ActivityScenario.launchActivityForResult<PasskeyCreateActivity>(intent).use { scenario ->
            compose.waitUntil(10000) { compose.onAllNodesWithText(origin).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(browser.packageName, substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(origin).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
            val error = androidx.credentials.provider.PendingIntentHandler.retrieveCreateCredentialException(
                scenario.result.resultData
            )
            assertTrue(error is androidx.credentials.exceptions.CreateCredentialCancellationException)
        }
        assertEquals(before, runBlocking { dao.getAllPasskeysSync() })
    }

    @Test fun unsupportedRegistrationExplainsTheOptionBeforeOpeningTheKey() {
        assertTrue(TrustedBrowsers.setTrusted(context, browser, true))
        val signing = context.packageManager.getPackageInfo(browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = android.service.credentials.CallingAppInfo(browser.packageName, signing, "https://example.com")
        val json = """{"challenge":"AQIDBA","rp":{"id":"example.com","name":"Example"},
            "user":{"id":"BQYH","name":"fixture"},"pubKeyCredParams":[{"type":"public-key","alg":-7}],
            "extensions":{"prf":{}}}"""
        val request = CreatePublicKeyCredentialRequest(json, clientDataHash = ByteArray(32))
        val intent = Intent(context, HardwareSecurityKeyActivity::class.java).setAction(HardwareSecurityKeyActivity.ACTION_CREATE)
            .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST",
                android.service.credentials.CreateCredentialRequest(caller, request.type, request.credentialData))
        assertFalse(HardwareRegistrationRequest.allowsHardware(intent))
        ActivityScenario.launch<HardwareSecurityKeyActivity>(intent).use { scenario ->
            compose.waitUntil(5000) { compose.onAllNodesWithTag("hardware-error").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("prf", substring = true).assertIsDisplayed()
            compose.onNodeWithTag("hardware-perform").assertDoesNotExist()
            compose.onNodeWithTag("hardware-pin-card").assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.hardware_key_find_usb)).assertDoesNotExist()
            scenario.onActivity { activity ->
                assertNull(state(activity).request)
                val canUseHardware = HardwareSecurityKeyActivity::class.java.getDeclaredMethod("canUseHardware")
                canUseHardware.isAccessible = true
                assertEquals(false, canUseHardware.invoke(activity))
            }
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
            compose.onNodeWithTag("hardware-perform").assertDoesNotExist()
            compose.onNodeWithTag("hardware-error").assertExists()
        }
    }
    @Test fun nativeOriginComesFromTheInstalledCertificateAndAcceptsNoDelegatedHash() {
        val signing = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_SIGNING_CERTIFICATES,
        ).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(context.packageName, signing)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(signing.apkContentsSigners.single().toByteArray())
        val origin = "android:apk-key-hash:" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        val verdict = PasskeyRequestValidator.validate(context, "{}", "example.com", caller)
        assertEquals(origin, verdict.resolvedOrigin)
        assertFalse(verdict.strictBlock)
        assertNull(verdict.delegatedOrigin)
        val web = """{"origin":"https://example.com"}"""
        assertTrue(PasskeyRequestValidator.validate(context, web, "example.com", caller).strictBlock)
        assertTrue(PasskeyRequestValidator.validate(context, "{}", "example.com", caller, ByteArray(32)).strictBlock)
    }

    @Test fun unapprovedDelegationRejectsSoftwareRegistrationAndSignInWithoutWriting() {
        val signing = context.packageManager.getPackageInfo(
            browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES,
        ).signingInfo!!
        val caller = android.service.credentials.CallingAppInfo(browser.packageName, signing, "https://example.com")
        val dao = PasswordDatabase.getDatabase(context).passkeyDao()
        val before = runBlocking { dao.getAllPasskeysSync() }
        val createJson = """{"challenge":"AQIDBA","rp":{"id":"example.com","name":"Example"},"user":{"id":"BQYH","name":"fixture","displayName":"Fixture"},"pubKeyCredParams":[{"type":"public-key","alg":-7}]}"""
        val create = CreatePublicKeyCredentialRequest(createJson, clientDataHash = ByteArray(32))
        val registration = Intent(context, PasskeyCreateActivity::class.java)
            .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST",
                android.service.credentials.CreateCredentialRequest(caller, create.type, create.credentialData))
        ActivityScenario.launchActivityForResult<PasskeyCreateActivity>(registration).use {
            val error = PendingIntentHandler.retrieveCreateCredentialException(it.result.resultData)
            assertTrue(error is CreateCredentialUnknownException)
            assertEquals("Passkey request validation failed", error?.message)
        }
        val id = UUID.randomUUID().toString()
        val row = PasskeyEntry(
            credentialId = id, rpId = "example.com", rpName = "Example", userId = "BQYH",
            userName = "fixture", userDisplayName = "Fixture", publicKey = "synthetic", privateKeyAlias = "fixture-$id",
        )
        val recordId = runBlocking { dao.insertCopy(row) }
        try {
            val json = """{"challenge":"AQIDBA","rpId":"example.com"}"""
            val option = GetPublicKeyCredentialOption(json, clientDataHash = ByteArray(32))
            val platform = android.service.credentials.GetCredentialRequest(caller, listOf(
                android.credentials.CredentialOption.Builder(option.type, option.requestData, option.candidateQueryData).build(),
            ))
            val signIn = Intent(context, PasskeyAuthActivity::class.java)
                .putExtra("android.service.credentials.extra.GET_CREDENTIAL_REQUEST", platform)
                .putExtra(MonicaCredentialProviderService.EXTRA_REQUEST_JSON, json)
                .putExtra(MonicaCredentialProviderService.EXTRA_CREDENTIAL_ID, id)
                .putExtra(MonicaCredentialProviderService.EXTRA_RECORD_ID, recordId)
            ActivityScenario.launchActivityForResult<PasskeyAuthActivity>(signIn).use {
                val error = PendingIntentHandler.retrieveGetCredentialException(it.result.resultData)
                assertTrue(error is GetCredentialUnknownException)
                assertEquals("Passkey request validation failed", error?.message)
            }
            assertEquals(row.copy(id = recordId), runBlocking { dao.getPasskeyByRecordId(recordId) })
        } finally {
            runBlocking { dao.deleteByRecordId(recordId) }
        }
        assertEquals(before, runBlocking { dao.getAllPasskeysSync() })
    }

    @Test fun revocationWhileHardwareRequestIsOpenDiscardsItsLateResult() {
        assertTrue(TrustedBrowsers.setTrusted(context, browser, true))
        val signing = context.packageManager.getPackageInfo(
            browser.packageName, PackageManager.GET_SIGNING_CERTIFICATES,
        ).signingInfo!!
        val caller = android.service.credentials.CallingAppInfo(browser.packageName, signing, "https://example.com")
        val json = """{"challenge":"AQIDBA","rpId":"example.com"}"""
        val option = GetPublicKeyCredentialOption(json, clientDataHash = ByteArray(32))
        val platform = android.service.credentials.GetCredentialRequest(caller, listOf(
            android.credentials.CredentialOption.Builder(option.type, option.requestData, option.candidateQueryData).build(),
        ))
        val target = Intent(context, HardwareSecurityKeyActivity::class.java)
            .setAction(HardwareSecurityKeyActivity.ACTION_GET)
            .putExtra("android.service.credentials.extra.GET_CREDENTIAL_REQUEST", platform)
        ActivityScenario.launchActivityForResult<HardwareSecurityKeyActivity>(target).use { scenario ->
            compose.waitUntil(5000) {
                var ready = false
                scenario.onActivity { ready = state(it).request != null }
                ready
            }
            assertTrue(TrustedBrowsers.setTrusted(context, browser, false))
            scenario.onActivity { activity ->
                val complete = HardwareSecurityKeyActivity::class.java.getDeclaredMethod(
                    "returnCredential", String::class.java, Boolean::class.javaPrimitiveType,
                ).apply { isAccessible = true }
                complete.invoke(activity, """{"id":"AQI","rawId":"AQI","type":"public-key","response":{"signature":"AQI"}}""", false)
            }
            assertEquals(android.app.Activity.RESULT_CANCELED, scenario.result.resultCode)
            val error = PendingIntentHandler.retrieveGetCredentialException(scenario.result.resultData)
            assertTrue(error is androidx.credentials.exceptions.GetCredentialCancellationException)
        }
    }

    private fun state(activity: HardwareSecurityKeyActivity): HardwareKeyUiState =
        (HardwareSecurityKeyActivity::class.java.getDeclaredField("state\$delegate").apply { isAccessible = true }.get(activity) as State<*>).value as HardwareKeyUiState
}
