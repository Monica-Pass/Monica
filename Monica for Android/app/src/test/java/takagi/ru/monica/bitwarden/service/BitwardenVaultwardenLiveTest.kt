package takagi.ru.monica.bitwarden.service

import android.app.Application
import java.io.File
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.attachments.crypto.BitwardenAttachmentCrypto as Attachments
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto
import takagi.ru.monica.bitwarden.mapper.BitwardenSendMapper
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.SessionManager

/** Opt in only with the two isolated loopback servers described in the verification report. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BitwardenVaultwardenLiveTest {
    @Test fun vaultwarden1375() = roundTrip(39137, signed = false)
    @Test fun vaultwarden1380() = roundTrip(39138, signed = true)

    // Only UUIDs created by roundTrip are accepted. Never take a server URL or real account as input.
    @Test fun officialClientEditOnSignedAccount() = editAfterCli(39138, "MONICA_VW_SIGNED_ID", signed = true)
    @Test fun officialClientEditAfterServerUpgrade() = editAfterCli(39139, "MONICA_VW_UPGRADED_ID", signed = false)

    private fun editAfterCli(port: Int, variable: String, signed: Boolean) = runBlocking {
        val parameter = System.getenv(variable)
        assumeTrue(System.getenv("MONICA_VAULTWARDEN_TEST") == "1" && !parameter.isNullOrBlank())
        val fixture = UUID.fromString(parameter).toString()
        val context = RuntimeEnvironment.getApplication()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, true)
        SessionManager.markUnlocked()
        val manager = BitwardenApiManager()
        try {
            val login = BitwardenAuthService(context, manager).login("monica-local-$fixture@example.test",
                "Local test $fixture synthetic!", serverUrl = "http://127.0.0.1:$port/").getOrThrow() as LoginResult.Success
            try {
                val api = manager.getVaultApi(requireNotNull(login.environment))
                val authorization = "Bearer " + login.accessToken
                val snapshot = requireNotNull(api.syncSource(authorization).body()).use {
                    BitwardenDownloadSnapshot.decode(BitwardenWireJson.parseObject(it.string()))
                }
                check(snapshot.unreadable.isEmpty())
                val profile = snapshot.response.profile
                val key = login.symmetricKey
                check(key.isLegacy != signed)
                key.verifyAccount(profile)
                val cipher = snapshot.response.ciphers.single { it.type == 1 }
                BitwardenCipherKeyResolver.withCipherKey(cipher, key, "Synthetic") { item ->
                    val projected = BitwardenSealedCipher.project(cipher, item)
                    check(Crypto.decryptToString(requireNotNull(projected.login?.password), item) == fixture)
                    check(Crypto.decryptToString(requireNotNull(projected.notes), item) == "Official CLI edit")
                    val request = CipherUpdateRequest(type = 1, name = requireNotNull(projected.name),
                        login = projected.login, notes = Crypto.encryptString("Monica edit", item),
                        lastKnownRevisionDate = cipher.revisionDate, encryptedFor = profile.id)
                    val update = BitwardenCipherDocument.update(requireNotNull(cipher.sourceDocument), request, item)
                    val result = api.updateCipherSource(authorization, cipher.id, update)
                    result.errorBody()?.close()
                    check(result.isSuccessful) { "Edit HTTP " + result.code() }
                    requireNotNull(result.body()).close()
                }
            } finally { login.clearKeys() }
        } finally { manager.clearCache(); SessionManager.markLocked() }
    }

    private fun roundTrip(port: Int, signed: Boolean) = runBlocking {
        assumeTrue(System.getenv("MONICA_VAULTWARDEN_TEST") == "1")
        val context = RuntimeEnvironment.getApplication()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, true)
        SessionManager.markUnlocked()
        val registration = BitwardenAccountService(context)
        val manager = BitwardenApiManager()
        val auth = BitwardenAuthService(context, manager)
        val base = "http://127.0.0.1:$port/"
        val fixture = UUID.randomUUID().toString()
        val email = "monica-local-$fixture@example.test"
        val password = "Local test $fixture synthetic!"
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val privateBytes = pair.private.encoded
        val totp = "otpauth://totp/Monica:Local?secret=JBSWY3DPEHPK3PXP&issuer=Monica&digits=8&period=45"
        try {
            val ticket = registration.startRegistration(base, email, "Synthetic", null).getOrThrow()
            check(ticket.readyForPassword && !ticket.legacy)
            registration.finishRegistration(ticket, password, password, null).getOrThrow()
            repeat(2) { pass ->
                val login = auth.login(email, password, serverUrl = base).getOrThrow() as LoginResult.Success
                try {
                    val key = login.symmetricKey
                    assertEquals(!signed, key.isLegacy)
                    val api = manager.getVaultApi(requireNotNull(login.environment))
                    val authorization = "Bearer " + login.accessToken
                    val source = api.syncSource(authorization)
                    check(source.isSuccessful) { "Sync HTTP " + source.code() }
                    val snapshot = requireNotNull(source.body()).use {
                        BitwardenDownloadSnapshot.decode(BitwardenWireJson.parseObject(it.string()))
                    }
                    val profile = snapshot.response.profile
                    check(profile.email == email)
                    key.verifyAccount(profile)
                    assertTrue(snapshot.unreadable.isEmpty())
                    assertEquals(pass * 3, snapshot.cipherIds.size)
                    if (pass == 0) {
                        fun enc(value: String) = Crypto.encryptString(value, key)
                        val credential = CipherLoginFido2CredentialApiData(
                            credentialId = enc(fixture), keyType = enc("public-key"), keyAlgorithm = enc("ECDSA"),
                            keyCurve = enc("P-256"), keyValue = enc(Base64.getUrlEncoder().withoutPadding().encodeToString(privateBytes)),
                            rpId = enc("example.test"), rpName = enc("Synthetic"), counter = enc("42"),
                            userHandle = enc("dXNlcg"), userName = enc("Synthetic"), userDisplayName = enc("Local test"),
                            discoverable = enc("true"), creationDate = "2026-01-01T00:00:00Z")
                        val requests = listOf(
                            CipherCreateRequest(type = 1, name = enc("Local test"),
                                login = CipherLoginApiData(username = enc("Synthetic"), password = enc(fixture),
                                    totp = enc(totp), fido2Credentials = listOf(credential))),
                            CipherCreateRequest(type = 3, name = enc("Card"), card = CipherCardApiData(number = enc("4242424242424242"))),
                            CipherCreateRequest(type = 4, name = enc("Identity"), identity = CipherIdentityApiData(firstName = enc("Synthetic"))))
                        for (request in requests) {
                            val prepared = BitwardenCipherUploadProtocol.create(request, profile.id, key)
                            val wire = BitwardenSealedCipher.create(prepared, key)
                            val created = api.createCipherDocument(authorization, wire)
                            created.errorBody()?.close()
                            check(created.isSuccessful) { "Create type " + request.type + " HTTP " + created.code() }
                            val document = requireNotNull(created.body())
                            val cipher = BitwardenCipherDocument.decode(document)
                            if (signed) check(BitwardenCipherDocument.confirmsCreate(wire, document)) {
                                "Signed create response differs from type " + request.type
                            }
                            if (request.type == 1) BitwardenCipherKeyResolver.withCipherKey(cipher, key, "Synthetic") { item ->
                                upload(api, authorization, cipher.id, item, fixture)
                            }
                        }
                        val send = BitwardenSendMapper.buildCreateTextSendPayload(base, key, "Synthetic", fixture,
                            null, null, null, hideEmail = false, hiddenText = true,
                            deletionMillis = System.currentTimeMillis() + 86400000L, expirationMillis = null)
                        val result = api.createSend(authorization, send.request)
                        result.errorBody()?.close()
                        check(result.isSuccessful) { "Send HTTP " + result.code() }
                    } else {
                        assertEquals(setOf(1, 3, 4), snapshot.response.ciphers.map { it.type }.toSet())
                        for (cipher in snapshot.response.ciphers) {
                            assertEquals(signed, BitwardenSealedCipher.isSealed(cipher))
                            check(BitwardenCipherDocument.canProject(cipher)) { "Cannot project type " + cipher.type }
                            BitwardenCipherKeyResolver.withCipherKey(cipher, key, "Synthetic") { item ->
                                val projected = BitwardenSealedCipher.project(cipher, item)
                                fun dec(value: String?) = Crypto.decryptToString(requireNotNull(value), item)
                                when (cipher.type) {
                                    1 -> {
                                        check(dec(projected.name) == "Local test" && dec(projected.login?.password) == fixture)
                                        check(dec(projected.login?.totp) == totp)
                                        val credential = requireNotNull(projected.login?.fido2Credentials).single()
                                        check(dec(credential.counter) == "42" && dec(credential.credentialId) == fixture)
                                        check(Base64.getUrlDecoder().decode(dec(credential.keyValue)).contentEquals(privateBytes))
                                        download(api, authorization, cipher, item, fixture, base)
                                    }
                                    3 -> check(dec(projected.card?.number) == "4242424242424242")
                                    4 -> check(dec(projected.identity?.firstName) == "Synthetic")
                                }
                            }
                        }
                        val send = requireNotNull(snapshot.response.sends).single()
                        check(BitwardenSendMapper.mapApiToEntity(1L, base, send, key)?.textContent == fixture)
                    }
                } finally { login.clearKeys() }
            }
        } finally {
            privateBytes.fill(0)
            registration.retireAll()
            manager.clearCache()
            SessionManager.markLocked()
        }
    }

    private suspend fun upload(api: BitwardenVaultApi, auth: String, id: String, item: Crypto.SymmetricCryptoKey, marker: String) {
        val temp = File.createTempFile("vw-upload", ".enc")
        val (fileKey, wrapped) = Attachments.generateAndWrapAttachmentKey(item)
        try {
            Attachments.encryptFile(marker.byteInputStream(), temp, fileKey)
            val name = Attachments.encryptStringForAttachment("fixture.txt", item)
            val meta = api.createAttachmentUploadUrl(auth, id, AttachmentUploadRequest(wrapped, name, temp.length().toString()))
            check(meta.isSuccessful) { "Attachment allocation HTTP " + meta.code() }
            val body = requireNotNull(meta.body())
            check(body.fileUploadType == 0)
            val result = api.uploadAttachmentDirect(auth, id, requireNotNull(body.attachmentId),
                MultipartBody.Part.createFormData("key", wrapped),
                MultipartBody.Part.createFormData("data", "blob", temp.asRequestBody("application/octet-stream".toMediaType())))
            check(result.isSuccessful) { "Attachment upload HTTP " + result.code() }
        } finally { fileKey.clear(); temp.delete() }
    }

    private suspend fun download(api: BitwardenVaultApi, auth: String, cipher: CipherApiResponse,
                                 item: Crypto.SymmetricCryptoKey, marker: String, base: String) {
        val file = requireNotNull(cipher.attachments).single()
        val info = requireNotNull(api.getAttachmentDownload(auth, cipher.id, file.id).body())
        val url = info.url.toHttpUrl()
        check(url.scheme == "http" && url.host == "127.0.0.1" && url.port == base.toHttpUrl().port)
        val client = OkHttpClient.Builder().followRedirects(false).build()
        val temp = File.createTempFile("vw-download", ".enc")
        val fileKey = Attachments.unwrapAttachmentKey(info.key ?: file.key, item)
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { result ->
                check(result.isSuccessful)
                temp.outputStream().use { requireNotNull(result.body).byteStream().copyTo(it) }
            }
            Attachments.openDecrypted(temp, fileKey).use { check(it.readBytes().contentEquals(marker.toByteArray())) }
        } finally { fileKey.clear(); temp.delete(); client.connectionPool.evictAll() }
    }
}
