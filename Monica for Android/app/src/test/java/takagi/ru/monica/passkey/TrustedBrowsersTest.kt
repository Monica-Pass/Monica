package takagi.ru.monica.passkey

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.*
import android.net.Uri
import org.robolectric.RuntimeEnvironment
import android.content.IntentFilter
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrustedBrowsersTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val pkg = "test.synthetic.browser"
    private val first = Signature(byteArrayOf(1, 2, 3))
    private val second = Signature(byteArrayOf(4, 5, 6))
    private fun fingerprint(s: Signature) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        .joinToString(":") { "%02X".format(it) }
    private fun install(name: String = pkg, signatures: Array<Signature> = arrayOf(first), browser: Boolean = true) {
        val signing = Shadow.newInstanceOf(SigningInfo::class.java)
        shadowOf(signing).setSignatures(signatures)
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = name; versionName = "1.0"; versionCode = 1; signingInfo = signing
            applicationInfo = ApplicationInfo().apply { packageName = name; nonLocalizedLabel = name }
        })
        val resolved = ResolveInfo().apply {
            filter = IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_BROWSABLE); addDataScheme("https")
                if (!browser) addDataAuthority("example.com", null)
            }
            activityInfo = ActivityInfo().apply {
                packageName = name; this.name = "BrowserActivity"
                applicationInfo = context.packageManager.getApplicationInfo(name, 0)
                exported = true; enabled = true
            }
        }
        shadowOf(context.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE), resolved)
    }
    private fun record(name: String = pkg, signature: Signature = first) {
        val data = JSONObject().put(name, JSONObject().put("v", "1.0 (1)").put("f", fingerprint(signature)))
        context.getSharedPreferences("trusted_browsers", 0).edit().putString("records", data.toString()).commit()
    }
    private fun customFingerprints(name: String = pkg): Set<String> {
        val apps = JSONObject(TrustedBrowsers.allowlistJson(context)).getJSONArray("apps")
        return (0 until apps.length()).flatMap { i ->
            val info = apps.getJSONObject(i).getJSONObject("info")
            if (info.getString("package_name") != name) emptyList() else {
                val certs = info.getJSONArray("signatures")
                (0 until certs.length()).map { certs.getJSONObject(it).getString("cert_fingerprint_sha256") }
            }
        }.toSet()
    }

    @Test fun libreCaBLEPackageRenameKeepsOnlyTheOriginalReleaseCertificate() {
        val release = setOf("86:44:E2:17:76:07:C7:5C:BC:B7:E3:DE:0E:AB:3E:BB:E6:3B:0B:59:56:BC:1C:A0:DB:EC:53:3E:49:31:1F:E1")
        assertEquals(release, customFingerprints("com.dev.fido.bridge"))
        assertEquals(release, customFingerprints("io.github.gn998.librecable"))
    }

    @Test fun revocationIsObservedAfterAnEarlierOriginLookup() {
        install(); record(); assertEquals(setOf(fingerprint(first)), customFingerprints())
        context.getSharedPreferences("trusted_browsers", 0).edit().remove("records").commit()
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun replacedSignatureInvalidatesAnAlreadyLoadedAllowlist() {
        install(); record(); assertTrue(customFingerprints().isNotEmpty())
        install(signatures = arrayOf(second))
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun addingAnotherSignerNeverExtendsSingleSignerConsent() {
        install(signatures = arrayOf(first, second)); record()
        assertTrue(TrustedBrowsers.trustedPackages(context).isEmpty())
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun explicitlyTrustedAlternativeBuildOfBuiltinPackageIsIncluded() {
        install("com.android.chrome"); record("com.android.chrome")
        assertTrue(customFingerprints("com.android.chrome").contains(fingerprint(first)))
    }
    @Test fun siteSpecificLinkHandlerIsNotOfferedAsBrowser() {
        install(browser = false)
        assertTrue(TrustedBrowsers.installedBrowsers(context).none { it.packageName == pkg })
    }
    @Test fun matchingStoredCertificateIsAcceptedButDifferentCertificateIsNot() {
        install(); record()
        assertEquals(setOf(pkg), TrustedBrowsers.trustedPackages(context))
        install(signatures = arrayOf(second))
        assertTrue(TrustedBrowsers.trustedPackages(context).isEmpty())
    }
    @Test fun consentPinsDisplayedCertificateAndCanBeRevoked() {
        install()
        val item = TrustedBrowsers.installedBrowsers(context).single()
        assertTrue(TrustedBrowsers.setTrusted(context, item, true))
        assertEquals(setOf(fingerprint(first)), customFingerprints())
        assertTrue(TrustedBrowsers.setTrusted(context, item, false))
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun replacedPackageCannotBeTrustedUsingStaleDisplayedRow() {
        install()
        val item = TrustedBrowsers.installedBrowsers(context).single()
        install(signatures = arrayOf(second))
        assertFalse(TrustedBrowsers.setTrusted(context, item, true))
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun differentDisplayedVersionRequiresRefreshBeforeConsent() {
        install()
        val item = TrustedBrowsers.installedBrowsers(context).single().copy(currentVersion = "old version")
        assertFalse(TrustedBrowsers.setTrusted(context, item, true))
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun multipleSignersCannotBeNewlyTrusted() {
        install(signatures = arrayOf(first, second))
        assertFalse(TrustedBrowsers.setTrusted(context, TrustedBrowsers.installedBrowsers(context).single(), true))
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun malformedConsentFailsClosed() {
        install()
        context.getSharedPreferences("trusted_browsers", 0).edit().putString("records", "{broken").commit()
        assertTrue(customFingerprints().isEmpty())
    }
    @Test fun androidXValidatesPinnedCallerOnlyWithinHardwareConsentScope() {
        install(); record()
        val signing = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(pkg, signing, "https://example.com")
        assertNull(PasskeyBrowserOrigin.read(context, caller))
        assertEquals("https://example.com", PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true))
        TrustedBrowsers.setTrusted(context, TrustedBrowsers.installedBrowsers(context).single(), false)
        assertNull(PasskeyBrowserOrigin.read(context, caller, allowUserTrusted = true))
    }
    @Test fun consentForAnUninstalledBrowserCanStillBeRemoved() {
        record()
        val orphan = TrustedBrowsers.orphanTrusted(context).single()
        assertFalse(orphan.installed)
        assertFalse(orphan.trusted)
        assertTrue(orphan.hasStoredTrust)
        assertFalse(TrustedBrowsers.setTrusted(context, orphan, true))
        assertTrue(TrustedBrowsers.setTrusted(context, orphan, false))
        assertTrue(TrustedBrowsers.orphanTrusted(context).isEmpty())
    }

}
