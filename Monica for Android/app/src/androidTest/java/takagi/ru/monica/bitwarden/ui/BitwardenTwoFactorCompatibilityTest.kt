package takagi.ru.monica.bitwarden.ui

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import android.net.Uri
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.service.*

class BitwardenTwoFactorCompatibilityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val http = MockWebServer()
    private val server get() = http.url("/").toString()
    private val auth = BitwardenAuthService(context)

    @After fun closeServer() = http.shutdown()

    private fun enqueue(body: String, status: Int = 200) {
        http.enqueue(MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body))
    }

    private fun preLogin() = enqueue("""{"kdf":0,"kdfIterations":600000}""")

    private fun tokenForm(): Uri {
        val request = http.takeRequest()
        assertEquals("/identity/connect/token", request.path)
        return Uri.parse("https://example.invalid/?" + request.body.readUtf8())
    }

    private fun success(state: LoginResult.TwoFactorRequired, key: ByteArray) {
        val encrypted = BitwardenCrypto.encrypt(key, state.tempStretchedKey)
        enqueue("""{"access_token":"fixture-token","Key":"$encrypted"}""")
    }

    @Test fun providerFormatsPreserveSupportedAndUnsupportedMethodsWithoutInventingABypass() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        val cases = listOf(
            """{"TwoFactorProviders":[0,1,7]}""",
            """{"twoFactorProviders":["0","1","7"]}""",
            """{"TwoFactorProviders2":{"0":null,"1":{"Email":"f***@example.test"},"7":{}}}""",
            """{"twoFactorProviders2":{"0":null,"1":{},"7":{}}}""",
        )
        cases.forEach { assertEquals(listOf(0,1,7), BitwardenTwoFactorPolicy.providers(json.decodeFromString<TokenResponse>(it))) }
        assertEquals(listOf(0,1,99), BitwardenTwoFactorPolicy.providers(json.decodeFromString<TokenResponse>(
            """{"TwoFactorProviders":["0","0","bad","-1","5"],"TwoFactorProviders2":{"1":{},"99":{}}}""")))
        assertEquals(0, BitwardenTwoFactorPolicy.preferred(listOf(7,0,1)))
        assertEquals(3, BitwardenTwoFactorPolicy.preferred(listOf(7,3)))
        assertFalse(BitwardenTwoFactorPolicy.supportsCode(7))
        assertFalse(BitwardenTwoFactorPolicy.supportsCode(99))
    }

    @Test fun modernChallengeKeepsMasterKeyAndAllowsRetryThenDecryptsVaultKey() = runBlocking {
        val vaultKey = ByteArray(64) { (it + 1).toByte() }
        preLogin()
        enqueue("""{"error":"invalid_grant","TwoFactorProviders2":{"0":null,"1":{},"7":{}}}""", 400)
        val state = auth.login("fixture@example.test", "fixture-password", server).getOrThrow() as LoginResult.TwoFactorRequired
        try {
            assertEquals(listOf(0,1,7), state.providers)
            assertEquals("/identity/accounts/prelogin", http.takeRequest().path)
            assertEquals(state.passwordHash, tokenForm().getQueryParameter("password"))
            enqueue("""{"error":"invalid_grant","error_description":"Invalid two-step login code."}""", 400)
            assertTrue(auth.loginTwoFactor(state, "000000", 0, serverUrl = server).isFailure)
            assertTrue(state.tempMasterKey.any { it != 0.toByte() })
            assertTrue(auth.loginTwoFactor(state, "opaque", 7, serverUrl = server).isFailure)
            assertEquals(3, http.requestCount)
            val rejected = tokenForm()
            assertEquals("0", rejected.getQueryParameter("twoFactorProvider"))
            assertEquals("000000", rejected.getQueryParameter("twoFactorToken"))
            assertEquals(state.passwordHash, rejected.getQueryParameter("password"))
            success(state, vaultKey)
            val success = auth.loginTwoFactor(state, " 123 456\n", 0, serverUrl = server).getOrThrow() as LoginResult.Success
            assertArrayEquals(vaultKey.copyOfRange(0,32), success.symmetricKey.encKey)
            assertArrayEquals(vaultKey.copyOfRange(32,64), success.symmetricKey.macKey)
            success.symmetricKey.clear()
            assertEquals(4, http.requestCount)
            val accepted = tokenForm()
            assertEquals("0", accepted.getQueryParameter("twoFactorProvider"))
            assertEquals("123456", accepted.getQueryParameter("twoFactorToken"))
            assertEquals(state.passwordHash, accepted.getQueryParameter("password"))
        } finally { state.clear() }
    }

    @Test fun successfulHttpResponseWithModernMfaStillRequiresSecondFactor() = runBlocking {
        preLogin()
        enqueue("""{"TwoFactorProviders2":{"1":{}}}""")
        val result = auth.login("fixture@example.test", "fixture-password", server).getOrThrow()
        assertTrue(result is LoginResult.TwoFactorRequired)
        (result as LoginResult.TwoFactorRequired).clear()
    }

    @Test fun fallbackChallengeSupportsEmailRequestAndProviderOne() = runBlocking {
        preLogin()
        enqueue("""{"error":"invalid_grant","error_description":"invalid_username_or_password"}""", 400)
        enqueue("""{"error":"invalid_grant","twoFactorProviders2":{"1":{"Email":"f***@example.test"}}}""", 400)
        val state = auth.login("fixture@example.test", "fixture-password", server).getOrThrow() as LoginResult.TwoFactorRequired
        try {
            assertEquals(3, http.requestCount)
            assertEquals("/identity/accounts/prelogin", http.takeRequest().path)
            repeat(2) { assertEquals(state.passwordHash, tokenForm().getQueryParameter("password")) }
            enqueue("", 204)
            assertEquals(listOf(1),state.providers)
            auth.sendTwoFactorEmailLogin(state,server).getOrThrow()
            assertEquals(4, http.requestCount)
            val emailRequest = http.takeRequest()
            assertEquals("/api/two-factor/send-email-login", emailRequest.path)
            val payload = Json.decodeFromString<SendEmailLoginRequest>(emailRequest.body.readUtf8())
            assertEquals(state.email, payload.email)
            assertEquals(state.passwordHash, payload.masterPasswordHash)
            success(state, ByteArray(64) { 42 })
            val result = auth.loginTwoFactor(state,"123 456",1,serverUrl=server).getOrThrow() as LoginResult.Success
            val form = tokenForm()
            assertEquals("1", form.getQueryParameter("twoFactorProvider"))
            assertEquals("123456", form.getQueryParameter("twoFactorToken"))
            assertArrayEquals(ByteArray(32){42},result.symmetricKey.encKey)
            result.symmetricKey.clear()
        } finally { state.clear() }
    }
}
