package takagi.ru.monica.credentialexchange

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.provider.PendingIntentHandler
import androidx.test.core.app.ActivityScenario
import androidx.room.withTransaction
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import takagi.ru.monica.autofill_ng.AutofillPreferences
import kotlinx.serialization.json.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.passkey.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import java.net.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Two separate instrumentation invocations exercise a cold provider process.
 * Opt-in test APK/user only. The HTTPS fixture is a native RP associated with the
 * actual test package/signing certificate, not an impersonated browser origin. */
@SdkSuppress(minSdkVersion = 34)
class CxfProviderCeremonyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrument get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrument.targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val prefs get() = context.getSharedPreferences("cxf-ceremony-fixture", 0)
    private val rp = "rp.monica.test"
    private val password get() = requireNotNull(args.getString("syntheticMasterPassword"))
    private fun ready(isolatedAlgorithmFixture: Boolean = false) {
        val dedicatedPackage = isolatedAlgorithmFixture && args.getString("isolatedPasskeyAlgorithms") == "true" &&
            context.packageName in setOf("takagi.ru.monica.prf335pqmain.localedebug", "takagi.ru.monica.prf335pqfd.localedebug")
        assumeTrue(args.getString("cxfCeremony") == "true" && context.packageName.endsWith(".localedebug") &&
            (android.os.Process.myUid() / 100000 > 0 || dedicatedPackage))
        check(runBlocking { SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready })
    }
    @Test fun prepare() {
        ready()
        val security = SecurityManager(context)
        check(if (security.isMasterPasswordSet()) security.verifyMasterPassword(password) else security.setMasterPassword(password))
        runBlocking {
            val fixture = TransferFixture()
            try { with(fixture) {
                val sample = decoded().items.single()
                for (kind in listOf("ordinary", "blob", "prf")) {
                    val key = sample.passkeys.single().copy(credentialId = CxfCredentialCodec.base64Url(java.util.UUID.randomUUID().toString().toByteArray()),
                        rpId = rp, blobs = if (kind == "ordinary") null else if (kind == "prf") PasskeyBlobs.parse(PrfMigrationFixture.prfOnly) else PasskeyBlobs.parse(Json.parseToJsonElement(
                            """{"credBlob":"AP_-","largeBlob":{"uncompressedSize":5,"data":"y0jNyckHAA"}}""").jsonObject))
                    val item = sample.copy(title = "Cold ceremony fixture", logins = emptyList(), passkeys = listOf(key))
                    val src = CxfCredentialCodec.decode(CxfCredentialCodec.encode(listOf(item), "RP", setOf("passkey")))
                    assertEquals(1, importer.importExchange(src, ImportDestination.Local).imported)
                    check(prefs.edit().putString(kind, key.credentialId).commit())
                }
                check(prefs.edit().putInt("pid", android.os.Process.myPid())
                    .putString("public", Base64.getEncoder().encodeToString(pair.public.encoded)).commit())
            } } finally { fixture.close() }
        }
    }

    @Test fun verifyColdAssertions() {
        ready()
        assertNotEquals(prefs.getInt("pid", -1), android.os.Process.myPid())
        withFixtureProxy {
            for ((kind, requestBlobs) in listOf("ordinary" to false, "ordinary" to true, "blob" to false, "blob" to true, "prf" to false, "prf" to true)) {
                val id = requireNotNull(prefs.getString(kind, null))
                val row = runBlocking { requireNotNull(PasswordDatabase.getDatabase(context).passkeyDao().getLocalPasskeyById(id)) }
                assertCeremony(row, Base64.getDecoder().decode(prefs.getString("public", null)), kind, requestBlobs)
            }
        }
    }

    @Test fun verifyNativeVaultAssertions() {
        ready()
        withFixtureProxy {
            val fixture = TransferFixture()
            try { with(fixture) {
                val source = decoded().items.single()
                val blob = PasskeyBlobs.parse(PrfMigrationFixture.combined)
                for (target in runBlocking { listOf(keepass(), mdbx()) }) {
                    val item = source.copy(logins = emptyList(), passkeys = source.passkeys.map { it.copy(rpId = rp, blobs = blob) })
                    val row = runBlocking {
                        val wire = CxfCredentialCodec.encode(listOf(item), "test", setOf("passkey"))
                        assertEquals(1, importer.importExchange(CxfCredentialCodec.decode(wire), target).imported)
                        importedKeys(target).single()
                    }
                    assertCeremony(row, pair.public.encoded, "combined", true)
                    val wire = runBlocking { CredentialExchangeExporter(context).prepare(target, setOf("passkey")).json }
                    assertEquals(blob.fields, CxfCredentialCodec.decode(wire).items.flatMap { it.passkeys }.single { it.credentialId == credentialId }.blobs!!.fields)
                }
            } } finally { runBlocking { fixture.close() } }
        }
    }

    private fun withFixtureProxy(block: () -> Unit) {
        val previous = ProxySelector.getDefault()
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", requireNotNull(args.getString("cxfProxyPort")).toInt()))
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = if (uri.host == rp) listOf(proxy)
                else previous?.select(uri) ?: listOf(Proxy.NO_PROXY)
            override fun connectFailed(uri: URI, sa: SocketAddress, ioe: java.io.IOException) {}
        })
        try { block() } finally { ProxySelector.setDefault(previous) }
    }

    private fun resultDigest(results: JSONObject, name: String): String {
        val bytes = Base64.getUrlDecoder().decode(results.getString(name))
        assertEquals(32, bytes.size)
        return CxfCredentialCodec.base64Url(MessageDigest.getInstance("SHA-256").digest(bytes))
    }

    private fun withLocalRegistration(isolatedAlgorithmFixture: Boolean = false, block: (String) -> Unit) {
        ready(isolatedAlgorithmFixture)
        val security = SecurityManager(context)
        check(if (security.isMasterPasswordSet()) security.verifyMasterPassword(password) else security.setMasterPassword(password))
        val name = "registration-" + java.util.UUID.randomUUID()
        withFixtureProxy { block(name) }
    }

    private fun launchRegistration(name: String, exclude: String? = null, algorithm: Int = -7): ActivityScenario<PasskeyCreateActivity> {
        val options = JSONObject().put("challenge", CxfCredentialCodec.base64Url(ByteArray(32).also(SecureRandom()::nextBytes)))
            .put("rp", JSONObject().put("id", rp).put("name", rp))
            .put("user", JSONObject().put("id", "AQID").put("name", name).put("displayName", name))
            .put("pubKeyCredParams", JSONArray().put(JSONObject().put("type", "public-key").put("alg", algorithm)))
        if (exclude != null) options.put("excludeCredentials", JSONArray().put(JSONObject().put("type", "public-key").put("id", exclude)))
        val request = CreatePublicKeyCredentialRequest(options.toString())
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val platform = android.service.credentials.CreateCredentialRequest(
            android.service.credentials.CallingAppInfo(context.packageName, info), request.type, request.credentialData)
        return ActivityScenario.launchActivityForResult(Intent(context, PasskeyCreateActivity::class.java)
            .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST", platform))
    }

    private fun beginRegistration() {
        compose.waitUntil(15000) { compose.onAllNodesWithTag("passkey-create-confirm").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("passkey-create-confirm").performClick()
        compose.waitUntil(15000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun confirmRegistration() {
        compose.onNode(hasSetTextAction()).performTextInput(password)
        compose.onNodeWithText(context.getString(R.string.confirm)).performClick()
    }

    private fun registrationResult(activity: ActivityScenario<PasskeyCreateActivity>): Intent {
        compose.waitUntil(30000) { activity.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        val result = activity.result
        assertEquals(Activity.RESULT_OK, result.resultCode)
        return requireNotNull(result.resultData)
    }

    private fun rowsFor(name: String) = runBlocking {
        PasswordDatabase.getDatabase(context).passkeyDao().getAllPasskeysSync().filter { it.userName == name }
    }

    private fun registered(name: String, exclude: String? = null, algorithm: Int = -7): JSONObject = launchRegistration(name, exclude, algorithm).use {
        beginRegistration()
        confirmRegistration()
        val response = PendingIntentHandler.retrieveCreateCredentialResponse(
            PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL, registrationResult(it)) as CreatePublicKeyCredentialResponse
        JSONObject(response.registrationResponseJson)
    }

    @Test fun dismissRegistrationVerificationRestoresCreateAndCancel() = withLocalRegistration { name ->
        launchRegistration(name).use { activity ->
            beginRegistration()
            compose.onNode(hasText(context.getString(R.string.cancel)) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
            assertTrue(rowsFor(name).isEmpty())
            compose.onNodeWithTag("passkey-create-confirm").assertIsEnabled()
            compose.onNodeWithText(context.getString(R.string.bind_password)).assertIsEnabled()
            compose.onNodeWithText(context.getString(R.string.cancel)).assertIsEnabled().performClick()
            val error = PendingIntentHandler.retrieveCreateCredentialException(registrationResult(activity))
            assertTrue(error is androidx.credentials.exceptions.CreateCredentialCancellationException)
            assertTrue(rowsFor(name).isEmpty())
        }
    }

    @Test fun recreatedPasswordPromptRequiresFreshVerificationAndCreatesOnce() = withLocalRegistration { name ->
        launchRegistration(name).use { activity ->
            beginRegistration()
            activity.recreate()
            assertTrue(rowsFor(name).isEmpty())
            beginRegistration()
            confirmRegistration()
            val response = PendingIntentHandler.retrieveCreateCredentialResponse(
                PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL, registrationResult(activity)) as CreatePublicKeyCredentialResponse
            assertEquals(JSONObject(response.registrationResponseJson).getString("id"), rowsFor(name).single().credentialId)
        }
    }

    @Test fun registerMlDsa44() = advancedPasskey(-48)
    @Test fun registerMlDsa65() = advancedPasskey(-49)
    @Test fun registerMlDsa87() = advancedPasskey(-50)
    @Test fun registerEs384() = advancedPasskey(-35)
    @Test fun registerEsp384() = advancedPasskey(-51)

    private fun advancedPasskey(algorithm: Int) =
        withLocalRegistration(isolatedAlgorithmFixture = true) { name ->
            val account = name + algorithm
            val response = registered(account, algorithm = algorithm)
            val row = rowsFor(account).single()
            val registration = response.getJSONObject("response")
            assertEquals(algorithm, registration.getInt("publicKeyAlgorithm"))
            assertEquals(algorithm, row.publicKeyAlgorithm)
            val data = Base64.getUrlDecoder().decode(registration.getString("authenticatorData"))
            assertEquals(0x4d, data[32].toInt())
            assertArrayEquals(ByteArray(4), data.copyOfRange(33, 37))
            val publicKey = Base64.getUrlDecoder().decode(registration.getString("publicKey"))
            val id = Base64.getUrlDecoder().decode(response.getString("id"))
            assertArrayEquals(id, data.copyOfRange(55, 55 + id.size))
            assertArrayEquals(CxfPasskeyMaterial.cosePublicKey(publicKey, algorithm),
                data.copyOfRange(55 + id.size, data.size))
            assertCeremony(row, publicKey, "advanced", false)
            val used = rowsFor(account).single()
            assertEquals(0L, used.signCount)
            assertEquals(1, used.useCount)
        }

    @Test fun independentRequestsCanRegisterTwoUsableKeysForSameAccount() = withLocalRegistration { name ->
        val first = registered(name)
        val second = registered(name, CxfCredentialCodec.base64Url(ByteArray(32).also(SecureRandom()::nextBytes)))
        val rows = rowsFor(name)
        assertEquals(2, rows.size)
        assertNotEquals(first.getString("id"), second.getString("id"))
        for (response in listOf(first, second)) {
            val row = rows.single { it.credentialId == response.getString("id") }
            assertCeremony(row, Base64.getUrlDecoder().decode(response.getJSONObject("response").getString("publicKey")), "ordinary", false)
        }
    }

    @Test fun recreatingAfterVerificationWhileSaveIsPendingCancelsWithoutOfferingCreateAgain() = withLocalRegistration { name ->
        val db = PasswordDatabase.getDatabase(context)
        launchRegistration(name).use { activity ->
            beginRegistration()
            runBlocking {
                val writerHeld = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val writer = launch(Dispatchers.IO) {
                    db.withTransaction { writerHeld.complete(Unit); withTimeout(30000) { release.await() } }
                }
                try {
                    withTimeout(10000) { writerHeld.await() }
                    val since = System.currentTimeMillis()
                    confirmRegistration()
                    compose.waitUntil(15000) {
                        PasskeyValidationDiagnostics.readSummary(context).recentEvents.any {
                            it.stage == "create_started" && it.timestamp >= since
                        }
                    }
                    lateinit var original: PasskeyCreateActivity
                    activity.onActivity { original = it; it.recreate() }
                    compose.waitUntil(10000) { original.isDestroyed }
                } finally { release.complete(Unit); writer.join() }
            }
            fun offeredAgain() = compose.onAllNodes(hasTestTag("passkey-create-confirm") and isEnabled())
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            // The replacement can finish directly in onCreate. ActivityScenario.getState()
            // cannot represent that transient lifecycle stage; observe the actual caller result.
            val handoff = java.util.concurrent.CompletableFuture.supplyAsync { activity.result }
            compose.waitUntil(10000) { handoff.isDone || offeredAgain() }
            assertFalse("Recreated verified request offered Create again", offeredAgain())
            val result = handoff.get(10, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val error = PendingIntentHandler.retrieveCreateCredentialException(requireNotNull(result.resultData))
            assertTrue(error is androidx.credentials.exceptions.CreateCredentialCancellationException)
            assertTrue(rowsFor(name).isEmpty())
            instrument.waitForIdleSync()
        }
    }

    @Test fun finishingWithALocalRowWrittenButNoResponseDoesNotReportOrKeepARegistration() = withLocalRegistration { name ->
        val db = PasswordDatabase.getDatabase(context)
        launchRegistration(name).use { activity ->
            beginRegistration()
            val since = System.currentTimeMillis()
            runBlocking {
                val held = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val writer = launch(Dispatchers.IO) {
                    db.withTransaction { held.complete(Unit); withTimeout(30000) { release.await() } }
                }
                try {
                    withTimeout(10000) { held.await() }
                    confirmRegistration()
                    compose.waitUntil(15000) {
                        PasskeyValidationDiagnostics.readSummary(context).recentEvents.any { it.stage == "create_started" && it.timestamp >= since }
                    }
                    // Hold the result dispatcher just until the independent reader sees the commit.
                    // Finishing this Activity now cancels the caller before it can receive a key.
                    activity.onActivity { host ->
                        release.complete(Unit)
                        runBlocking(Dispatchers.IO) {
                            withTimeout(3500) {
                                while (db.passkeyDao().getAllPasskeysSync().none { it.userName == name }) kotlinx.coroutines.delay(10)
                            }
                        }
                        host.finish()
                    }
                } finally { release.complete(Unit); writer.join() }
            }
            compose.waitUntil(10000) { activity.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            assertNull(activity.result.resultData?.let { PendingIntentHandler.retrieveCreateCredentialResponse(PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL, it) })
            compose.waitUntil(5000) { rowsFor(name).isEmpty() }
            assertFalse(PasskeyValidationDiagnostics.readSummary(context).recentEvents.any { it.stage == "result_sent" && it.timestamp >= since })
        }
    }

    @Test fun excludedRegisteredCredentialReturnsInvalidStateAndKeepsOriginalUsable() = withLocalRegistration { name ->
        val first = registered(name)
        val id = first.getString("id")
        launchRegistration(name, id).use { activity ->
            beginRegistration()
            confirmRegistration()
            val data = registrationResult(activity)
            val error = PendingIntentHandler.retrieveCreateCredentialException(data)
            assertTrue("Expected InvalidState and one row; got ${error?.type}, rows=${rowsFor(name).size}",
                error is androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException &&
                    error.domError is androidx.credentials.exceptions.domerrors.InvalidStateError)
        }
        val row = rowsFor(name).single()
        assertEquals(id, row.credentialId)
        assertCeremony(row, Base64.getUrlDecoder().decode(first.getJSONObject("response").getString("publicKey")), "ordinary", false)
    }

    private fun toggleNewPrf(enabled: Boolean) {
        ActivityScenario.launch<PasskeySettingsActivity>(Intent(context, PasskeySettingsActivity::class.java)).use {
            val row = compose.onNodeWithText(context.getString(R.string.passkey_prf_setting))
            compose.waitUntil(10000) { compose.onAllNodes(hasText(context.getString(R.string.passkey_prf_setting)) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            row.performScrollTo().assertIsDisplayed()
            if (enabled) row.assertIsOff() else row.assertIsOn()
            row.performClick()
            compose.waitUntil(10000) { runBlocking { AutofillPreferences(context).createPasskeysWithPrfEnabled.first() } == enabled }
            if (enabled) row.assertIsOn() else row.assertIsOff()
        }
    }

    @Test fun registerSoftwareCredentialsWithAndWithoutPrf() {
        ready()
        val security = SecurityManager(context)
        check(if (security.isMasterPasswordSet()) security.verifyMasterPassword(password) else security.setMasterPassword(password))
        val dao = PasswordDatabase.getDatabase(context).passkeyDao()
        withFixtureProxy {
            assertFalse(runBlocking { AutofillPreferences(context).createPasskeysWithPrfEnabled.first() })
            val fixture = TransferFixture()
            try {
                val vault = runBlocking { fixture.bitwarden() }
                for (kind in listOf("off", "unassociated", "ordinary", "bitwarden", "registered")) {
                    if (kind == "unassociated") {
                        toggleNewPrf(true)
                        val off = runBlocking { requireNotNull(dao.getLocalPasskeyById(requireNotNull(prefs.getString("off-id", null)))) }
                        assertCeremony(off, Base64.getUrlDecoder().decode(prefs.getString("off-public", null)), "ordinary", true)
                    }
                    val proof = kind != "ordinary"
                    val name = "prf-create-" + java.util.UUID.randomUUID()
                    val values = PrfMigrationFixture.request("AQ").getJSONObject("evalByCredential").getJSONObject("AQ")
                    val options = JSONObject().put("challenge", "AQIDBA").put("rp", JSONObject().put("id", rp).put("name", rp))
                        .put("user", JSONObject().put("id", "BAUG").put("name", name).put("displayName", name))
                        .put("pubKeyCredParams", JSONArray("""[{"type":"public-key","alg":-7}]"""))
                        .put("extensions", JSONObject().put("credProps", true).apply {
                            if (proof) put("prf", JSONObject().put("eval", values))
                        })
                    val request = CreatePublicKeyCredentialRequest(options.toString())
                    val pkg = if (kind == "unassociated") instrument.context.packageName else context.packageName
                    val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
                    val platform = android.service.credentials.CreateCredentialRequest(
                        android.service.credentials.CallingAppInfo(pkg, info), request.type, request.credentialData)
                    // The final request is authoritative in both directions.
                    val candidate = JSONObject(options.toString()).apply {
                        if (proof) getJSONObject("extensions").remove("prf") else getJSONObject("extensions").put("prf", JSONObject())
                    }
                    val intent = Intent(context, PasskeyCreateActivity::class.java)
                        .putExtra("android.service.credentials.extra.CREATE_CREDENTIAL_REQUEST", platform)
                        .putExtra(MonicaCredentialProviderService.EXTRA_REQUEST_JSON, candidate.toString())
                        .putExtra(MonicaCredentialProviderService.EXTRA_RP_ID, rp)
                        .putExtra(MonicaCredentialProviderService.EXTRA_USER_NAME, name)
                    ActivityScenario.launchActivityForResult<PasskeyCreateActivity>(intent).use { activity ->
                        compose.waitUntil(15000) { compose.onAllNodesWithTag("passkey-create-confirm").fetchSemanticsNodes().isNotEmpty() }
                        if (kind == "bitwarden") {
                            compose.onNodeWithTag("passkey-save-location").performScrollTo().performClick()
                            compose.onNodeWithTag("storage_picker_sources").performClick()
                            compose.onNodeWithText(fixture.prefix + "-Bitwarden").performClick()
                            compose.onNodeWithTag("transfer_confirm").performClick()
                        }
                        compose.onNodeWithTag("passkey-create-confirm").performClick()
                        compose.waitUntil(15000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
                        compose.onNode(hasSetTextAction()).performTextInput(password)
                        compose.onNodeWithText(context.getString(R.string.confirm)).performClick()
                        compose.waitUntil(30_000) { activity.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                        val result = activity.result
                        assertEquals(Activity.RESULT_OK, result.resultCode)
                        val data = requireNotNull(result.resultData)
                        if (kind == "unassociated") {
                            assertNotNull(PendingIntentHandler.retrieveCreateCredentialException(data))
                            assertTrue(runBlocking { dao.getAllPasskeysSync().none { it.userName == name } })
                        } else {
                            val response = PendingIntentHandler.retrieveCreateCredentialResponse(request.type, data) as CreatePublicKeyCredentialResponse
                            val json = JSONObject(response.registrationResponseJson)
                            val id = json.getString("id")
                            val row = runBlocking { dao.getAllPasskeysSync().single { it.credentialId == id } }
                            assertEquals(if (kind == "bitwarden") vault.bitwardenId else null, row.bitwardenVaultId)
                            assertEquals(name, row.userName)
                            assertTrue(PasskeyPrivateKeyStore.isProtectedReference(row.privateKeyAlias))
                            assertEquals(kind == "registered", PasskeyPrivateKeyStore.containsBlobs(row.privateKeyAlias))
                            val material = PasskeyPrivateKeyStore.resolve(context, row.privateKeyAlias)
                            assertEquals(kind == "registered", PasskeyBlobMaterial.unpack(material)?.blobs?.fields?.containsKey("hmacCredentials") == true)
                            val extensions = json.getJSONObject("clientExtensionResults")
                            assertTrue(extensions.has("credProps"))
                            assertEquals(proof, extensions.has("prf"))
                            if (kind == "off" || kind == "bitwarden") {
                                val unsupported = extensions.getJSONObject("prf")
                                assertEquals(setOf("enabled"), unsupported.keys().asSequence().toSet())
                                assertFalse(unsupported.getBoolean("enabled"))
                                if (kind == "off") check(prefs.edit().putString("off-id", id)
                                    .putString("off-public", json.getJSONObject("response").getString("publicKey")).commit())
                            } else if (proof) {
                                val prf = extensions.getJSONObject("prf")
                                assertTrue(prf.getBoolean("enabled"))
                                assertEquals(setOf("enabled", "results"), prf.keys().asSequence().toSet())
                                val results = prf.getJSONObject("results")
                                check(prefs.edit().putString("created-id", id)
                                    .putString("created-public", json.getJSONObject("response").getString("publicKey"))
                                    .putString("created-first", resultDigest(results, "first"))
                                    .putString("created-second", resultDigest(results, "second"))
                                    .putInt("created-pid", android.os.Process.myPid()).commit())
                            }
                        }
                    }
                }
                toggleNewPrf(false)
            } finally { runBlocking { fixture.close() } }
        }
    }

    @Test fun registeredPrfWorksAfterColdStartAndBothPortableTransfers() {
        ready()
        assertNotEquals(prefs.getInt("created-pid", -1), android.os.Process.myPid())
        val id = requireNotNull(prefs.getString("created-id", null))
        val pub = Base64.getUrlDecoder().decode(prefs.getString("created-public", null))
        assertFalse(runBlocking { AutofillPreferences(context).createPasskeysWithPrfEnabled.first() })
        withFixtureProxy {
            val fixture = TransferFixture()
            try { with(fixture) {
                fun assertRegistered(target: ImportDestination) {
                    val row = runBlocking { db.passkeyDao().getAllPasskeysSync().single { target.contains(it) && it.credentialId == id } }
                    assertCeremony(row, pub, "registered", true)
                }
                assertRegistered(ImportDestination.Local)
                val kdbx = runBlocking {
                    val wire = CredentialExchangeExporter(context).prepare(ImportDestination.Local, setOf("passkey")).json
                    val exported = CxfCredentialCodec.decode(wire)
                    val item = exported.items.single { i -> i.passkeys.any { it.credentialId == id } }
                    val onlyCreated = CxfCredentialCodec.Decoded(listOf(item.copy(passkeys = item.passkeys.filter { it.credentialId == id })), emptyMap())
                    keepass().also { assertEquals(1, importer.importExchange(onlyCreated, it).imported) }
                }
                takagi.ru.monica.utils.KeePassKdbxService.invalidateProcessCache(requireNotNull(kdbx.keepassId))
                assertRegistered(kdbx)
                val mdbx = runBlocking {
                    val file = model.prepareZipBackup(backupEncryptionPassword = password, source = ImportDestination.Local).getOrThrow().first
                    try {
                        mdbx().also { assertTrue(model.importZipBackup(android.net.Uri.fromFile(file), password, it).getOrThrow() >= 1) }
                    } finally { file.delete() }
                }
                assertRegistered(mdbx)
            } } finally { runBlocking { fixture.close() } }
        }
    }

    private fun assertCeremony(row: takagi.ru.monica.data.PasskeyEntry, publicBytes: ByteArray, kind: String, requestBlobs: Boolean) {
        val id = row.credentialId
        val challenge = CxfCredentialCodec.base64Url(ByteArray(32).also(SecureRandom()::nextBytes))
        val request = JSONObject().put("challenge", challenge).put("rpId", rp)
            .put("allowCredentials", JSONArray().put(JSONObject().put("type", "public-key").put("id", id)))
        if (requestBlobs) request.put("extensions", JSONObject().put("getCredBlob", true).put("largeBlob", JSONObject().put("read", true)).put("prf", PrfMigrationFixture.request(id)))
        val option = GetPublicKeyCredentialOption(request.toString())
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val platform = android.service.credentials.GetCredentialRequest(android.service.credentials.CallingAppInfo(context.packageName, info),
            listOf(android.credentials.CredentialOption.Builder(option.type, option.requestData, option.candidateQueryData).build()))
        val intent = Intent(context, PasskeyAuthActivity::class.java).putExtra("android.service.credentials.extra.GET_CREDENTIAL_REQUEST", platform)
            .putExtra(MonicaCredentialProviderService.EXTRA_REQUEST_JSON, request.toString())
            .putExtra(MonicaCredentialProviderService.EXTRA_CREDENTIAL_ID, id).putExtra(MonicaCredentialProviderService.EXTRA_RECORD_ID, row.id)
        ActivityScenario.launchActivityForResult<PasskeyAuthActivity>(intent).use { activity ->
            val label = context.getString(R.string.use_master_password)
            compose.waitUntil(15000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(label).performScrollTo().performClick()
            compose.waitUntil(15000) { compose.onAllNodes(hasSetTextAction() and isEnabled()).fetchSemanticsNodes().size == 1 }
            compose.onNode(hasSetTextAction()).performTextInput(password)
            compose.onNodeWithText(context.getString(R.string.confirm)).performClick()
            compose.waitUntil(30_000) { activity.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            val result = activity.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val response = PendingIntentHandler.retrieveGetCredentialResponse(result.resultData!!)
            val json = JSONObject((requireNotNull(response) { "Provider failed: $kind / $requestBlobs" }.credential as PublicKeyCredential).authenticationResponseJson)
            fun bytes(value: String) = Base64.getUrlDecoder().decode(value)
            val auth = json.getJSONObject("response")
            val client = bytes(auth.getString("clientDataJSON"))
            val data = bytes(auth.getString("authenticatorData"))
            assertEquals(id, json.getString("id"))
            assertEquals(challenge, JSONObject(String(client)).getString("challenge"))
            val sha = MessageDigest.getInstance("SHA-256")
            assertArrayEquals(sha.digest(rp.toByteArray()), data.copyOfRange(0, 32))
            assertEquals(5, data[32].toInt() and 5)
            val ml = PasskeyAlgorithms.mlDsaNames[row.publicKeyAlgorithm]
            val factory = if (ml == null) KeyFactory.getInstance("EC") else KeyFactory.getInstance(ml, PasskeyAlgorithms.provider)
            val pub = factory.generatePublic(X509EncodedKeySpec(publicBytes))
            val verifier = when {
                ml != null -> Signature.getInstance(ml, PasskeyAlgorithms.provider)
                row.publicKeyAlgorithm in listOf(-35, -51) -> Signature.getInstance("SHA384withECDSA")
                else -> Signature.getInstance("SHA256withECDSA")
            }
            if (kind == "advanced") {
                assertEquals(0x0d, data[32].toInt())
                assertArrayEquals(ByteArray(4), data.copyOfRange(33, 37))
            }
            assertTrue(verifier.run {
                initVerify(pub); update(data); update(sha.digest(client)); verify(bytes(auth.getString("signature")))
            })
            val out = json.getJSONObject("clientExtensionResults")
            if (kind == "registered" && requestBlobs) {
                val prf = out.getJSONObject("prf")
                assertFalse(prf.has("enabled"))
                for (name in listOf("first", "second"))
                    assertEquals(prefs.getString("created-" + name, null), resultDigest(prf.getJSONObject("results"), name))
                out.remove("prf")
            } else if (kind in setOf("prf", "combined") && requestBlobs) {
                PrfMigrationFixture.verifyResults(out.getJSONObject("prf"))
                out.remove("prf")
            } else assertFalse(out.has("prf"))
            if (kind in setOf("blob", "combined") && requestBlobs) {
                assertEquals(128, data[32].toInt() and 128)
                assertArrayEquals(byteArrayOf(0xa1.toByte(), 0x68) + "credBlob".toByteArray() + byteArrayOf(0x43, 0, -1, -2), data.copyOfRange(37, data.size))
                assertEquals("aGVsbG8", out.getJSONObject("largeBlob").getString("blob"))
            } else { assertEquals(37, data.size); assertEquals(0, data[32].toInt() and 128); assertEquals(0, out.length()) }
        }
    }
}
