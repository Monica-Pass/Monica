package takagi.ru.monica.bitwarden.crypto

import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.*
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPrivateKeyParameters
import org.bouncycastle.crypto.params.MLDSAPublicKeyParameters
import org.bouncycastle.crypto.signers.MLDSASigner
import takagi.ru.monica.bitwarden.api.ProfileResponse
import takagi.ru.monica.bitwarden.api.TokenResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Account v2 roots trust in the password-unwrapped key, never the server's version or public key. */
internal object BitwardenAccountKeys {
    private const val ML_DSA_44 = -48L
    private const val NAMESPACE = -80000L
    private const val SIGNED_RSA = 1L
    private const val SIGNED_STATE = 2L

    private fun JsonObject.field(name: String): JsonElement? {
        val matches = keys.filter { it.equals(name, ignoreCase = true) }
        require(matches.size <= 1) { "Ambiguous account key field" }
        return matches.firstOrNull()?.let { getValue(it) }?.takeUnless { it == JsonNull }
    }

    private fun JsonObject.obj(name: String) = field(name)?.jsonObject
    private fun JsonObject.text(name: String) = field(name)?.jsonPrimitive?.let {
        require(it.isString && it.content.length in 1..32768)
        it.content
    }
    private fun JsonObject.number(name: String) = field(name)?.jsonPrimitive?.let {
        require(!it.isString)
        it.int
    }

    fun unlock(token: TokenResponse, stretched: SymmetricCryptoKey, salt: String,
               type: Int, iterations: Int, memory: Int?, parallelism: Int?): SymmetricCryptoKey {
        val unlock = token.userDecryptionOptions?.obj("masterPasswordUnlock")
        val wrapped = if (unlock == null) requireNotNull(token.key) else {
            val kdf = requireNotNull(unlock.obj("kdf"))
            require(unlock.text("salt") == salt &&
                kdf.number("kdfType") == type && kdf.number("iterations") == iterations &&
                kdf.number("memory") == memory && kdf.number("parallelism") == parallelism) {
                "Bitwarden login parameters changed"
            }
            require(token.kdf?.let { it == type } != false && token.kdfIterations?.let { it == iterations } != false &&
                token.kdfMemory?.let { it == memory } != false && token.kdfParallelism?.let { it == parallelism } != false)
            requireNotNull(unlock.text("masterKeyEncryptedUserKey")).also {
                require(token.key == null || token.key == it) { "Conflicting account key wrappers" }
            }
        }
        require(wrapped.length in 3..32768)
        val key = BitwardenCrypto.decryptUserKey(wrapped, stretched)
        try {
            unlock?.text("containedKeyId")?.let { id ->
                val expected = BitwardenKeyCodec.identifier(key)
                try {
                    require(id.length == 32 && expected.joinToString("") { "%02x".format(it) }.equals(id, true))
                } finally { expected.fill(0) }
            }
            if (token.accountKeys != null) verify(ProfileResponse(privateKey = token.privateKey, accountKeys = token.accountKeys), key)
            return key
        } catch (failure: Throwable) {
            key.clear()
            throw failure
        }
    }

    fun requiresSignedState(key: SymmetricCryptoKey) = key.algorithm == BitwardenCose.XAES

    fun privateEnvelope(profile: ProfileResponse): String? {
        val keys = profile.accountKeys ?: return profile.privateKey
        val rsa = requireNotNull(keys.obj("publicKeyEncryptionKeyPair"))
        val wrapped = requireNotNull(rsa.text("wrappedPrivateKey"))
        require(profile.privateKey == null || profile.privateKey == wrapped) { "Conflicting account private keys" }
        return wrapped
    }

    fun requireLegacyKeys(keys: JsonObject, privateKey: String?, strict: Boolean = true) {
        if (strict) require(keys.keys.all { name -> listOf("publicKeyEncryptionKeyPair", "signatureKeyPair", "securityState").any { it.equals(name, true) } })
        val rsa = requireNotNull(keys.obj("publicKeyEncryptionKeyPair"))
        val wrapped = requireNotNull(rsa.text("wrappedPrivateKey"))
        require(keys.obj("signatureKeyPair") == null && keys.obj("securityState") == null &&
            rsa.text("signedPublicKey") == null && !wrapped.startsWith("7.") &&
            (privateKey == null || privateKey == wrapped)) { "Inconsistent account security state" }
    }

