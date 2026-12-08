package takagi.ru.monica.bitwarden.crypto

import com.google.crypto.tink.subtle.XChaCha20Poly1305
import org.bouncycastle.crypto.engines.AESEngine
import org.bouncycastle.crypto.macs.CMac
import org.bouncycastle.crypto.params.KeyParameter
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey

/** Official Bitwarden Encrypt0 framing. Protected bytes are used verbatim as authenticated data.
 * Algorithms are independently selected by the typed key, never by an unauthenticated header. */
internal object BitwardenCose {
    const val XCHACHA = -70000L
    const val XAES = -70010L
    const val AES_GCM = 3L
    const val CBC_AEAD = -70011L
    const val TEXT = "application/x.bitwarden.utf8-padded"
    const val LEGACY_KEY = "application/x.bitwarden.legacy-key"
    const val DOCUMENT = "application/x.bitwarden.cbor-padded"
    const val COSE_KEY = 101L
    const val OCTETS = 42L
    const val PKCS8 = 284L
    private val random = SecureRandom()

    class Opened(val bytes: ByteArray, val contentType: Any) {
        override fun toString() = "Opened(redacted)"
    }

    fun open(encoded: ByteArray, key: SymmetricCryptoKey, document: Boolean = false): Opened {
        require(key.algorithm in setOf(XCHACHA, XAES) || document && key.algorithm == AES_GCM || !document && key.isLegacy) { "Wrong COSE key type" }
        require(4L in key.operations) { "Key does not permit decryption" }
        val tree = BitwardenCbor.decode(encoded)
        try {
            val outer = tree as? List<*> ?: error("Invalid COSE message")
            require(outer.size == 3) { "Invalid COSE message" }
            val protectedBytes = outer[0] as? ByteArray ?: error("Missing protected header")
            val header = BitwardenCbor.decode(protectedBytes) as? Map<*, *> ?: error("Invalid protected header")
            val unprotected = outer[1] as? Map<*, *> ?: error("Invalid unprotected header")
            val known = if (document) setOf(1L, 3L, 4L, -80002L, -80001L) else setOf(1L, 3L, 4L)
            // Unknown/critical parameters are retained at the source and never silently interpreted.
            require(header.keys.all { it in known } && unprotected.keys == setOf(5L)) { "Unsupported COSE header" }
            require(header[1L] == if (key.isLegacy) CBC_AEAD else key.algorithm) { "COSE algorithm mismatch" }
            val id = header[4L] as? ByteArray ?: error("Missing COSE key identifier")
            val expectedId = BitwardenKeyCodec.identifier(key)
            try { require(MessageDigest.isEqual(id, expectedId)) { "COSE key identifier mismatch" } }
            finally { expectedId.fill(0) }
            val format = header[3L] ?: error("Missing COSE content type")
            if (document) {
                require(format == DOCUMENT && header[-80002L] == 2L && header[-80001L] == 1L) { "Invalid vault document namespace" }
            } else {
                require(format in setOf(TEXT, LEGACY_KEY, COSE_KEY, OCTETS, PKCS8, 60L, 16L, 98L,
                    "application/x.bitwarden.spki-public-key")) { "Unsupported COSE content type" }
            }
            val nonce = unprotected[5L] as? ByteArray ?: error("Missing COSE nonce")
            val ciphertext = outer[2] as? ByteArray ?: error("Missing COSE ciphertext")
            val aad = BitwardenCbor.encode(listOf("Encrypt0", protectedBytes, byteArrayOf()))
            val plaintext = try {
                if (key.isLegacy) decryptCbcAead(key, nonce, ciphertext, aad)
                else decryptAead(key.algorithm, key.encKey, nonce, ciphertext, aad)
            } finally { aad.fill(0) }
            return if (format == TEXT || document) {
                try { Opened(unpad(plaintext), format) } finally { plaintext.fill(0) }
            } else Opened(plaintext, format)
        } finally { BitwardenCbor.wipe(tree) }
    }

