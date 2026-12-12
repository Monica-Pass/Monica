package takagi.ru.monica.bitwarden

import java.io.File
import java.security.KeyPairGenerator
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.service.*

class BitwardenLoginRequestsTest {
    @get:Rule val server = MockWebServer()
    private var active = true
    private var time = 1_800_000_000_000L
    private val key = SymmetricCryptoKey(ByteArray(32) { 15 }, ByteArray(32) { 29 })
    private val words = listOf("src/main/res/raw", "app/src/main/res/raw")
        .map { File(it, "bitwarden_fingerprint_words.txt") }.first { it.exists() }.readLines()
    private val api by lazy {
        val raw = Retrofit.Builder().baseUrl(server.url("/api/"))
            .addConverterFactory(Json.asConverterFactory("application/json".toMediaType())).build()
            .create(BitwardenVaultApi::class.java)
        BitwardenAuthenticatedApi(raw, BitwardenAuthenticatedSession("test", { "test" }, { check(active) }) {
            error("Do not replay decisions")
        })
    }
    private fun client(account: Long = 7) = BitwardenLoginRequests(api, "Bearer test", account, 4L, 8L,
        "Test@example.invalid", "here", words, { active }, { time })
    private fun row(id: String = "one", device: String = "other", age: Long = 1000,
        publicKey: String = encoded, answered: Boolean = false) = buildJsonObject {
        put("Id", id); put("PublicKey", publicKey); put("RequestDeviceIdentifier", device)
        put("RequestDeviceType", "Browser"); put("RequestIpAddress", "192.0.2.1")
        put("CreationDate", Instant.ofEpochMilli(time - age).toString()); put("RequestApproved", false)
        put("Key", ""); put("MasterPasswordHash", JsonNull)
        if (answered) put("ResponseDate", Instant.ofEpochMilli(time).toString())
    }
    private fun enqueue(vararg rows: JsonObject) = server.enqueue(MockResponse().setBody(
        buildJsonObject { put("Data", JsonArray(rows.toList())) }.toString()))

    @Test fun loginFingerprintUsesLowercaseEmailAndPublicKey() = runBlocking {
        // Independent HMAC-SHA256 expansion over the SDK public test key and the normalized email.
        enqueue(row(publicKey = BitwardenAccountFingerprintTest.PUBLIC_KEY))
        assertEquals("contents-foam-immerse-volley-marsupial", client().pending().single().phrase)
    }

    @Test fun expiryDuringReviewBlocksBothDecisions() = runBlocking {
        val request = row()
        enqueue(request)
        val shown = client().pending().single()
        time = shown.expiresAt
        for (approve in listOf(false, true)) {
            enqueue(request)
            assertTrue(runCatching { client().answer(shown, approve, key) }.exceptionOrNull() is LoginRequestChanged)
        }
        assertEquals(3, server.requestCount)
    }

    @Test fun approvalOnlyRecipientCanOpenAndUsesRealDevice() = runBlocking {
        val client = client()
        enqueue(row()); enqueue(row()); server.enqueue(MockResponse().setResponseCode(204))
        val shown = client.pending().single()
        client.answer(shown, true, key)
        repeat(2) { assertEquals("/api/auth-requests/pending", server.takeRequest().path) }
        val put = server.takeRequest()
        assertEquals("PUT", put.method); assertEquals("/api/auth-requests/one", put.path)
        val body = Json.parseToJsonElement(put.body.readUtf8()).jsonObject
        assertEquals(setOf("key","requestApproved","deviceIdentifier"), body.keys)
        assertEquals("here", body.getValue("deviceIdentifier").jsonPrimitive.content)
        assertTrue(body.getValue("requestApproved").jsonPrimitive.boolean)
        val payload = body.getValue("key").jsonPrimitive.content
        assertTrue(payload.startsWith("4."))
        val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding")
        rsa.init(Cipher.DECRYPT_MODE, pair.private)
        assertArrayEquals(key.toEncoded(), rsa.doFinal(Base64.getDecoder().decode(payload.substring(2))))
    }

    @Test fun legacyListingAndDenialSendNoKey() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        enqueue(row(), row("old", age = 5000), row("done", "second", answered = true),
            row("self", "here"), row("expired", "third", 900_000), row("bad", "fourth", publicKey = "bad"))
        val shown = client().pending().single()
        assertEquals("one", shown.id)
        enqueue(row()); server.enqueue(MockResponse().setBody("{}"))
        client().answer(shown, false, key)
        server.takeRequest(); assertEquals("/api/auth-requests", server.takeRequest().path); server.takeRequest()
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("", body.getValue("key").jsonPrimitive.content)
        assertFalse(body.getValue("requestApproved").jsonPrimitive.boolean)
    }

    @Test fun changedRecipientSupersededClosedAndSwitchedAccountCannotWrite() = runBlocking {
        enqueue(row())
        val shown = client().pending().single()
        val changed = Base64.getEncoder().encodeToString(generator.generateKeyPair().public.encoded)
        enqueue(row(publicKey = changed)); enqueue(row(),row("new",age = 12))
        enqueue(row(),row("new",age = 15,answered = true)); enqueue(); enqueue(row())
        repeat(5) { i ->
            val error = runCatching { client(if (i == 4) 8 else 7).answer(shown, true, key) }.exceptionOrNull()
            assertTrue(error is LoginRequestChanged)
        }
        assertEquals(6,server.requestCount)
    }

    @Test fun duplicateIdAndLockedSessionDoNotAuthorize() = runBlocking {
        enqueue(row(),row(device = "other2"))
        assertTrue(runCatching { client().pending() }.isFailure)
        active = false
        assertTrue(runCatching { client().pending() }.isFailure)
        assertEquals(1,server.requestCount)
    }

    @Test fun writeRejectionNeverReplaysApproval() = runBlocking {
        enqueue(row()); enqueue(row()); server.enqueue(MockResponse().setResponseCode(401))
        val shown = client().pending().single()
        assertTrue(runCatching { client().answer(shown, true, key) }.exceptionOrNull() is LoginAnswerUnconfirmed)
        assertEquals(3, server.requestCount)
    }

    private companion object {
        val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = generator.generateKeyPair()
        val encoded = Base64.getEncoder().encodeToString(pair.public.encoded)
    }
}
