package takagi.ru.monica.credentialexchange

import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.service.CipherUploadProcessor
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.passkey.PasskeyCredentialIdCodec

/** Real upload queue, Room, Retrofit and cryptography; no user account or production server. */
class PasskeyCipherCreateInstrumentedTest {
    private suspend fun scenario(notes: String, unnamed: Boolean = false, retry: Boolean = false,
        backupEligible: Boolean = true, algorithm: Int = -7) {
        val f = TransferFixture()
        try {
            val destination = f.bitwarden(unlocked = false)
            val vault = f.db.bitwardenVaultDao().getVaultById(destination.databaseId)!!
            val pair = if (algorithm == -7) f.pair else takagi.ru.monica.passkey.PasskeyAlgorithms.generate(algorithm)
            val entry = PasskeyEntry(credentialId = f.credentialId, rpId = f.rpId, rpName = f.prefix,
                userId = f.userHandle, userName = if (unnamed) "" else "Alice", userDisplayName = "",
                publicKeyAlgorithm = algorithm, publicKey = Base64.getEncoder().encodeToString(pair.public.encoded),
                privateKeyAlias = Base64.getEncoder().encodeToString(pair.private.encoded),
                notes = notes, bitwardenVaultId = vault.id, syncStatus = "PENDING",
                backupEligible = backupEligible, passkeyMode = PasskeyEntry.MODE_BW_COMPAT)
            f.db.passkeyDao().insert(entry)
            val original = f.db.passkeyDao().getByBitwardenVaultId(vault.id).single()
            val posts = AtomicInteger()
            val rejectedFields = mutableListOf<String>()
            f.server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.method == "POST" && request.path == "/ciphers") {
                        val attempt = posts.incrementAndGet()
                        // Clone the buffer so the regular fake server can consume the same request.
                        val sent = JSONObject(request.body.clone().readUtf8())
                        fun invalid(obj: JSONObject, field: String): Boolean = !obj.isNull(field) &&
                            runCatching { BitwardenCrypto.decryptToString(obj.getString(field), f.vaultKey) }.isFailure
                        val login = sent.getJSONObject("login")
                        val bad = when {
                            invalid(sent, "notes") -> "Notes"
                            invalid(login, "username") -> "Login.Username"
                            else -> null
                        }
                        // Match the official service's reported model validation, not a permissive echo server.
                        if (bad != null || retry && attempt == 1) {
                            val field = bad ?: "Notes"
                            rejectedFields += field
                            return MockResponse().setResponseCode(400).setBody(JSONObject()
                                .put("message", "The model state is invalid.")
                                .put("validationErrors", JSONObject().put(field,
                                    org.json.JSONArray().put("$field is not a valid encrypted string."))).toString())
                        }
                    }
                    return f.remote.dispatch(request)
                }
            }
            val processor = CipherUploadProcessor(f.context)
            suspend fun upload() = processor.uploadPendingPasskeys(vault, f.accessToken, f.vaultKey)
            if (retry) {
                val failure = upload()
                assertEquals(1, failure.failed)
                assertEquals(0, f.remote.created.size)
                val failed = f.db.passkeyDao().getPasskeyByRecordId(original.id)!!
                assertEquals(original.copy(syncStatus = "FAILED"), failed)
                assertEquals(listOf(original.id), f.db.passkeyDao().getLocalEntriesPendingUpload(vault.id).map { it.id })
            }
            val result = upload()
            if (!backupEligible || algorithm == -48) {
                assertEquals(1, result.failed)
                assertEquals(0, result.uploaded)
                assertEquals(0, posts.get())
                assertEquals(original.copy(syncStatus = "FAILED"), f.db.passkeyDao().getPasskeyByRecordId(original.id))
                return
            }
            assertEquals("Rejected encrypted fields: $rejectedFields", 0, result.failed)
            assertEquals(1, result.uploaded)
            val created = f.remote.created.single()
            val local = f.db.passkeyDao().getPasskeyByRecordId(original.id)!!
            assertEquals(original.copy(syncStatus = "SYNCED", bitwardenCipherId = created.getString("id")), local)
            assertEquals(vault.userId, created.getString("encryptedFor"))
            if (notes.isEmpty()) assertTrue(created.isNull("notes"))
            else assertEquals(notes, BitwardenCrypto.decryptToString(created.getString("notes"), f.vaultKey))
            val login = created.getJSONObject("login")
            if (unnamed) assertTrue(login.isNull("username"))
            else assertEquals(original.userName, BitwardenCrypto.decryptToString(login.getString("username"), f.vaultKey))
            val key = login.getJSONArray("fido2Credentials").getJSONObject(0)
            fun plain(field: String) = BitwardenCrypto.decryptToString(key.getString(field), f.vaultKey)
            assertEquals(PasskeyCredentialIdCodec.normalize(original.credentialId), PasskeyCredentialIdCodec.normalize(plain("credentialId")))
            assertEquals(original.userId, plain("userHandle"))
            assertEquals(original.rpId, plain("rpId"))
            assertEquals("0", plain("counter"))
            assertEquals("public-key", plain("keyType"))
            assertEquals("ECDSA", plain("keyAlgorithm"))
            assertEquals(if (algorithm == -35) "P-384" else "P-256", plain("keyCurve"))
            assertEquals("true", plain("discoverable"))
            assertEquals(java.time.Instant.ofEpochMilli(original.createdAt), java.time.Instant.parse(key.getString("creationDate")))
            if (algorithm == -7) f.assertKeySigns(plain("keyValue"))
            else assertArrayEquals(pair.private.encoded, Base64.getDecoder().decode(plain("keyValue")))
            assertEquals(0, upload().total)
            assertEquals(if (retry) 2 else 1, posts.get())
            assertEquals(1, f.remote.created.size)
        } finally { f.close() }
    }

    @Test fun emptyNotesUploadWithoutInventingRemark(): Unit = runBlocking { scenario("") }
    @Test fun whitespaceNotesAreEncryptedAndPreserved(): Unit = runBlocking { scenario(" \t\r\n ") }
    @Test fun unicodeNotesRoundTrip(): Unit = runBlocking { scenario("  \u5907\u6ce8 \uD83D\uDD11\nZa\u017c\u00f3\u0142\u0107  ") }
    @Test fun absentUsernameDoesNotSendEmptyCipherString(): Unit = runBlocking { scenario("A note", unnamed = true) }
    @Test fun rejectedCreateRetainsKeyAndRetriesOnce(): Unit = runBlocking { scenario("", retry = true) }
    @Test fun backupIneligibleKeyRemainsLocal(): Unit = runBlocking { scenario("", backupEligible = false) }
    @Test fun p384UsesNativeCurve(): Unit = runBlocking { scenario("", algorithm = -35) }
    @Test fun mlDsaIsNeverUploadedAsEcdsa(): Unit = runBlocking { scenario("", algorithm = -48) }
}
