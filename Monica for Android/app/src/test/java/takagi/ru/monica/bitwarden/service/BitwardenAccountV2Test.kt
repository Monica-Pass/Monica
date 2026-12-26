package takagi.ru.monica.bitwarden.service

import java.util.Base64
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenAccountV2Test {
    private val fixture = Json.parseToJsonElement(requireNotNull(javaClass.getResource("/bitwarden-modern/account-v2.json")).readText()).jsonObject
    private fun vector(name: String) = fixture.getValue(name).jsonPrimitive.content
    private fun user() = BitwardenKeyCodec.decode(Base64.getDecoder().decode(vector("decrypted_user_key")))
    private val account = "77777777-1111-2222-3333-444444444444"
    private fun rejected(block: () -> Unit) { assertThrows(Exception::class.java, block) }
    private fun changed(value: String) = value.dropLast(9) + (if (value[value.length - 9] == 'A') 'B' else 'A') + value.takeLast(8)
    private fun profile(signature: String = vector("signed_public_key"), state: String = vector("security_state"),
                        signing: String = vector("signing_key"), version: Int = 2) = ProfileResponse(id = account, accountKeys = buildJsonObject {
        putJsonObject("PublicKeyEncryptionKeyPair") {
            put("WrappedPrivateKey", vector("private_key")); put("SignedPublicKey", signature)
        }
        putJsonObject("SignatureKeyPair") { put("WrappedSigningKey", signing) }
        putJsonObject("SecurityState") { put("SecurityVersion", version); put("SecurityState", state) }
    })

    @Test fun officialSignedAccountAndColdKeyRestore() {
        val key = user()
        key.verifyAccount(profile())
        assertEquals(account, key.verifiedAccountId)
        val stored = BitwardenKeyCodec.storageEncryptionBase64(key)
        val restored = BitwardenKeyCodec.fromStorageBase64(stored, "")
        assertNull(restored.verifiedAccountId)
        assertEquals(vector("private_key"), BitwardenAccountKeys.verify(profile(), restored))
        key.clear()
        assertNull(key.verifiedAccountId)
    }

    @Test fun rejectTamperedSignaturesMixedKeysAndVersionDowngrade() {
        val key = user()
        key.verifyAccount(profile())
        rejected { key.verifyAccount(profile()) { error("Session was locked during verification") } }
        assertNull(key.verifiedAccountId)
        listOf(profile(signature = changed(vector("signed_public_key"))), profile(state = changed(vector("security_state"))),
            profile(signing = changed(vector("signing_key"))), profile(version = 1), profile(version = 3),
            profile(signature = vector("security_state")), profile(state = vector("signed_public_key")),
            profile().copy(privateKey = "2.invalid"), profile().copy(accountKeys = null)).forEach { bad ->
            key.verifyAccount(profile())
            rejected { key.verifyAccount(bad) }
            assertNull(key.verifiedAccountId)
        }
        rejected { user().apply { encKey[0]++ }.verifyAccount(profile()) }
        rejected { Crypto.SymmetricCryptoKey(ByteArray(32), ByteArray(32)).verifyAccount(profile()) }
    }

    @Test fun officialRegistrationUnlockAndConflictingMetadata() {
        val email = "synthetic@example.test"
        val password = "Synthetic long Password 42!"
        val env = requireNotNull(BitwardenEnvironmentResolver.resolve(BitwardenEnvironmentDraft(BitwardenEnvironmentPreset.EU),
            UUID.randomUUID().toString()).value)
        val ticket = BitwardenRegistrationTicket(env.base.toString(), email, null, null, verifiedEmailToken = "test", environment = env)
        val request = BitwardenRegistrationKeys.request(ticket, password, null)
        assertFalse(request.toString().contains(password))
        val keys = request.getValue("accountKeys").jsonObject
        val metadata = request.getValue("masterPasswordUnlock").jsonObject
        val master = Crypto.deriveMasterKeyArgon2(password, email, 6, 32, 4)
        val stretched = Crypto.stretchMasterKey(master)
        val wrapper = metadata.getValue("masterKeyWrappedUserKey")
        val unlock = JsonObject(metadata - "masterKeyWrappedUserKey" + ("masterKeyEncryptedUserKey" to wrapper))
        fun token(data: JsonObject) = Json.decodeFromJsonElement<TokenResponse>(buildJsonObject {
            putJsonObject("UserDecryptionOptions") { put("MasterPasswordUnlock", data) }
            put("AccountKeys", keys)
        })
        fun open(body: TokenResponse) = BitwardenAccountKeys.unlock(body, stretched, email, 1, 6, 32, 4)
        val key = open(token(unlock))
        assertEquals(BitwardenCose.XAES, key.algorithm)
        key.verifyAccount(ProfileResponse(id = account, accountKeys = keys))
        // Only synthetic, encrypted wire output for the independent verifier.
        System.getProperty("monica.account.v2.output")?.let { path ->
            val login = CipherCreateRequest(type = 1, encryptedFor = account,
                name = Crypto.encryptString("Synthetic account", key),
                login = CipherLoginApiData(password = Crypto.encryptString("Synthetic login", key)))
            java.io.File(path).writeText(buildJsonObject {
                put("registration", request)
                put("cipher", BitwardenSealedCipher.create(login, key))
            }.toString())
        }
        assertEquals(key, open(token(unlock).copy(key = wrapper.jsonPrimitive.content)))
        rejected { open(token(unlock).copy(key = "2.conflict")) }
        rejected { open(token(unlock).copy(kdfMemory = 64)) }
        rejected { open(token(JsonObject(unlock + ("salt" to JsonPrimitive("other@example.test"))))) }
        rejected { open(token(JsonObject(unlock + ("containedKeyId" to JsonPrimitive("00".repeat(16)))))) }
        rejected { open(token(JsonObject(unlock - "masterKeyEncryptedUserKey")).copy(key = wrapper.jsonPrimitive.content)) }
        rejected { open(token(JsonObject(unlock + ("Salt" to JsonPrimitive(email))))) }
        rejected { open(token(unlock).copy(accountKeys = profile().accountKeys)) }
        key.clear(); stretched.clear(); master.fill(0)
    }

    @Test fun vaultwardenSealedTotpCanOmitOnlyTheWrappingKeyHint() {
        val key = user()
        try {
            key.verifyAccount(profile())
            val request = CipherCreateRequest(type = 1, name = Crypto.encryptString("Example", key), encryptedFor = account,
                login = CipherLoginApiData(totp = Crypto.encryptString("JBSWY3DPEHPK3PXP", key)))
            val wire = BitwardenSealedCipher.create(request, key)
            val reply = buildJsonObject {
                (wire - "encryptedFor" - "encryptedByKeyId").forEach { (name, value) -> put(name, value) }
                put("id", "server-id")
                put("revisionDate", "2026-12-26T00:00:00Z")
                put("name", JsonNull)
                put("login", JsonNull)
                put("bankAccount", JsonNull)
                put("driversLicense", JsonNull)
                put("passport", JsonNull)
                putJsonArray("collectionIds") {}
                putJsonObject("permissions") { put("delete", true); put("restore", true) }
            }
            assertTrue(BitwardenCipherDocument.canProject(BitwardenCipherDocument.decode(reply)))
            assertTrue(BitwardenCipherDocument.confirmsCreate(wire, reply))
            val saved = BitwardenCreateReceipts.fingerprint(account, wire)
            val hint = BitwardenCipherKeyResolver.legacyWrappingKeyId(key)
            assertNotEquals(saved, BitwardenCreateReceipts.fingerprint(account, reply))
            assertEquals(saved, BitwardenCreateReceipts.fingerprint(account, reply, hint))
            assertNotEquals(saved, BitwardenCreateReceipts.fingerprint(account, reply, "different"))
            for (field in listOf("encryptedByKeyId", "key", "data", "encryptedFor")) {
                val different = JsonObject(reply + (field to JsonPrimitive("other")))
                assertFalse(field, BitwardenCipherDocument.confirmsCreate(wire, different))
            }
        } finally { key.clear() }
    }

    @Test fun sealedPersonalCreatesRequireVerifiedAccountAndHaveIndependentKeys() {
        val key = user()
        fun enc(text: String) = Crypto.encryptString(text, key)
        val login = CipherCreateRequest(type = 1, name = enc("Synthetic"), encryptedFor = account,
            login = CipherLoginApiData(username = enc("alice"), password = enc("secret")))
        rejected { BitwardenSealedCipher.create(login, key) }
        key.verifyAccount(profile())
        rejected { BitwardenSealedCipher.create(login.copy(encryptedFor = UUID.randomUUID().toString()), key) }
        val ids = mutableSetOf<String>()
        val entries = listOf(login, login, login.copy(type = 2, login = null, secureNote = CipherSecureNoteApiData(type = 0)),
            login.copy(type = 3, login = null, card = CipherCardApiData(number = enc("1234"))),
            login.copy(type = 4, login = null, identity = CipherIdentityApiData(firstName = enc("Alice"))),
            login.copy(type = 5, login = null, sshKey = CipherSshKeyApiData(enc("private"), enc("public"), enc("fingerprint"))))
        for (request in entries) {
            val wire = BitwardenSealedCipher.create(request, key)
            assertFalse("login" in wire || "name" in wire || "fields" in wire)
            val echo = JsonObject(wire + ("id" to JsonPrimitive("server-id")))
            assertTrue(BitwardenCipherDocument.confirmsCreate(wire, echo))
            val cipher = BitwardenCipherDocument.decode(echo)
            val item = BitwardenCipherKeyResolver.resolveCipherKey(cipher, key, "test")
            assertTrue(ids.add(Base64.getEncoder().encodeToString(item.keyId)))
            val projected = BitwardenCipherDocument.project(cipher, item)
            assertEquals("Synthetic", Crypto.decryptToString(requireNotNull(projected.name), item))
            if (request.type == 1) assertEquals("secret", Crypto.decryptToString(requireNotNull(projected.login?.password), item))
            rejected { BitwardenCipherDocument.project(cipher, key) }
            item.clear()
        }
        key.clear()
    }

    @Test fun standalonePasskeySealsWireDateAndRoundTripsCredential() {
        val key = user()
        key.verifyAccount(profile())
        fun enc(text: String) = Crypto.encryptString(text, key)
        val date = "2026-12-01T00:01:02.123Z"
        val fido = CipherLoginFido2CredentialApiData(credentialId = enc("synthetic-id"), keyType = enc("public-key"),
            keyAlgorithm = enc("ECDSA"), keyCurve = enc("P-256"), keyValue = enc("synthetic-key"),
            rpId = enc("test.example"), counter = enc("42"), discoverable = enc("true"), creationDate = date)
        fun seal(value: String) = BitwardenSealedCipher.create(CipherCreateRequest(type = 1,
            name = enc("Synthetic"), encryptedFor = account,
            login = CipherLoginApiData(fido2Credentials = listOf(fido.copy(creationDate = value)))), key)
        rejected { seal("invalid") }
        val wire = seal(date)
        assertFalse(wire.toString().contains(date))
        val cipher = BitwardenCipherDocument.decode(JsonObject(wire + ("id" to JsonPrimitive("server-id"))))
        val item = BitwardenCipherKeyResolver.resolveCipherKey(cipher, key, "test")
        try {
            val credential = requireNotNull(BitwardenCipherDocument.project(cipher, item).login?.fido2Credentials).single()
            assertEquals(date, Crypto.decryptToString(requireNotNull(credential.creationDate), item))
            assertEquals("synthetic-key", Crypto.decryptToString(requireNotNull(credential.keyValue), item))
            assertEquals("42", Crypto.decryptToString(requireNotNull(credential.counter), item))
        } finally { item.clear(); key.clear() }
    }

    @Test fun legacyLoginAndCreateStillUseExistingWireFormat() {
        val user = Crypto.SymmetricCryptoKey(ByteArray(32) { 1 }, ByteArray(32) { 2 })
        val master = Crypto.stretchMasterKey(ByteArray(32) { 3 })
        val body = TokenResponse(key = Crypto.wrapSymmetricKey(user, master))
        assertEquals(user, BitwardenAccountKeys.unlock(body, master, "a@example.test", 0, 600000, null, null))
        val options = buildJsonObject {
            putJsonObject("masterPasswordUnlock") {
                put("masterKeyEncryptedUserKey", body.key)
                put("salt", "a@example.test")
                put("containedKeyId", BitwardenCipherKeyResolver.legacyWrappingKeyId(user))
                putJsonObject("kdf") { put("kdfType", 0); put("iterations", 600000) }
            }
        }
        assertEquals(user, BitwardenAccountKeys.unlock(body.copy(userDecryptionOptions = options),
            master, "a@example.test", 0, 600000, null, null))
        user.verifyAccount(ProfileResponse(id = account))
        val request = CipherCreateRequest(type = 1, name = Crypto.encryptString("old", user), encryptedFor = account)
        val wire = BitwardenSealedCipher.create(request, user)
        assertEquals(request.name, wire.getValue("name").jsonPrimitive.content)
        assertFalse("data" in wire || "key" in wire)
    }
}
