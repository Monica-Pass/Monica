package takagi.ru.monica.passkey

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.data.ThemeMode
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.provider.PendingIntentHandler
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.security.*
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import java.util.UUID
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import takagi.ru.monica.data.PasskeyDao

@SdkSuppress(minSdkVersion = 34)
class PasskeyAuthProgressTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val password = "Synthetic-Passkey-Progress-333!"
    private fun fixture(block: suspend TransferFixture.() -> Unit) = runBlocking {
        check(android.os.Process.myUid() / 100000 > 0 &&
            InstrumentationRegistry.getArguments().getString("passkeyProgressFixture") == "true" &&
            ctx.packageName.endsWith(".localedebug"))
        check(SecureStorageStartup.prepareForEntry(ctx) is SecureStartupResult.Ready)
        val security = SecurityManager(ctx)
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        val f = TransferFixture()
        try { f.block() } finally { f.close() }
    }
    private fun request(row: PasskeyEntry, challenge: String): Intent {
        val json = JSONObject().put("rpId", row.rpId).put("challenge", challenge)
            .put("allowCredentials", JSONArray().put(JSONObject().put("type", "public-key")
                .put("id", requireNotNull(PasskeyCredentialIdCodec.toWebAuthnId(row.credentialId))))).toString()
        val option = GetPublicKeyCredentialOption(json)
        val signingInfo = requireNotNull(ctx.packageManager.getPackageInfo(ctx.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES).signingInfo)
        val platform = android.service.credentials.GetCredentialRequest(
            android.service.credentials.CallingAppInfo(ctx.packageName, signingInfo),
            listOf(android.credentials.CredentialOption.Builder(option.type, option.requestData, option.candidateQueryData).build()))
        return Intent(ctx, PasskeyAuthActivity::class.java)
            .putExtra("android.service.credentials.extra.GET_CREDENTIAL_REQUEST", platform)
            .putExtra(MonicaCredentialProviderService.EXTRA_REQUEST_JSON, json)
            .putExtra(MonicaCredentialProviderService.EXTRA_CREDENTIAL_ID, row.credentialId)
            .putExtra(MonicaCredentialProviderService.EXTRA_RECORD_ID, row.id)
    }
    private fun visible(m: SemanticsMatcher) {
        ui.waitUntil(12_000) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun button(res: Int) = ui.onNodeWithText(ctx.getString(res))
    private suspend fun TransferFixture.importRow(dest: ImportDestination): PasskeyEntry {
        assertEquals(0, importer.importExchange(decoded(), dest).failed)
        return importedKeys(dest).single()
    }

    @Test fun dismissingPasswordFallbackRestoresAllActions() = fixture {
        val row = importRow(ImportDestination.Local)
        ActivityScenario.launchActivityForResult<PasskeyAuthActivity>(request(row, "c3ludGhldGlj")).use {
            visible(hasText(ctx.getString(R.string.passkey_auth_confirm)))
            button(R.string.passkey_auth_confirm).performClick()
            visible(hasSetTextAction()) // no biometrics enrolled in the synthetic user
            ui.onNode(hasText(ctx.getString(R.string.cancel)) and hasAnyAncestor(isDialog())).performClick()
            button(R.string.passkey_auth_confirm).assertIsEnabled()
            button(R.string.use_master_password).assertIsEnabled()
            button(R.string.cancel).assertIsEnabled().performClick()
            assertNotNull(PendingIntentHandler.retrieveGetCredentialException(it.result.resultData))
        }
    }

    private fun assertLegibleProgress() {
        val button = ui.onNodeWithText(ctx.getString(R.string.passkey_signing_in))
        button.assertIsDisplayed().assertIsNotEnabled()
        val image = button.captureToImage().toPixelMap()
        val samples = buildList {
            for (y in image.height / 4 until image.height * 3 / 4)
                for (x in image.width / 8 until image.width * 7 / 8) add(image[x, y])
        }
        val background = samples.groupingBy { it }.eachCount().maxBy { it.value }.key.luminance()
        val readablePixels = samples.count {
            val ink = it.luminance()
            (maxOf(ink, background) + .05f) / (minOf(ink, background) + .05f) >= 4.5f
        }
        assertTrue("Visible high-contrast progress text/indicator required", readablePixels > 25)
    }

    @Test fun verifiedLocalAndMdbxSignAndPersistUsage() = runCeremony(false)
    @Test fun lockAfterVerificationDiscardsResultWithoutCountingUse() = runCeremony(true)

    private fun runCeremony(revoke: Boolean) = fixture {
        val dbField = db.javaClass.getDeclaredField("_passkeyDao").apply { isAccessible = true }
        for (dest in if (revoke) listOf(ImportDestination.Local) else listOf(ImportDestination.Local, mdbx())) {
            SettingsManager(ctx).updateThemeMode(if (dest == ImportDestination.Local) ThemeMode.LIGHT else ThemeMode.DARK)
            val row = importRow(dest)
            val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().toByteArray())
            val dao = db.passkeyDao()
            val gate = AtomicBoolean(false)
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val wrapped = Proxy.newProxyInstance(PasskeyDao::class.java.classLoader, arrayOf(PasskeyDao::class.java)) { _, method, args ->
                if (method.name == "getPasskeyByRecordId" && gate.compareAndSet(true, false)) {
                    check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
                    entered.countDown()
                    check(release.await(18, TimeUnit.SECONDS))
                }
                try { method.invoke(dao, *(args ?: emptyArray())) }
                catch (e: InvocationTargetException) { throw e.targetException }
            }
            dbField.set(db, wrapped)
            try {
                ActivityScenario.launchActivityForResult<PasskeyAuthActivity>(request(row, challenge)).use {
                    visible(hasText(ctx.getString(R.string.use_master_password)))
                    button(R.string.use_master_password).performClick()
                    visible(hasSetTextAction())
                    ui.onNode(hasSetTextAction()).performTextInput(password)
                    gate.set(true)
                    button(R.string.confirm).performClick()
                    assertTrue(entered.await(12, TimeUnit.SECONDS))
                    try {
                        assertLegibleProgress()
                        button(R.string.cancel).assertIsNotEnabled()
                        if (revoke) SessionManager.markLocked()
                    } finally { release.countDown() }
                    val started = SystemClock.elapsedRealtime()
                    if (revoke) {
                        val reply = it.result.resultData
                        assertNotNull(PendingIntentHandler.retrieveGetCredentialException(reply))
                        assertNull(PendingIntentHandler.retrieveGetCredentialResponse(reply))
                        assertEquals(row.useCount, dao.getPasskeyByRecordId(row.id)?.useCount)
                        return@use
                    }
                    val result = requireNotNull(PendingIntentHandler.retrieveGetCredentialResponse(it.result.resultData))
                    val elapsed = SystemClock.elapsedRealtime() - started
                    val wire = JSONObject((result.credential as PublicKeyCredential).authenticationResponseJson)
                    val reply = wire.getJSONObject("response")
                    val decoder = Base64.getUrlDecoder()
                    val client = decoder.decode(reply.getString("clientDataJSON"))
                    val auth = decoder.decode(reply.getString("authenticatorData"))
                    assertEquals(challenge, JSONObject(String(client)).getString("challenge"))
                    assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(rpId.toByteArray()), auth.copyOfRange(0, 32))
                    assertTrue(auth[32].toInt() and 5 == 5)
                    assertTrue(Signature.getInstance("SHA256withECDSA").run {
                        initVerify(pair.public); update(auth); update(MessageDigest.getInstance("SHA-256").digest(client))
                        verify(decoder.decode(reply.getString("signature")))
                    })
                    val saved = requireNotNull(dao.getPasskeyByRecordId(row.id))
                    val actual = passkeys.loadCredentialRequest(saved) { true }
                    assertEquals(row.useCount + 1, actual.useCount)
                    Log.i("PasskeyProgressTest", "store=${dest.kind} afterSelectedReadMs=$elapsed")
                }
            } finally { release.countDown(); dbField.set(db, dao) }
        }
    }
}