    /** Upstream currently enables this variant for decryption only. Never strip its AAD/MAC. */
    private fun decryptCbcAead(key: SymmetricCryptoKey, nonce: ByteArray, ciphertext: ByteArray, aad: ByteArray): ByteArray {
        require(nonce.size == 16 && ciphertext.size >= 48 && (ciphertext.size - 32) % 16 == 0)
        val dataLength = ciphertext.size - 32
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(key.macKey, "HmacSHA256"))
            update("bitwarden.aes256-cbc-hmac-sha256-aead.v1".toByteArray(Charsets.US_ASCII))
            update(nonce)
            update(java.nio.ByteBuffer.allocate(8).putLong(dataLength.toLong()).array())
            update(ciphertext, 0, dataLength)
            update(java.nio.ByteBuffer.allocate(8).putLong(aad.size.toLong()).array())
            update(aad)
        }.doFinal()
        val supplied = ciphertext.copyOfRange(dataLength, ciphertext.size)
        try { if (!MessageDigest.isEqual(mac, supplied)) throw SecurityException("COSE authentication failed") }
        finally { mac.fill(0); supplied.fill(0) }
        return Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key.encKey, "AES"), IvParameterSpec(nonce))
            doFinal(ciphertext, 0, dataLength)
        }
    }

    fun seal(plaintext: ByteArray, key: SymmetricCryptoKey, format: Any, document: Boolean = false): ByteArray {
        require(plaintext.size <= BitwardenCbor.MAX_BYTES - 512)
        require(key.algorithm in setOf(XCHACHA, XAES) || document && key.algorithm == AES_GCM)
        require(3L in key.operations) { "Key does not permit encryption" }
        require(!document || format == DOCUMENT)
        val header = linkedMapOf<Any, Any?>(1L to key.algorithm, 3L to format, 4L to key.keyId)
        if (document) { header[-80002L] = 2L; header[-80001L] = 1L }
        val protected = BitwardenCbor.encode(header)
        val aad = BitwardenCbor.encode(listOf("Encrypt0", protected, byteArrayOf()))
        val padded = when { format == TEXT -> pad(plaintext, 32 * (plaintext.size / 32 + 1)); document -> pad(plaintext, 64); else -> plaintext.copyOf() }
        var encrypted: ByteArray? = null
        try {
            val nonce: ByteArray
            val ciphertext: ByteArray
            if (key.algorithm == XCHACHA) {
                val joined = XChaCha20Poly1305(key.encKey).encrypt(padded, aad)
                encrypted = joined
                nonce = joined.copyOfRange(0, 24)
                ciphertext = joined.copyOfRange(24, joined.size)
            } else {
                nonce = ByteArray(if (key.algorithm == AES_GCM) 12 else 24).also(random::nextBytes)
                ciphertext = aes(key.algorithm, Cipher.ENCRYPT_MODE, key.encKey, nonce, padded, aad)
            }
            try { return BitwardenCbor.encode(listOf(protected, mapOf(5L to nonce), ciphertext)) }
            finally { ciphertext.fill(0); nonce.fill(0) }
        } finally { padded.fill(0); aad.fill(0); encrypted?.fill(0) }
    }

    internal fun decryptAead(algorithm: Long, key: ByteArray, nonce: ByteArray, ciphertext: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32 && ciphertext.size >= 16 && ciphertext.size <= BitwardenCbor.MAX_BYTES)
        require(nonce.size == if (algorithm == AES_GCM) 12 else 24) { "Invalid COSE nonce length" }
        return when (algorithm) {
            XCHACHA -> XChaCha20Poly1305(key).decrypt(nonce + ciphertext, aad)
            XAES, AES_GCM -> aes(algorithm, Cipher.DECRYPT_MODE, key, nonce, ciphertext, aad)
            else -> error("Unsupported COSE algorithm")
        }
    }

    /** C2SP XAES-256-GCM: SP 800-108 CMAC KDF with 16-bit counter, label X, first 96 nonce bits. */
    internal fun aes(algorithm: Long, mode: Int, key: ByteArray, nonce: ByteArray, input: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32 && algorithm in setOf(XAES, AES_GCM))
        require(nonce.size == if (algorithm == XAES) 24 else 12)
        val derived = if (algorithm == XAES) {
            val result = ByteArray(32)
            val block = ByteArray(16)
            block[2] = 0x58
            nonce.copyInto(block, 4, 0, 12)
            try {
                val cmac = CMac(AESEngine.newInstance()).apply { init(KeyParameter(key)) }
                for (counter in 1..2) {
                    block[1] = counter.toByte()
                    cmac.update(block, 0, block.size)
                    cmac.doFinal(result, (counter - 1) * 16)
                }
                result
            } finally { block.fill(0) }
        } else key.copyOf()
        val iv = nonce.copyOfRange(nonce.size - 12, nonce.size)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(mode, SecretKeySpec(derived, "AES"), GCMParameterSpec(128, iv))
                updateAAD(aad)
                doFinal(input)
            }
        } finally { derived.fill(0); iv.fill(0) }
    }

    fun pad(bytes: ByteArray, minimum: Int): ByteArray {
        val count = maxOf(1, minimum - bytes.size)
        require(count <= 255)
        return bytes.copyOf(bytes.size + count).also { it.fill(count.toByte(), bytes.size) }
    }

    fun unpad(bytes: ByteArray): ByteArray {
        val count = bytes.lastOrNull()?.toInt()?.and(255) ?: error("Missing padding")
        require(count in 1..bytes.size && bytes.takeLast(count).all { (it.toInt() and 255) == count }) { "Invalid padding" }
        return bytes.copyOf(bytes.size - count)
    }
}