    fun verify(profile: ProfileResponse, key: SymmetricCryptoKey): String? {
        val wrapped = privateEnvelope(profile)
        val keys = profile.accountKeys
        val signing = keys?.obj("signatureKeyPair")
        val state = keys?.obj("securityState")
        val rsa = keys?.obj("publicKeyEncryptionKeyPair")
        if (!requiresSignedState(key)) {
            if (keys != null) requireLegacyKeys(keys, profile.privateKey, strict = false)
            return wrapped
        }
        require(wrapped != null && wrapped.startsWith("7.") && rsa != null && state != null && signing != null)
        require(state.number("securityVersion") == 2)
        val signingEnvelope = requireNotNull(signing.text("wrappedSigningKey"))
        require(signingEnvelope.startsWith("7."))
        val opened = BitwardenCose.open(BitwardenCrypto.parseCipherString(signingEnvelope).data, key)
        try {
            require(opened.contentType == BitwardenCose.COSE_KEY)
            val akp = BitwardenCbor.decode(opened.bytes)
            try {
                require(akp is Map<*, *> && akp.keys == setOf(1L, 2L, 3L, 4L, -1L, -2L))
                require(akp[1L] == 7L && akp[3L] == ML_DSA_44 && akp[4L] == listOf(1L))
                val id = akp[2L] as? ByteArray ?: error("Missing signing key ID")
                val seed = akp[-2L] as? ByteArray ?: error("Missing signing seed")
                require(id.size == 16 && seed.size == 32)
                val privateKey = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_44, seed)
                val publicKey = try { privateKey.publicKeyParameters } finally { privateKey.destroy() }
                val encoded = publicKey.encoded
                require(encoded.size == 1312 && MessageDigest.isEqual(encoded, akp[-1L] as? ByteArray))
                signing.text("verifyingKey")?.let {
                    val remote = BitwardenCbor.decode(Base64.getDecoder().decode(it))
                    require(remote is Map<*, *> && remote.keys == setOf(1L, 2L, 3L, 4L, -1L) &&
                        remote[1L] == 7L && remote[3L] == ML_DSA_44 && remote[4L] == listOf(2L) &&
                        MessageDigest.isEqual(id, remote[2L] as? ByteArray) &&
                        MessageDigest.isEqual(encoded, remote[-1L] as? ByteArray))
                }
                val security = signed(requireNotNull(state.text("securityState")), publicKey, id, SIGNED_STATE)
                require(security == mapOf("version" to 2L)) { "Unsupported signed security state" }
                val payload = signed(requireNotNull(rsa.text("signedPublicKey")), publicKey, id, SIGNED_RSA)
                require(payload.keys == setOf("algorithm", "contentFormat", "publicKey") &&
                    payload["algorithm"] == 0L && payload["contentFormat"] == 0L)
                val spki = BitwardenAccountFingerprint.publicKeyFromEncryptedPrivateKey(wrapped, key)
                require(MessageDigest.isEqual(spki, payload["publicKey"] as? ByteArray)) { "Account RSA key mismatch" }
                rsa.text("publicKey")?.let { require(MessageDigest.isEqual(spki, Base64.getDecoder().decode(it))) }
            } finally { BitwardenCbor.wipe(akp) }
        } finally { opened.bytes.fill(0) }
        return wrapped
    }

    private fun signed(value: String, key: MLDSAPublicKeyParameters, id: ByteArray, namespace: Long): Map<*, *> {
        val message = BitwardenCbor.decode(Base64.getDecoder().decode(value))
        require(message is List<*> && message.size == 4 && message[1] == emptyMap<Any, Any>())
        val protected = message[0] as? ByteArray ?: error("Missing protected header")
        val header = BitwardenCbor.decode(protected)
        require(header is Map<*, *> && header.keys == setOf(1L, 3L, 4L, NAMESPACE) &&
            header[1L] == ML_DSA_44 && header[3L] == 60L && header[NAMESPACE] == namespace &&
            MessageDigest.isEqual(id, header[4L] as? ByteArray))
        val payload = message[2] as? ByteArray ?: error("Missing signed payload")
        val signature = message[3] as? ByteArray ?: error("Missing signature")
        require(signature.size == 2420)
        val input = BitwardenCbor.encode(listOf("Signature1", protected, byteArrayOf(), payload))
        val verifier = MLDSASigner()
        verifier.init(false, key)
        verifier.update(input, 0, input.size)
        if (!verifier.verifySignature(signature)) throw SecurityException("Bitwarden account signature invalid")
        return BitwardenCbor.decode(payload) as? Map<*, *> ?: error("Invalid signed payload")
    }
}
