package takagi.ru.monica.bitwarden.crypto

import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.json.*
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPrivateKeyParameters
import org.bouncycastle.crypto.params.ParametersWithRandom
import org.bouncycastle.crypto.signers.MLDSASigner
import takagi.ru.monica.bitwarden.api.ProfileResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto

/** New standard-suite Bitwarden accounts only. No change to Monica vaults or existing accounts. */
internal object BitwardenV2Registration {
    private val random = SecureRandom()
    private fun bytes(size: Int) = ByteArray(size).also(random::nextBytes)
    private fun b64(value: ByteArray) = Base64.getEncoder().encodeToString(value)

    fun request(email: String, token: String, password: String, hint: String?): JsonObject {
        val master = Crypto.deriveMasterKeyArgon2(password, email, iterations = 6, memory = 32, parallelism = 4)
        try {
            val user = Crypto.SymmetricCryptoKey(bytes(32), byteArrayOf(), BitwardenCose.XAES, bytes(16))
            try {
                val keys = accountKeys(user)
                // Verify the exact encrypted output before submitting an irreversible registration.
                BitwardenAccountKeys.verify(ProfileResponse(accountKeys = keys), user)
                val stretched = Crypto.stretchMasterKey(master)
                val wrapped = try { Crypto.wrapSymmetricKey(user, stretched) } finally { stretched.clear() }
                val kdf = buildJsonObject {
                    put("kdfType", 1); put("iterations", 6); put("memory", 32); put("parallelism", 4)
                }
                return buildJsonObject {
                    put("email", email); put("emailVerificationToken", token)
                    hint?.takeIf { it.isNotBlank() }?.let { put("masterPasswordHint", it) }
                    put("accountKeys", keys)
                    putJsonObject("masterPasswordAuthentication") {
                        put("kdf", kdf); put("salt", email)
                        put("masterPasswordAuthenticationHash", Crypto.deriveMasterPasswordHash(master, password))
                    }
                    putJsonObject("masterPasswordUnlock") {
                        put("kdf", kdf); put("salt", email); put("masterKeyWrappedUserKey", wrapped)
                        put("containedKeyId", user.keyId.joinToString("") { "%02x".format(it) })
                    }
                }
            } finally { user.clear() }
        } finally { master.fill(0) }
    }

    private fun accountKeys(user: Crypto.SymmetricCryptoKey): JsonObject {
        val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, random) }.generateKeyPair()
        val spki = rsa.public.encoded
        val pkcs8 = rsa.private.encoded
        val wrappedRsa = try { wrap(pkcs8, user, BitwardenCose.PKCS8) } finally {
            pkcs8.fill(0)
            runCatching { rsa.private.destroy() }
        }
        val id = bytes(16)
        val seed = bytes(32)
        try {
            val key = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_44, seed)
            try {
                val public = key.publicKey
                val akp = linkedMapOf<Long, Any>(1L to 7L, 2L to id, 3L to -48L, 4L to listOf(2L), -1L to public)
                val signing = BitwardenCbor.encode(akp + mapOf(4L to listOf(1L), -2L to seed))
                val wrappedSigning = try { wrap(signing, user, BitwardenCose.COSE_KEY) } finally { signing.fill(0) }
                val signedRsa = sign(key, id, 1L, mapOf("algorithm" to 0L, "contentFormat" to 0L, "publicKey" to spki))
                val state = sign(key, id, 2L, mapOf("version" to 2L))
                return buildJsonObject {
                    put("userKeyEncryptedAccountPrivateKey", wrappedRsa); put("accountPublicKey", b64(spki))
                    putJsonObject("signatureKeyPair") {
                        put("signatureAlgorithm", "mldsa44"); put("wrappedSigningKey", wrappedSigning)
                        put("verifyingKey", b64(BitwardenCbor.encode(akp)))
                    }
                    putJsonObject("publicKeyEncryptionKeyPair") {
                        put("wrappedPrivateKey", wrappedRsa); put("publicKey", b64(spki)); put("signedPublicKey", signedRsa)
                    }
                    putJsonObject("securityState") { put("securityState", state); put("securityVersion", 2) }
                }
            } finally { key.destroy() }
        } finally { seed.fill(0) }
    }

    private fun wrap(raw: ByteArray, user: Crypto.SymmetricCryptoKey, format: Long) =
        "7." + b64(BitwardenCose.seal(raw, user, format))

    private fun sign(key: MLDSAPrivateKeyParameters, id: ByteArray, namespace: Long, value: Map<String, Any>): String {
        val protected = BitwardenCbor.encode(mapOf(1L to -48L, 3L to 60L, 4L to id, -80000L to namespace))
        val payload = BitwardenCbor.encode(value)
        val input = BitwardenCbor.encode(listOf("Signature1", protected, byteArrayOf(), payload))
        val signer = MLDSASigner()
        signer.init(true, ParametersWithRandom(key, random))
        signer.update(input, 0, input.size)
        return b64(BitwardenCbor.encode(listOf(protected, emptyMap<Long, Any>(), payload, signer.generateSignature())))
    }
}
