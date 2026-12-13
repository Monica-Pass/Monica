package takagi.ru.monica.bitwarden

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.service.*

class BitwardenAccountMutationMetadataTest {
    private val binding = BitwardenAccountMutationBinding(1, "user", "synthetic@example.test", "environment", "revision", null, 1, 2, "stamp")
    private val kdf = BitwardenAccountMutationKdf(0, 600000)
    @Test fun preloginRequiresExactStoredSaltAndConsistentKdf() {
        val salt = "CaseSensitive-Salt"
        val response = buildJsonObject { put("salt", salt); put("kdfSettings", kdf.json()) }
        BitwardenAccountMutationMetadata.checkPrelogin(response, kdf, salt, binding.canonicalEmail)
        listOf(JsonObject(response - "salt"), JsonObject(response + ("salt" to JsonPrimitive(salt.lowercase()))),
            JsonObject(response + ("kdfIterations" to JsonPrimitive(600001))),
            JsonObject(response + ("kdfIterations" to JsonNull)),
            JsonObject(response + ("kdfMemory" to JsonPrimitive(32))),
            JsonObject(response + ("KdfSettings" to BitwardenAccountMutationKdf(1, 3, 32, 4).json()))).forEach {
            assertThrows(Exception::class.java) { BitwardenAccountMutationMetadata.checkPrelogin(it, kdf, salt, binding.canonicalEmail) }
        }
    }
    private fun profile(extra: Map<String, JsonElement> = emptyMap()) = JsonObject(mapOf(
        "id" to JsonPrimitive("user"), "email" to JsonPrimitive("synthetic@example.test"),
        "securityStamp" to JsonPrimitive("stamp"), "key" to JsonPrimitive("2.iv|cipher|mac"),
        "organizations" to JsonArray(emptyList()), "name" to JsonPrimitive("Synthetic")) + extra)
    @Test fun legacyRsaPairAcceptedOnlyWithConsistentAccountMetadata() {
        val key = takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey(ByteArray(32), ByteArray(32))
        val pair = buildJsonObject { put("wrappedPrivateKey", "2.synthetic"); put("publicKey", "synthetic") }
        val keys = buildJsonObject { put("publicKeyEncryptionKeyPair", pair); put("securityState", JsonNull) }
        fun read(k: JsonObject, privateKey: String = "2.synthetic") = BitwardenAccountMutationMetadata.snapshot(binding, kdf,
            profile(mapOf("accountKeys" to k, "privateKey" to JsonPrimitive(privateKey))), key)
        assertTrue(read(keys).legacyUserKey)
        assertThrows(Exception::class.java) { read(keys, "2.different") }
        for (member in listOf("securityState", "signatureKeyPair", "unknown")) {
            assertThrows(Exception::class.java) { read(JsonObject(keys + (member to buildJsonObject {}))) }
        }
    }

    @Test fun oldKdfMayBeReadButCannotBeNewlySelected() {
        for (old in listOf(BitwardenAccountMutationKdf(0, 100000), BitwardenAccountMutationKdf(1, 1, 8, 1))) {
            BitwardenAccountRules.validateKdf(old, false)
            assertThrows(Exception::class.java) { BitwardenAccountRules.validateKdf(old, true) }
        }
        BitwardenAccountRules.validateKdf(kdf, true)
        assertTrue(BitwardenAccountRules.validHint("a".repeat(50)))
        assertFalse(BitwardenAccountRules.validHint("a".repeat(51)))
    }

    @Test fun absentHintDiffersFromExplicitClear() {
        assertFalse(BitwardenAccountMutationMetadata.snapshot(binding, kdf, profile()).hintPresent)
        val explicit = BitwardenAccountMutationMetadata.snapshot(binding, kdf, profile(mapOf("masterPasswordHint" to JsonNull)))
        assertTrue(explicit.hintPresent); assertNull(explicit.hint)
    }
    @Test fun nonStringHintCannotBeInterpretedAsUserText() {
        listOf(JsonPrimitive(true), JsonPrimitive(1), JsonArray(emptyList())).forEach {
            assertTrue(runCatching { BitwardenAccountMutationMetadata.snapshot(binding, kdf,
                profile(mapOf("masterPasswordHint" to it))) }.isFailure)
        }
    }
    @Test fun duplicateCasingCannotReplaceAccountIdentity() {
        assertTrue(runCatching { BitwardenAccountMutationMetadata.snapshot(binding, kdf,
            profile(mapOf("Id" to JsonPrimitive("other")))) }.isFailure)
    }
    @Test fun foreignAccountStampAndEmailAreRejected() {
        listOf("id", "email", "securityStamp").forEach { field ->
            assertTrue(runCatching { BitwardenAccountMutationMetadata.snapshot(binding, kdf,
                profile(mapOf(field to JsonPrimitive("other")))) }.isFailure)
        }
    }
    @Test fun organizationAndUnknownKeysCannotBypassTheirPolicies() {
        listOf(mapOf("organizations" to JsonArray(listOf(buildJsonObject { put("id", "org") }))),
            mapOf("accountKeys" to buildJsonObject { put("unknown", true) }),
            mapOf("usesKeyConnector" to JsonPrimitive(true))).forEach {
            assertTrue(runCatching { BitwardenAccountMutationMetadata.snapshot(binding, kdf, profile(it)) }.isFailure)
        }
    }
    @Test fun alternateUnlockSaltIsNeverSilentlyReplacedByEmail() {
        val options = buildJsonObject {
            put("hasMasterPassword", true)
            put("masterPasswordUnlock", buildJsonObject { put("salt", "non-email-salt") })
        }
        assertTrue(runCatching { BitwardenAccountMutationMetadata.snapshot(binding, kdf,
            profile(mapOf("userDecryptionOptions" to options))) }.isFailure)
    }
}
