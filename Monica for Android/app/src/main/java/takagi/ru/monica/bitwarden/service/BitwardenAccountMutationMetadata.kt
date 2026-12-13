package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.crypto.BitwardenAccountKeys
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Missing, null and a value of the wrong JSON type are intentionally different. */
internal object BitwardenAccountMutationMetadata {
    fun field(document: JsonObject, name: String): JsonElement? {
        val alternate = name.replaceFirstChar { it.uppercaseChar() }
        check(!document.containsKey(name) || !document.containsKey(alternate) || document[name] == document[alternate])
        return document[name] ?: document[alternate]
    }

    fun string(document: JsonObject, name: String): String? {
        val value = field(document, name) ?: return null
        if (value == JsonNull) return null
        require(value is JsonPrimitive && value.isString)
        return value.content
    }

    private fun number(document: JsonObject, name: String): Int? {
        val value = field(document, name) ?: return null
        if (value == JsonNull) return null
        require(value is JsonPrimitive && !value.isString)
        return value.int
    }

    private fun readKdf(document: JsonObject) = BitwardenAccountMutationKdf(
        requireNotNull(number(document, "kdfType")), requireNotNull(number(document, "iterations")),
        number(document, "memory"), number(document, "parallelism"))

    fun checkPrelogin(document: JsonObject, kdf: BitwardenAccountMutationKdf, salt: String, email: String) {
        require((string(document, "salt") ?: email) == salt && salt.isNotBlank() && salt.length <= 256)
        val nested = field(document, "kdfSettings")?.takeUnless { it == JsonNull }
        if (nested != null) require(readKdf(nested.jsonObject) == kdf)
        fun matches(name: String, expected: Int?) {
            if (nested != null && field(document, name) == null) return
            require(number(document, name) == expected)
        }
        matches("kdf", kdf.type)
        matches("kdfIterations", kdf.iterations)
        matches("kdfMemory", kdf.memoryMiB)
        matches("kdfParallelism", kdf.parallelism)
    }

    fun snapshot(binding: BitwardenAccountMutationBinding, kdf: BitwardenAccountMutationKdf,
        profile: JsonObject, sessionKey: SymmetricCryptoKey? = null,
        salt: String = binding.canonicalEmail): BitwardenAccountMutationSnapshot {
        require(string(profile, "id") == binding.userId &&
            string(profile, "email")?.trim()?.lowercase(java.util.Locale.ROOT) == binding.canonicalEmail &&
            string(profile, "securityStamp") == binding.securityStamp && !binding.securityStamp.isNullOrBlank())
        val organizations = field(profile, "organizations")
        require(organizations is JsonArray && organizations.isEmpty()) { "Organization account management is unsupported" }
        field(profile, "organizationsNew")?.takeUnless { it == JsonNull }?.let { require(it.jsonArray.isEmpty()) }
        val keys = field(profile, "accountKeys")?.takeUnless { it == JsonNull }?.jsonObject
        val keyId = if (sessionKey != null && BitwardenAccountKeys.requiresSignedState(sessionKey)) {
            require(keys != null && sessionKey.verifiedAccountId == binding.userId)
            sessionKey.keyId.joinToString("") { "%02x".format(it) }
        } else {
            require(sessionKey?.isLegacy != false && salt == binding.canonicalEmail)
            if (keys != null) {
                require(sessionKey?.isLegacy == true)
                BitwardenAccountKeys.requireLegacyKeys(keys, string(profile, "privateKey"))
            }
            null
        }
        require(field(profile, "usesKeyConnector") in listOf(null, JsonNull, JsonPrimitive(false)))
        val wrapped = requireNotNull(string(profile, "key"))
        val options = field(profile, "userDecryptionOptions")
        if (options != null && options != JsonNull) {
            require(options is JsonObject && field(options, "hasMasterPassword") == JsonPrimitive(true))
            val unlock = field(options, "masterPasswordUnlock")
            if (unlock != null && unlock != JsonNull) {
                require(unlock is JsonObject && string(unlock, "salt") == salt)
                val wrappers = listOfNotNull(string(unlock, "masterKeyEncryptedUserKey"), string(unlock, "masterKeyWrappedUserKey"))
                require(wrappers.isNotEmpty() && wrappers.all { it == wrapped })
                string(unlock, "containedKeyId")?.let { require(it.equals(keyId, ignoreCase = true)) }
                val metadata = field(unlock, "kdf") as? JsonObject ?: error("Missing KDF metadata")
                require(readKdf(metadata) == kdf)
            }
        }
        val hintPresent = field(profile, "masterPasswordHint") != null
        return BitwardenAccountMutationSnapshot(binding, kdf, salt, wrapped,
            hasMasterPassword = true, usesKeyConnector = false, legacyUserKey = keyId == null,
            profileName = string(profile, "name"), hintPresent = hintPresent,
            hint = if (hintPresent) string(profile, "masterPasswordHint") else null,
            hintEditingAllowed = true, containedKeyId = keyId)
    }
}
