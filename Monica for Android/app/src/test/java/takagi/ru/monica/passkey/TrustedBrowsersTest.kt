package takagi.ru.monica.passkey

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.*
import android.net.Uri
import androidx.credentials.provider.CallingAppInfo
import takagi.ru.monica.passkey.hardware.HardwareRequestException
import takagi.ru.monica.passkey.hardware.HardwareRequestFailure
import takagi.ru.monica.passkey.hardware.HardwareRequestOrigin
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

    @Test fun onlyCurrentLibreCaBLEPackageHasBuiltInReleaseTrust() {
        val release = setOf("86:44:E2:17:76:07:C7:5C:BC:B7:E3:DE:0E:AB:3E:BB:E6:3B:0B:59:56:BC:1C:A0:DB:EC:53:3E:49:31:1F:E1")
        assertTrue(customFingerprints("com.dev.fido.bridge").isEmpty())
        assertEquals(release, customFingerprints("io.github.gn998.librecable"))
    }

    @Test fun shippedAllowlistPinsOnlyReleaseCertificatesAndUniquePackageNames() {
        val apps = JSONObject(PasskeyBrowserOrigin.builtInAllowlistJson(context)).getJSONArray("apps")
        val names = mutableSetOf<String>()
        val sha256 = Regex("[0-9A-F]{2}(:[0-9A-F]{2}){31}")
        for (index in 0 until apps.length()) {
            val info = apps.getJSONObject(index).getJSONObject("info")
            val name = info.getString("package_name")
            assertTrue(name, names.add(name))
            assertFalse(name, name.endsWith(".debug"))
            val signatures = info.getJSONArray("signatures")
            assertTrue(name, signatures.length() > 0)
            for (i in 0 until signatures.length()) {
                val signature = signatures.getJSONObject(i)
                assertEquals(name, "release", signature.getString("build"))
                assertTrue(name, sha256.matches(signature.getString("cert_fingerprint_sha256")))
            }
        }
    }

    @Test fun unapprovedOrWronglySignedCallersCannotDelegateInEitherScope() {
        val origin = "https://example.com"
        val request = JSONObject().put("origin", origin).toString()
        for (name in listOf(pkg, "com.dev.fido.bridge", "io.github.gn998.librecable", "com.android.chrome")) {
            install(name)
            val signing = context.packageManager.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
            val caller = CallingAppInfo(name, signing, origin)
            for (json in listOf("{}", request)) {
                val verdict = PasskeyRequestValidator.validate(context, json, "example.com", caller)
                assertTrue(name, verdict.strictBlock)
                assertNull(verdict.delegatedOrigin)
                assertEquals(PasskeyOriginResolver.Source.INVALID_FALLBACK, verdict.resolvedSource)
                assertThrows(IllegalArgumentException::class.java) {
                    PasskeyOriginResolver.resolveAfterConfirmation(context, json, caller, "example.com", null)
                }
            }
            val rejection = assertThrows(HardwareRequestException::class.java) {
                HardwareRequestOrigin.resolve(context, caller, "example.com", ByteArray(32))
            }
            assertEquals(HardwareRequestFailure.BROWSER_NOT_TRUSTED, rejection.failure)
        }
        assertTrue(PasskeyRequestValidator.validate(context, request, "example.com", null).strictBlock)
        assertTrue(PasskeyRequestValidator.validate(context, "{}", "example.com", null).strictBlock)
    }

    @Test fun builtInAndManualGrantsRequireTheSameWebsiteAndValidClientHash() {
        install()
        val signing = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        fun resolve(origin: String, manual: Boolean, json: String = "{}", hashSize: Int = 32) =
            PasskeyOriginResolver.resolveWithCaller(
                context, json, CallingAppInfo(pkg, signing, origin), "example.com",
                PasskeyBrowserOrigin.ResolvedDelegatedOrigin(origin, userTrusted = manual), ByteArray(hashSize),
            )
        val site = "https://login.example.com"
        for (manual in listOf(false, true)) {
            val equivalent = JSONObject().put("origin", "$site:443/").toString()
            assertEquals(site, resolve(site, manual, equivalent).origin)
            val invalid = PasskeyOriginResolver.Source.INVALID_FALLBACK
            assertEquals(invalid, resolve("https://other.example", manual).source)
            assertEquals(invalid, resolve("http://example.com", manual).source)
            assertEquals(invalid, resolve("$site:65536", manual).source)
            assertEquals(invalid, resolve(site, manual, hashSize = 31).source)
            for (value in listOf("https://example.com", "$site:8443", "$site/path", "", JSONObject.NULL)) {
                val request = JSONObject().put("origin", value).toString()
                assertEquals(invalid, resolve(site, manual, request).source)
            }
        }
    }

    @Test fun revocationAndSignatureReplacementRejectPendingRequestsInBothScopes() {
        install()
        val item = TrustedBrowsers.installedBrowsers(context).single()
        val signing = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val site = "https://example.com"
        val caller = CallingAppInfo(pkg, signing, site)
        val hash = ByteArray(32)
        fun software() = PasskeyRequestValidator.validate(context, "{}", "example.com", caller, hash)
        fun hardware() = HardwareRequestOrigin.resolve(context, caller, "example.com", hash)
        assertTrue(TrustedBrowsers.setTrustScopes(context, item, hardware = true, software = true))
        assertEquals(site, software().delegatedOrigin)
        assertEquals(site, hardware())
        assertTrue(TrustedBrowsers.setTrustScopes(context, item, hardware = false, software = true))
        assertThrows(HardwareRequestException::class.java) { hardware() }
        assertEquals(site, software().delegatedOrigin)
        assertTrue(TrustedBrowsers.setTrustScopes(context, item, hardware = true, software = true))
        install(signatures = arrayOf(second))
        assertTrue(software().strictBlock)
        assertThrows(HardwareRequestException::class.java) { hardware() }
        assertThrows(IllegalArgumentException::class.java) {
            PasskeyOriginResolver.resolveAfterConfirmation(context, "{}", caller, "example.com", site, hash)
        }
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
    private fun installCustomApp(
        name: String = "com.example.client",
        label: String = "Example Client",
        signatures: Array<Signature> = arrayOf(first),
        hasLauncher: Boolean = true,
    ) {
        val signing = Shadow.newInstanceOf(SigningInfo::class.java)
        shadowOf(signing).setSignatures(signatures)
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = name; versionName = "8.0.0"; versionCode = 800; signingInfo = signing
            applicationInfo = ApplicationInfo().apply { packageName = name; nonLocalizedLabel = label }
        })
        if (hasLauncher) {
            val resolved = ResolveInfo().apply {
                filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
                activityInfo = ActivityInfo().apply {
                    packageName = name; this.name = "MainActivity"
                    applicationInfo = context.packageManager.getApplicationInfo(name, 0)
                    exported = true; enabled = true
                }
            }
            shadowOf(context.packageManager).addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), resolved)
        }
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

    @Test fun legacyRecordGrantsOnlyHardwareScopeAndNeverSoftwareScope() {
        install(); record()
        val signing = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(pkg, signing, "https://example.com")
        assertNull(PasskeyBrowserOrigin.read(context, caller))
        assertEquals("https://example.com", PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.HARDWARE))
        assertNull(PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.SOFTWARE))
        assertTrue(TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.HARDWARE).contains(pkg))
        assertTrue(TrustedBrowsers.trustedPackages(context, TrustedBrowsers.Scope.SOFTWARE).isEmpty())
    }

    @Test fun browserSoftwareScopeIsIndependentFromHardwareScope() {
        install()
        val item = TrustedBrowsers.installedBrowsers(context).single()
        assertTrue(TrustedBrowsers.setTrustScopes(context, item, hardware = false, software = true))
        val signing = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(pkg, signing, "https://example.com")
        assertNull(PasskeyBrowserOrigin.read(context, caller))
        assertNull(PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.HARDWARE))
        assertEquals("https://example.com", PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.SOFTWARE))
        val reloaded = TrustedBrowsers.installedBrowsers(context).single()
        assertFalse(reloaded.trusted)
        assertTrue(reloaded.softwareTrusted)
    }

    @Test fun customPrivilegedAppCanBePinnedForSoftwarePasskeyAndInvalidatesOnSignatureChange() {
        val customPkg = "com.example.client"
        installCustomApp(name = customPkg)
        assertTrue(TrustedBrowsers.installedBrowsers(context).none { it.packageName == customPkg })
        val candidate = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == customPkg }
        assertTrue(candidate.customApp)
        assertFalse(candidate.browserCandidate)
        assertTrue(TrustedBrowsers.setTrustScopes(context, candidate, hardware = false, software = true))

        val signing = context.packageManager.getPackageInfo(customPkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(customPkg, signing, "https://example.com")
        assertNull(PasskeyBrowserOrigin.read(context, caller))
        assertNull(PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.HARDWARE))
        assertEquals("https://example.com", PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.SOFTWARE))

        val resolved = PasskeyOriginResolver.resolveOriginWithMeta(context, "{}", caller, "example.com")
        assertEquals("https://example.com", resolved.origin)
        assertEquals(PasskeyOriginResolver.Source.CALLING_APP_ORIGIN, resolved.source)

        // Subdomain of rpId is also accepted via HardwareRequestOrigin.requireWebOrigin.
        val subCaller = androidx.credentials.provider.CallingAppInfo(customPkg, signing, "https://auth.example.com")
        val subResolved = PasskeyOriginResolver.resolveOriginWithMeta(context, "{}", subCaller, "example.com")
        assertEquals("https://auth.example.com", subResolved.origin)
        assertEquals(PasskeyOriginResolver.Source.CALLING_APP_ORIGIN, subResolved.source)

        // Signature replacement invalidates software trust immediately.
        installCustomApp(name = customPkg, signatures = arrayOf(second))
        val afterChange = TrustedBrowsers.customTrustedApps(context).single { it.packageName == customPkg }
        assertTrue(afterChange.signatureChanged)
        assertFalse(afterChange.softwareTrusted)
        assertNull(PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.SOFTWARE))
    }

    @Test fun confirmationRequiresTheSameSoftwareOriginEvenIfHardwareStaysEnabled() {
        installCustomApp()
        val app = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == "com.example.client" }
        val signing = context.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(app.packageName, signing, "https://auth.example.com")
        assertTrue(TrustedBrowsers.setTrustScopes(context, app, hardware = true, software = true))
        val verdict = PasskeyRequestValidator.validate(context, "{}", "example.com", caller)
        assertEquals("https://auth.example.com", verdict.delegatedOrigin)
        assertTrue(verdict.callingAppDisplay!!.contains(app.packageName))
        fun confirm(origin: String?) = PasskeyOriginResolver.resolveAfterConfirmation(
            context, "{}", caller, "example.com", origin,
        )
        assertEquals(verdict.delegatedOrigin, confirm(verdict.delegatedOrigin).origin)
        assertThrows(IllegalArgumentException::class.java) { confirm(null) }
        assertTrue(TrustedBrowsers.setTrustScopes(context, app, hardware = true, software = false))
        assertThrows(IllegalArgumentException::class.java) { confirm(verdict.delegatedOrigin) }
        assertEquals(verdict.delegatedOrigin, PasskeyBrowserOrigin.read(context, caller, PasskeyBrowserOrigin.Scope.HARDWARE))
    }

    @Test fun conflictingOriginsWithinOneRpAreRejectedBeforeShowingConfirmation() {
        installCustomApp()
        val app = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == "com.example.client" }
        val signing = context.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(app.packageName, signing, "https://auth.example.com")
        assertTrue(TrustedBrowsers.setTrustScopes(context, app, hardware = false, software = true))
        val request = """{"origin":"https://login.example.com"}"""
        val verdict = PasskeyRequestValidator.validate(context, request, "example.com", caller)
        assertTrue(verdict.strictBlock)
        assertNull(verdict.delegatedOrigin)
        assertThrows(IllegalArgumentException::class.java) {
            PasskeyOriginResolver.resolveAfterConfirmation(context, request, caller, "example.com", null)
        }
    }

    @Test fun customPrivilegedAppRejectsMultiSignerAndSelfPackage() {
        val customPkg = "com.example.multisigner"
        installCustomApp(name = customPkg, signatures = arrayOf(first, second))
        val candidate = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == customPkg }
        assertNull(candidate.certificateSha256)
        assertFalse(TrustedBrowsers.setTrustScopes(context, candidate, hardware = false, software = true))

        val selfItem = TrustedBrowsers.Item(
            packageName = context.packageName,
            label = "Monica",
            installed = true,
            builtIn = false,
            trusted = false,
            signatureChanged = false,
            currentVersion = "1.0 (1)",
            trustedVersion = null,
            certificateSha256 = fingerprint(first),
            hasStoredTrust = false,
            browserCandidate = false,
            softwareTrusted = false,
            customApp = true,
        )
        assertFalse(TrustedBrowsers.setTrustScopes(context, selfItem, hardware = false, software = true))
    }

    @Test fun userTrustedDelegatedOriginFailsClosedOnInvalidOrMismatchedRpIdAndNeverFallsBackToRpIdHttps() {
        val customPkg = "com.example.client"
        installCustomApp(name = customPkg)
        val candidate = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == customPkg }
        assertTrue(TrustedBrowsers.setTrustScopes(context, candidate, hardware = false, software = true))
        val signing = context.packageManager.getPackageInfo(customPkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!

        val invalidCases = listOf(
            "https://evil.com" to "example.com",
            "https://notexample.com" to "example.com",
            "http://example.com" to "example.com",
            "https://example.com/path?x=1" to "example.com",
            "https://user@example.com" to "example.com",
            "https://example.co.uk" to "co.uk",
            "https://example.com" to "",
        )
        for ((origin, rpId) in invalidCases) {
            val caller = androidx.credentials.provider.CallingAppInfo(customPkg, signing, origin)
            val resolved = PasskeyOriginResolver.resolveOriginWithMeta(context, "{}", caller, rpId)
            assertEquals("Expected fail-closed for origin=$origin rpId=$rpId",
                PasskeyOriginResolver.Source.INVALID_FALLBACK, resolved.source)
            assertEquals("https://invalid.local", resolved.origin)

            val verdict = PasskeyRequestValidator.validate(context, "{}", rpId, caller)
            assertTrue("Expected strictBlock for origin=$origin rpId=$rpId", verdict.strictBlock)
            assertTrue(verdict.reasons.contains("user_trusted_origin_rejected"))
        }

        // Smuggled requestJson.origin mismatching delegated origin also fails closed.
        val validCaller = androidx.credentials.provider.CallingAppInfo(customPkg, signing, "https://example.com")
        val smuggled = PasskeyOriginResolver.resolveOriginWithMeta(
            context, """{"origin":"https://evil.com"}""", validCaller, "example.com"
        )
        assertEquals(PasskeyOriginResolver.Source.INVALID_FALLBACK, smuggled.source)
        assertEquals("https://invalid.local", smuggled.origin)
    }

    @Test fun equivalentDelegatedOriginRepresentationsPreserveDelegatedFlagAndClientData() {
        val customPkg = "com.example.client"
        installCustomApp(name = customPkg)
        val candidate = TrustedBrowsers.installedCustomAppCandidates(context).single { it.packageName == customPkg }
        assertTrue(TrustedBrowsers.setTrustScopes(context, candidate, hardware = false, software = true))
        val signing = context.packageManager.getPackageInfo(customPkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val caller = androidx.credentials.provider.CallingAppInfo(customPkg, signing, "https://example.com")

        val fromCallingAppOnly = PasskeyOriginResolver.resolveOriginWithMeta(context, "{}", caller, "example.com")
        val fromMatchingRequestJson = PasskeyOriginResolver.resolveOriginWithMeta(
            context, """{"origin":"https://example.com"}""", caller, "example.com"
        )
        assertEquals("https://example.com", fromCallingAppOnly.origin)
        assertEquals("https://example.com", fromMatchingRequestJson.origin)
        assertTrue(fromCallingAppOnly.isDelegatedOrigin)
        assertTrue(fromMatchingRequestJson.isDelegatedOrigin)

        val authA = PasskeyClientDataBuilder.build(
            type = "webauthn.get", challenge = "AQIDBAUGBwgJCgsMDQ4PEA", origin = fromCallingAppOnly.origin,
            callingPackageName = customPkg, hasDelegatedOrigin = fromCallingAppOnly.isDelegatedOrigin,
            suppliedClientDataHash = null,
        )
        val authB = PasskeyClientDataBuilder.build(
            type = "webauthn.get", challenge = "AQIDBAUGBwgJCgsMDQ4PEA", origin = fromMatchingRequestJson.origin,
            callingPackageName = customPkg, hasDelegatedOrigin = fromMatchingRequestJson.isDelegatedOrigin,
            suppliedClientDataHash = null,
        )
        assertEquals(authA.clientDataJson, authB.clientDataJson)
        assertFalse(authA.hasAndroidPackageName)
    }

    @Test fun browserLosingGeneralBrowserClassificationWithSameCertIsNotMarkedSignatureChanged() {
        install(browser = false, signatures = arrayOf(first))
        record(signature = first)
        val orphan = TrustedBrowsers.orphanTrusted(context).single { it.packageName == pkg }
        assertTrue(orphan.installed)
        assertFalse(orphan.trusted)
        assertFalse("Same certificate must not be reported as signature change", orphan.signatureChanged)
        assertTrue(orphan.hasStoredTrust)
    }

    @Test fun uninstalledCustomAppAppearsInOrphansAndCanBeRemoved() {
        val customPkg = "com.example.removed"
        val data = JSONObject().put(
            customPkg,
            JSONObject()
                .put("v", "1.0 (1)")
                .put("f", fingerprint(first))
                .put("h", false)
                .put("s", true)
                .put("k", "app"),
        )
        context.getSharedPreferences("trusted_browsers", 0).edit().putString("records", data.toString()).commit()
        val orphan = TrustedBrowsers.orphanTrusted(context).single()
        assertEquals(customPkg, orphan.packageName)
        assertTrue(orphan.customApp)
        assertFalse(orphan.installed)
        assertFalse(orphan.softwareTrusted)
        assertTrue(TrustedBrowsers.setTrustScopes(context, orphan, hardware = false, software = false))
        assertTrue(TrustedBrowsers.orphanTrusted(context).isEmpty())
    }

}
