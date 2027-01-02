package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.security.ServerTransport
import android.app.Application
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.BitwardenAccountDevicesResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BitwardenAccountRegistrationTest {
    @org.junit.Before fun allowLoopbackHttp() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, true)
    }

    @org.junit.Before fun unlockMainSession() { takagi.ru.monica.security.SessionManager.markUnlocked() }
    @org.junit.After fun lockMainSession() { takagi.ru.monica.security.SessionManager.markLocked() }
    private val json = Json { ignoreUnknownKeys = true }
    private val email = "synthetic@example.test"
    private val password = "Synthetic registration 42! unique"
    private fun service() = BitwardenAccountService(RuntimeEnvironment.getApplication())

    @Test fun modernRegistrationVerifiesEmailAndSendsDecryptableFreshKeys() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("{\"emailVerificationToken\":null}"))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(204))
            val client = service()
            val ticket = client.startRegistration(server.url("/").toString(), email, "Synthetic", null).getOrThrow()
            assertFalse(ticket.readyForPassword)
            val verified = client.verifyRegistration(ticket, "synthetic-email-token").getOrThrow()
            assertTrue(verified.readyForPassword)
            client.finishRegistration(verified, password, password, "synthetic hint").getOrThrow()
            assertEquals("/identity/accounts/register/send-verification-email", server.takeRequest().path)
            val verification = server.takeRequest()
            assertEquals("/identity/accounts/register/verification-email-clicked", verification.path)
            assertEquals("synthetic-email-token", json.parseToJsonElement(verification.body.readUtf8()).jsonObject["emailVerificationToken"]!!.jsonPrimitive.content)
            assertEquals("/api/config", server.takeRequest().path)
            val registration = server.takeRequest()
            assertEquals("/identity/accounts/register/finish", registration.path)
            val raw = registration.body.readUtf8()
            assertFalse(raw.contains(password))
            val body = json.parseToJsonElement(raw).jsonObject
            val authentication = body["MasterPasswordAuthentication"]!!.jsonObject
            val unlock = body["MasterPasswordUnlock"]!!.jsonObject
            val master = BitwardenCrypto.deriveMasterKeyPbkdf2(password, email, 600_000)
            val stretched = BitwardenCrypto.stretchMasterKey(master)
            val userBytes = BitwardenCrypto.decrypt(unlock["masterKeyWrappedUserKey"]!!.jsonPrimitive.content, stretched)
            assertEquals(64, userBytes.size)
            assertEquals(BitwardenCrypto.deriveMasterPasswordHash(master, password), authentication["MasterPasswordAuthenticationHash"]!!.jsonPrimitive.content)
            val userKey = BitwardenCrypto.SymmetricCryptoKey(userBytes.copyOfRange(0, 32), userBytes.copyOfRange(32, 64))
            val asymmetric = body["userAsymmetricKeys"]!!.jsonObject
            val privateBytes = BitwardenCrypto.decrypt(asymmetric["encryptedPrivateKey"]!!.jsonPrimitive.content, userKey)
            val rsa = KeyFactory.getInstance("RSA")
            val privateKey = rsa.generatePrivate(PKCS8EncodedKeySpec(privateBytes))
            val publicKey = rsa.generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(asymmetric["publicKey"]!!.jsonPrimitive.content)))
            val challenge = "synthetic registration key consistency".toByteArray()
            val signature = Signature.getInstance("SHA256withRSA").apply { initSign(privateKey); update(challenge) }.sign()
            assertTrue(Signature.getInstance("SHA256withRSA").apply { initVerify(publicKey); update(challenge) }.verify(signature))
            master.fill(0); stretched.clear(); userBytes.fill(0); userKey.clear(); privateBytes.fill(0)
        }
    }

    @Test fun registrationDisabledErrorNeverFallsBackToLegacy() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403).setBody("{\"message\":\"Registration disabled\"}"))
            assertTrue(service().startRegistration(server.url("/").toString(), email, null, null).isFailure)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun vaultwardenSelectsSignedRegistrationByReleaseAndDoesNotRetryRejectedKeys() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("\"synthetic-token\""))
            server.enqueue(MockResponse().setBody("""{"version":"2026.6.0","server":{"name":"Vaultwarden"}}"""))
            server.enqueue(MockResponse().setBody("\"1.38.0\""))
            server.enqueue(MockResponse().setResponseCode(400))
            val client = service()
            val ticket = client.startRegistration(server.url("/").toString(), email, null, null).getOrThrow()
            assertTrue(ticket.readyForPassword)
            assertTrue(client.finishRegistration(ticket, password, password, null).isFailure)
            assertEquals("application/json", server.takeRequest().getHeader("Accept"))
            assertEquals("/api/config", server.takeRequest().path)
            assertEquals("/api/version", server.takeRequest().path)
            assertEquals(4, server.requestCount)
            val finish = server.takeRequest()
            assertEquals("/identity/accounts/register/finish", finish.path)
            val body = json.parseToJsonElement(finish.body.readUtf8()).jsonObject
            assertFalse(body.containsKey("userAsymmetricKeys"))
            val keys = body.getValue("accountKeys").jsonObject
            assertEquals(2, keys.getValue("securityState").jsonObject.getValue("securityVersion").jsonPrimitive.int)
            assertTrue(keys.containsKey("signatureKeyPair"))
            assertEquals("synthetic-token", body.getValue("emailVerificationToken").jsonPrimitive.content)
        }
    }

    @Test fun vaultwardenVersionCheckUsesStableNumericReleases() {
        listOf("1.37.5", "1.9.0", "1.38.0-rc1", "1.38", "not-a-release").forEach {
            assertFalse(it, BitwardenRegistrationKeys.supportsVaultwardenV2(it))
        }
        listOf("1.38.0", "1.38.10", "1.100.0", "2.0.0").forEach {
            assertTrue(it, BitwardenRegistrationKeys.supportsVaultwardenV2(it))
        }
    }

    @Test fun failedVaultwardenVersionCheckDoesNotPostAnAccountOrFollowConfigUrls() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"EmailVerificationToken":"synthetic-token"}"""))
            server.enqueue(MockResponse().setBody("""{"server":{"name":"Vaultwarden"},"environment":{"api":"https://invalid.example/"}}"""))
            server.enqueue(MockResponse().setResponseCode(503))
            val client = service()
            val ticket = client.startRegistration(server.url("/team/").toString(), email, null, null).getOrThrow()
            assertTrue(ticket.readyForPassword)
            assertTrue(client.finishRegistration(ticket, password, password, null).isFailure)
            assertEquals(3, server.requestCount)
            assertEquals("/team/identity/accounts/register/send-verification-email", server.takeRequest().path)
            for (path in listOf("/team/api/config", "/team/api/version")) {
                val probe = server.takeRequest()
                assertEquals(path, probe.path)
                assertEquals("GET", probe.method)
                assertNull(probe.getHeader("Authorization"))
                assertEquals(0L, probe.bodySize)
            }
        }
    }

    @Test fun ambiguousTokenAndNonStringValuesAreNotVerificationCredentials() = runBlocking {
        MockWebServer().use { server ->
            val client = service()
            for (response in listOf("123", "true", "[]", """{"emailVerificationToken":{},"EmailVerificationToken":"token"}""")) {
                server.enqueue(MockResponse().setBody(response))
                assertTrue(client.startRegistration(server.url("/").toString(), email, null, null).isFailure)
            }
            assertEquals(4, server.requestCount)
        }
    }

    @Test fun legacyFallbackRequiresMissingModernEndpoint() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(204))
            val client = service()
            val initialGeneration = takagi.ru.monica.security.SessionManager.lockGeneration.value
            fun <T> checkedPhase(phase: String, result: Result<T>): T {
                result.exceptionOrNull()?.let { failure ->
                    throw AssertionError(
                        "Registration $phase phase failed; requests=${server.requestCount}; " +
                            "unlocked=${takagi.ru.monica.security.SessionManager.isUnlocked.value}; " +
                            "sameGeneration=${initialGeneration == takagi.ru.monica.security.SessionManager.lockGeneration.value}",
                        failure,
                    )
                }
                return result.getOrThrow()
            }
            val ticket = checkedPhase("start", client.startRegistration(server.url("/").toString(), email, null, null))
            assertTrue(ticket.legacy)
            assertTrue(ticket.readyForPassword)
            checkedPhase("finish", client.finishRegistration(ticket, password, password, null))
            assertEquals("/identity/accounts/register/send-verification-email", server.takeRequest().path)
            val registration = server.takeRequest()
            assertEquals("/api/accounts/register", registration.path)
            val body = json.parseToJsonElement(registration.body.readUtf8()).jsonObject
            assertTrue(body.containsKey("masterPasswordHash"))
            assertTrue(body.containsKey("key"))
            assertTrue(body.containsKey("keys"))
            assertFalse(body.containsKey("MasterPasswordUnlock"))
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun unverifiedOrMismatchedRegistrationDoesNotSendAnAccountRequest() = runBlocking {
        MockWebServer().use { server ->
            val current = BitwardenRegistrationTicket(server.url("/").toString().trimEnd('/'), email, null, null)
            assertTrue(service().finishRegistration(current, password, password, null).isFailure)
            assertTrue(service().finishRegistration(current.copy(verifiedEmailToken = "synthetic-token"), password, "different", null).isFailure)
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun passwordHintUsesApiEndpointAndSendsNoCredentials() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            service().requestPasswordHint(server.url("/").toString(), email, null).getOrThrow()
            val request = server.takeRequest()
            assertEquals("/api/accounts/password-hint", request.path)
            assertEquals(setOf("email"), json.parseToJsonElement(request.body.readUtf8()).jsonObject.keys)
            assertNull(request.getHeader("Authorization"))
        }
    }

    @Test fun independentIdentityWebAndApiUseTheCapturedEnvironment() = runBlocking {
        MockWebServer().use { base -> MockWebServer().use { identity -> MockWebServer().use { api ->
            val environment = requireNotNull(takagi.ru.monica.bitwarden.api.BitwardenEnvironmentResolver.resolve(
                takagi.ru.monica.bitwarden.api.BitwardenEnvironmentDraft(
                    takagi.ru.monica.bitwarden.api.BitwardenEnvironmentPreset.CUSTOM,
                    base.url("/Base/").toString(), webUrl = "https://web.example.test/Team/",
                    identityUrl = identity.url("/Identity/").toString(), apiUrl = api.url("/Api/").toString(),
                    headers = listOf(takagi.ru.monica.bitwarden.api.BitwardenHeaderDraft("X-Proxy-Secret", " synthetic secret "))),
                java.util.UUID.randomUUID().toString()).value)
            identity.enqueue(MockResponse().setBody("{}"))
            identity.enqueue(MockResponse().setResponseCode(204))
            val client = service()
            val ticket = client.startRegistration(environment, email, null).getOrThrow()
            assertSame(environment, ticket.environment)
            assertTrue(client.verifyRegistration(ticket, base.url("/?token=invalid").toString()).isFailure)
            assertTrue(client.verifyRegistration(ticket, "https://web.example.test/Other/?token=invalid").isFailure)
            client.verifyRegistration(ticket, "https://web.example.test/Team/#/register?token=synthetic").getOrThrow()
            assertEquals(0, base.requestCount)
            assertEquals("/Identity/accounts/register/send-verification-email", identity.takeRequest().path)
            val verify = identity.takeRequest()
            assertEquals("/Identity/accounts/register/verification-email-clicked", verify.path)
            assertEquals("synthetic secret", verify.getHeader("X-Proxy-Secret"))
            assertNull(verify.getHeader("Authorization"))
            api.enqueue(MockResponse().setResponseCode(204))
            val hintEnvironment = requireNotNull(takagi.ru.monica.bitwarden.api.BitwardenEnvironmentResolver.resolve(
                takagi.ru.monica.bitwarden.api.BitwardenEnvironmentDraft(
                    takagi.ru.monica.bitwarden.api.BitwardenEnvironmentPreset.CUSTOM, base.url("/Base/").toString(),
                    apiUrl = api.url("/Api/").toString()), java.util.UUID.randomUUID().toString()).value)
            client.requestPasswordHint(hintEnvironment, email).getOrThrow()
            assertEquals("/Api/accounts/password-hint", api.takeRequest().path)
            client.retire(environment)
            assertTrue(client.verifyRegistration(ticket, "synthetic").isFailure)
            assertEquals(2, identity.requestCount)
        } } }
    }

    @Test fun mainLockAndRetiredEnvironmentPreventRegistrationReuse() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("{}"))
            val client = service()
            val ticket = client.startRegistration(server.url("/").toString(), email, null, null).getOrThrow()
            takagi.ru.monica.security.SessionManager.markLocked()
            takagi.ru.monica.security.SessionManager.markUnlocked()
            assertTrue(client.verifyRegistration(ticket, "synthetic-token").isFailure)
            assertEquals(1, server.requestCount)
            client.retireAll()
        }
    }

    @Test fun serverEchoIsNeverReturnedAsRegistrationError() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403).setBody("{\"message\":\"synthetic-proxy-secret\"}"))
            val failure = service().startRegistration(server.url("/").toString(), email, null, null).exceptionOrNull()
            assertNotNull(failure)
            assertFalse(failure.toString().contains("synthetic-proxy-secret"))
            assertNull(failure!!.cause)
        }
    }

    @Test fun deviceListDoesNotExposeEncryptedAccountKeyMaterial() {
        val response = json.decodeFromString<BitwardenAccountDevicesResponse>("""{"data":[{"id":"synthetic-device","name":"Synthetic Android","type":0,"isTrusted":true,"encryptedUserKey":"never expose","encryptedPublicKey":"never expose"}]}""")
        assertEquals("synthetic-device", response.data.single().id)
        assertTrue(response.data.single().isTrusted == true)
        val encoded = json.encodeToString(BitwardenAccountDevicesResponse.serializer(), response)
        assertFalse(encoded.contains("never expose"))
        assertFalse(encoded.contains("encryptedUserKey"))
    }
}
