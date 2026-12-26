package takagi.ru.monica.cloud.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lambdapioneer.argon2kt.Argon2Version
import kotlinx.coroutines.CancellationException
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.PKCS5S2ParametersGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.KeyParameter
import takagi.ru.monica.bitwarden.crypto.BitwardenArgon2MemoryGuard
import takagi.ru.monica.bitwarden.crypto.BitwardenKdfMemoryException
import takagi.ru.monica.rustcore.RustBitwardenKdfCore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class MonicaCloudMasterKeys(
    val masterKey: ByteArray,
    val authHash: String,
    val wrapKey: ByteArray,
) : Closeable {
    private var closed = false

    override fun close() {
        if (closed) return
        masterKey.fill(0)
        wrapKey.fill(0)
        closed = true
    }
}

class MonicaCloudSendKeys(
    val sendKey: ByteArray,
    val sendKeyUrl: String,
    val contentKey: ByteArray,
) : Closeable {
    private var closed = false

    override fun close() {
        if (closed) return
        sendKey.fill(0)
        contentKey.fill(0)
        closed = true
    }
}

data class MonicaCloudEncryptedItem(
    val key: String,
    val data: String,
)

data class MonicaCloudDecryptedItem(
    val payloadJson: String,
    val itemKey: ByteArray,
) : Closeable {
    override fun close() {
        itemKey.fill(0)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MonicaCloudDecryptedItem) return false
        return payloadJson == other.payloadJson && itemKey.contentEquals(other.itemKey)
    }

    override fun hashCode(): Int = 31 * payloadJson.hashCode() + itemKey.contentHashCode()
}

/**
 * Implements Monica Cloud sync protocol v1 cryptography (see Monica-Cloud/docs/protocol.zh-CN.md §1).
 *
 * Uses raw lowercase trimmed UTF-8 email bytes as the KDF salt (distinct from Bitwarden's
 * SHA-256-hashed Argon2id salt) and NFC-normalized UTF-8 master password bytes.
 */
object MonicaCloudCrypto {
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    const val SEND_KEY_BYTES = 16
    const val DEFAULT_BLOB_CHUNK_SIZE = 65_536
    const val MAX_BLOB_CHUNK_SIZE = 16 * 1024 * 1024
    const val BLOB_HEADER_BYTES = 8
    const val SEND_PASSWORD_HASH_ITERATIONS = 100_000

    private const val TAG_BITS = TAG_BYTES * 8
    private const val ENC_STRING_VERSION_PREFIX = "1."
    private const val ARGON2_JVM_FALLBACK_MAX_MEMORY_KIB = 65_536
    private const val SEND_KEY_URL_LENGTH = 22

    private val BLOB_MAGIC = "MCB1".toByteArray(StandardCharsets.US_ASCII)
    private val WRAP_KEY_INFO = "monica-cloud/v1/wrap".toByteArray(StandardCharsets.UTF_8)
    private val SEND_KEY_INFO = "monica-cloud/v1/send".toByteArray(StandardCharsets.UTF_8)
    private val ZERO_HKDF_SALT = ByteArray(32)
    private val secureRandom = SecureRandom()
    private val nativeArgon2 by lazy { Argon2Kt() }

    fun normalizeEmail(email: String): String = email.trim().lowercase(Locale.ROOT)

    fun normalizePassword(masterPassword: String): String =
        Normalizer.normalize(masterPassword, Normalizer.Form.NFC)

    fun generateKey(length: Int = KEY_BYTES): ByteArray {
        require(length > 0) { "Key length must be positive." }
        return ByteArray(length).also(secureRandom::nextBytes)
    }

    fun deriveMasterKey(
        email: String,
        masterPassword: String,
        kdf: MonicaCloudKdfParameters,
    ): ByteArray {
        val validated = MonicaCloudKdfPolicy.validate(kdf)
        val saltBytes = normalizeEmail(email).toByteArray(StandardCharsets.UTF_8)
        val passwordBytes = normalizePassword(masterPassword).toByteArray(StandardCharsets.UTF_8)
        return try {
            when (validated.type) {
                MonicaCloudKdfType.PBKDF2_SHA256 ->
                    pbkdf2Sha256(passwordBytes, saltBytes, validated.iterations, KEY_BYTES)
                MonicaCloudKdfType.ARGON2ID ->
                    deriveArgon2id(
                        passwordBytes = passwordBytes,
                        saltBytes = saltBytes,
                        iterations = validated.iterations,
                        memoryKib = validated.memoryKib!!,
                        parallelism = validated.parallelism!!,
                    )
            }
        } finally {
            passwordBytes.fill(0)
            saltBytes.fill(0)
        }
    }

    fun deriveAuthHash(masterKey: ByteArray, masterPassword: String): String {
        ensureKeyLength(masterKey, KEY_BYTES, "masterKey")
        val passwordBytes = normalizePassword(masterPassword).toByteArray(StandardCharsets.UTF_8)
        val derived = pbkdf2Sha256(masterKey, passwordBytes, iterations = 1, length = KEY_BYTES)
        return try {
            Base64.getEncoder().encodeToString(derived)
        } finally {
            passwordBytes.fill(0)
            derived.fill(0)
        }
    }

    fun deriveWrapKey(masterKey: ByteArray): ByteArray {
        ensureKeyLength(masterKey, KEY_BYTES, "masterKey")
        return hkdfSha256(ikm = masterKey, salt = ZERO_HKDF_SALT, info = WRAP_KEY_INFO)
    }

    fun deriveMasterKeys(
        email: String,
        masterPassword: String,
        kdf: MonicaCloudKdfParameters,
    ): MonicaCloudMasterKeys {
        val masterKey = deriveMasterKey(email, masterPassword, kdf)
        return try {
            val authHash = deriveAuthHash(masterKey, masterPassword)
            val wrapKey = deriveWrapKey(masterKey)
            MonicaCloudMasterKeys(masterKey, authHash, wrapKey)
        } catch (ex: Throwable) {
            masterKey.fill(0)
            throw ex
        }
    }

    fun encryptBytes(
        key: ByteArray,
        plaintext: ByteArray,
        nonceOverride: ByteArray? = null,
    ): String {
        ensureKeyLength(key, KEY_BYTES, "key")
        val nonce = if (nonceOverride != null) {
            require(nonceOverride.size == NONCE_BYTES) { "AES-256-GCM nonce must be exactly $NONCE_BYTES bytes." }
            nonceOverride
        } else {
            ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        val combined = cipher.doFinal(plaintext)
        val encoder = Base64.getEncoder()
        return "$ENC_STRING_VERSION_PREFIX${encoder.encodeToString(nonce)}.${encoder.encodeToString(combined)}"
    }

    fun decryptBytes(key: ByteArray, encString: String): ByteArray {
        ensureKeyLength(key, KEY_BYTES, "key")
        if (!encString.startsWith(ENC_STRING_VERSION_PREFIX)) {
            throw MonicaCloudProtocolException(
                "Unsupported Monica Cloud ciphertext version; please upgrade Monica."
            )
        }

        val remainder = encString.substring(ENC_STRING_VERSION_PREFIX.length)
        val separator = remainder.indexOf('.')
        if (separator <= 0 || separator == remainder.length - 1 || remainder.indexOf('.', separator + 1) >= 0) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud EncString format.")
        }

        val nonce = decodeStandardBase64(remainder.substring(0, separator), "nonce")
        val combined = decodeStandardBase64(remainder.substring(separator + 1), "ciphertext")
        if (nonce.size != NONCE_BYTES || combined.size < TAG_BYTES) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud EncString component length.")
        }

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.doFinal(combined)
        } catch (ex: GeneralSecurityException) {
            throw MonicaCloudProtocolException("Failed to decrypt Monica Cloud ciphertext.", ex)
        }
    }

    fun encryptString(
        key: ByteArray,
        plaintext: String,
        nonceOverride: ByteArray? = null,
    ): String {
        val bytes = plaintext.toByteArray(StandardCharsets.UTF_8)
        return try {
            encryptBytes(key, bytes, nonceOverride)
        } finally {
            bytes.fill(0)
        }
    }

    fun decryptString(key: ByteArray, encString: String): String {
        val bytes = decryptBytes(key, encString)
        return try {
            String(bytes, StandardCharsets.UTF_8)
        } finally {
            bytes.fill(0)
        }
    }

    fun wrapUserKey(
        wrapKey: ByteArray,
        userKey: ByteArray,
        nonceOverride: ByteArray? = null,
    ): String {
        ensureKeyLength(userKey, KEY_BYTES, "userKey")
        return encryptBytes(wrapKey, userKey, nonceOverride)
    }

    fun unwrapUserKey(wrapKey: ByteArray, protectedUserKey: String): ByteArray {
        val userKey = decryptBytes(wrapKey, protectedUserKey)
        if (userKey.size != KEY_BYTES) {
            userKey.fill(0)
            throw MonicaCloudProtocolException("Unwrapped userKey must be $KEY_BYTES bytes.")
        }
        return userKey
    }

    fun encryptItemPayload(
        userKey: ByteArray,
        payloadJson: String,
        itemKeyOverride: ByteArray? = null,
        keyNonceOverride: ByteArray? = null,
        dataNonceOverride: ByteArray? = null,
    ): MonicaCloudEncryptedItem {
        ensureKeyLength(userKey, KEY_BYTES, "userKey")
        val itemKey = if (itemKeyOverride != null) {
            ensureKeyLength(itemKeyOverride, KEY_BYTES, "itemKeyOverride")
            itemKeyOverride.copyOf()
        } else {
            generateKey(KEY_BYTES)
        }

        return try {
            val encryptedKey = encryptBytes(userKey, itemKey, keyNonceOverride)
            val encryptedData = encryptString(itemKey, payloadJson, dataNonceOverride)
            MonicaCloudEncryptedItem(encryptedKey, encryptedData)
        } finally {
            itemKey.fill(0)
        }
    }

    fun decryptItemPayload(
        userKey: ByteArray,
        encryptedItemKey: String,
        encryptedData: String,
    ): MonicaCloudDecryptedItem {
        ensureKeyLength(userKey, KEY_BYTES, "userKey")
        val itemKey = decryptBytes(userKey, encryptedItemKey)
        if (itemKey.size != KEY_BYTES) {
            itemKey.fill(0)
            throw MonicaCloudProtocolException("Decrypted itemKey must be $KEY_BYTES bytes.")
        }

        return try {
            val payloadJson = decryptString(itemKey, encryptedData)
            MonicaCloudDecryptedItem(payloadJson, itemKey)
        } catch (ex: Throwable) {
            itemKey.fill(0)
            throw ex
        }
    }

    fun calculateEncryptedBlobSize(
        plaintextLength: Long,
        chunkSize: Int = DEFAULT_BLOB_CHUNK_SIZE,
    ): Long {
        require(plaintextLength >= 0L) { "Plaintext length must be non-negative." }
        validateChunkSize(chunkSize)

        val chunkCount = if (plaintextLength == 0L) {
            1L
        } else {
            (plaintextLength + chunkSize.toLong() - 1L) / chunkSize.toLong()
        }
        val overhead = Math.multiplyExact(chunkCount, (NONCE_BYTES + TAG_BYTES).toLong())
        return Math.addExact(Math.addExact(BLOB_HEADER_BYTES.toLong(), overhead), plaintextLength)
    }

    fun encryptBlob(
        key: ByteArray,
        plaintext: ByteArray,
        chunkSize: Int = DEFAULT_BLOB_CHUNK_SIZE,
        nonceFactory: ((Long) -> ByteArray)? = null,
    ): ByteArray {
        val expectedSize = calculateEncryptedBlobSize(plaintext.size.toLong(), chunkSize)
        val output = ByteArrayOutputStream(expectedSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        encryptBlob(key, ByteArrayInputStream(plaintext), output, chunkSize, nonceFactory)
        return output.toByteArray()
    }

    fun encryptBlob(
        key: ByteArray,
        plaintext: InputStream,
        ciphertext: OutputStream,
        chunkSize: Int = DEFAULT_BLOB_CHUNK_SIZE,
        nonceFactory: ((Long) -> ByteArray)? = null,
    ) {
        ensureKeyLength(key, KEY_BYTES, "key")
        validateChunkSize(chunkSize)

        val header = ByteBuffer.allocate(BLOB_HEADER_BYTES)
            .put(BLOB_MAGIC)
            .putInt(chunkSize)
            .array()
        ciphertext.write(header)

        val secretKey = SecretKeySpec(key, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val plainBuffer = ByteArray(chunkSize)
        val aad = ByteArray(9)
        var hasLookahead = false
        var lookaheadByte: Byte = 0
        var chunkIndex = 0L

        try {
            while (true) {
                var offset = 0
                if (hasLookahead) {
                    plainBuffer[0] = lookaheadByte
                    offset = 1
                    hasLookahead = false
                }
                offset += readUpTo(plaintext, plainBuffer, offset, chunkSize - offset)

                val isFinal = if (offset < chunkSize) {
                    true
                } else {
                    val peek = plaintext.read()
                    if (peek < 0) {
                        true
                    } else {
                        lookaheadByte = peek.toByte()
                        hasLookahead = true
                        false
                    }
                }

                val nonce = if (nonceFactory != null) {
                    nonceFactory(chunkIndex).also {
                        if (it.size != NONCE_BYTES) {
                            throw MonicaCloudProtocolException("Blob chunk nonce must be exactly $NONCE_BYTES bytes.")
                        }
                    }
                } else {
                    ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)
                }

                writeChunkAad(aad, chunkIndex, isFinal)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, nonce))
                cipher.updateAAD(aad)
                val encryptedChunk = if (offset == 0) {
                    cipher.doFinal()
                } else {
                    cipher.doFinal(plainBuffer, 0, offset)
                }

                ciphertext.write(nonce)
                ciphertext.write(encryptedChunk)

                if (isFinal) {
                    return
                }
                chunkIndex++
            }
        } finally {
            plainBuffer.fill(0)
        }
    }

    fun decryptBlob(key: ByteArray, ciphertext: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        decryptBlob(key, ByteArrayInputStream(ciphertext), output)
        return output.toByteArray()
    }

    fun decryptBlob(key: ByteArray, ciphertext: InputStream, plaintext: OutputStream) {
        ensureKeyLength(key, KEY_BYTES, "key")

        val header = ByteArray(BLOB_HEADER_BYTES)
        if (!tryReadExact(ciphertext, header)) {
            throw MonicaCloudProtocolException("Monica Cloud blob header is truncated.")
        }
        if (!header.copyOfRange(0, 4).contentEquals(BLOB_MAGIC)) {
            throw MonicaCloudProtocolException("Unsupported Monica Cloud blob header.")
        }

        val chunkSizeLong = ByteBuffer.wrap(header, 4, 4).int.toLong() and 0xFFFF_FFFFL
        if (chunkSizeLong <= 0L || chunkSizeLong > MAX_BLOB_CHUNK_SIZE.toLong()) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud blob chunk size: $chunkSizeLong.")
        }
        val chunkSize = chunkSizeLong.toInt()
        val fullChunkCipherBytes = Math.addExact(chunkSize, NONCE_BYTES + TAG_BYTES)

        val secretKey = SecretKeySpec(key, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val chunkBuffer = ByteArray(fullChunkCipherBytes)
        val aad = ByteArray(9)
        var hasLookahead = false
        var lookaheadByte: Byte = 0
        var chunkIndex = 0L

        while (true) {
            var offset = 0
            if (hasLookahead) {
                chunkBuffer[0] = lookaheadByte
                offset = 1
                hasLookahead = false
            }
            val bytesRead = offset + readUpTo(ciphertext, chunkBuffer, offset, fullChunkCipherBytes - offset)
            if (bytesRead == 0) {
                throw MonicaCloudProtocolException("Monica Cloud blob is truncated before the final chunk.")
            }
            if (bytesRead < NONCE_BYTES + TAG_BYTES) {
                throw MonicaCloudProtocolException("Monica Cloud blob chunk is truncated.")
            }

            val isFullChunk = bytesRead == fullChunkCipherBytes
            val isFinal = if (!isFullChunk) {
                true
            } else {
                val peek = ciphertext.read()
                if (peek < 0) {
                    true
                } else {
                    lookaheadByte = peek.toByte()
                    hasLookahead = true
                    false
                }
            }

            val nonce = chunkBuffer.copyOfRange(0, NONCE_BYTES)
            writeChunkAad(aad, chunkIndex, isFinal)

            val plain = try {
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, nonce))
                cipher.updateAAD(aad)
                cipher.doFinal(chunkBuffer, NONCE_BYTES, bytesRead - NONCE_BYTES)
            } catch (ex: GeneralSecurityException) {
                throw MonicaCloudProtocolException("Failed to decrypt Monica Cloud blob chunk $chunkIndex.", ex)
            }

            try {
                if (plain.isNotEmpty()) {
                    plaintext.write(plain)
                }
            } finally {
                plain.fill(0)
            }

            if (isFinal) {
                if (!isFullChunk && ciphertext.read() >= 0) {
                    throw MonicaCloudProtocolException("Unexpected trailing bytes after final blob chunk.")
                }
                return
            }
            chunkIndex++
        }
    }

    fun deriveSendKeys(sendKey: ByteArray): MonicaCloudSendKeys {
        ensureKeyLength(sendKey, SEND_KEY_BYTES, "sendKey")
        val raw = sendKey.copyOf()
        val contentKey = hkdfSha256(ikm = raw, salt = ZERO_HKDF_SALT, info = SEND_KEY_INFO)
        val url = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        return MonicaCloudSendKeys(raw, url, contentKey)
    }

    fun generateSendKeys(): MonicaCloudSendKeys {
        val sendKey = generateKey(SEND_KEY_BYTES)
        return try {
            deriveSendKeys(sendKey)
        } finally {
            sendKey.fill(0)
        }
    }

    fun decodeSendKeyUrl(sendKeyUrl: String): ByteArray {
        if (sendKeyUrl.length != SEND_KEY_URL_LENGTH ||
            !sendKeyUrl.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
        ) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud Send key encoding.")
        }

        val decoded = try {
            Base64.getUrlDecoder().decode(sendKeyUrl)
        } catch (ex: IllegalArgumentException) {
            throw MonicaCloudProtocolException("Invalid Monica Cloud Send key encoding.", ex)
        }
        if (decoded.size != SEND_KEY_BYTES) {
            decoded.fill(0)
            throw MonicaCloudProtocolException("Send key must be $SEND_KEY_BYTES bytes.")
        }
        val canonical = Base64.getUrlEncoder().withoutPadding().encodeToString(decoded)
        if (canonical != sendKeyUrl) {
            decoded.fill(0)
            throw MonicaCloudProtocolException("Non-canonical Monica Cloud Send key encoding.")
        }
        return decoded
    }

    fun deriveSendPasswordHash(sendPassword: String, sendKey: ByteArray): String {
        ensureKeyLength(sendKey, SEND_KEY_BYTES, "sendKey")
        val passwordBytes = normalizePassword(sendPassword).toByteArray(StandardCharsets.UTF_8)
        val derived = pbkdf2Sha256(
            seed = passwordBytes,
            salt = sendKey,
            iterations = SEND_PASSWORD_HASH_ITERATIONS,
            length = KEY_BYTES,
        )
        return try {
            Base64.getEncoder().encodeToString(derived)
        } finally {
            passwordBytes.fill(0)
            derived.fill(0)
        }
    }

    private fun pbkdf2Sha256(
        seed: ByteArray,
        salt: ByteArray,
        iterations: Int,
        length: Int,
    ): ByteArray {
        if (length == KEY_BYTES) {
            val rustResult = RustBitwardenKdfCore.derivePbkdf2Sha256(
                passwordBytes = seed,
                saltBytes = salt,
                iterations = iterations,
            )
            if (rustResult != null) {
                if (rustResult.size == length) {
                    return rustResult
                }
                rustResult.fill(0)
            }
        }

        val generator = PKCS5S2ParametersGenerator(SHA256Digest())
        generator.init(seed, salt, iterations)
        val params = generator.generateDerivedMacParameters(length * 8) as KeyParameter
        return params.key
    }

    private fun deriveArgon2id(
        passwordBytes: ByteArray,
        saltBytes: ByteArray,
        iterations: Int,
        memoryKib: Int,
        parallelism: Int,
    ): ByteArray {
        val rustResult = RustBitwardenKdfCore.deriveArgon2id(
            passwordBytes = passwordBytes,
            saltBytes = saltBytes,
            iterations = iterations,
            memoryKiB = memoryKib,
            parallelism = parallelism,
        )
        if (rustResult != null) {
            if (rustResult.size == KEY_BYTES) {
                return rustResult
            }
            rustResult.fill(0)
        }

        return try {
            deriveArgon2idLegacyNative(passwordBytes, saltBytes, iterations, memoryKib, parallelism)
        } catch (nativeError: Throwable) {
            if (nativeError is CancellationException) throw nativeError
            if (nativeError is ThreadDeath) throw nativeError
            if (memoryKib > ARGON2_JVM_FALLBACK_MAX_MEMORY_KIB) {
                throw MonicaCloudProtocolException(
                    "Monica Cloud Argon2id requires ${memoryKib / 1024}MB memory; native KDF failed and JVM fallback is disabled.",
                    nativeError,
                )
            }

            val memoryMb = (memoryKib + 1023) / 1024
            try {
                BitwardenArgon2MemoryGuard.requireCanRun(memoryMb)
            } catch (ex: BitwardenKdfMemoryException) {
                throw MonicaCloudProtocolException("Insufficient memory for Argon2id KDF.", ex)
            }
            deriveArgon2idBouncyCastle(passwordBytes, saltBytes, iterations, memoryKib, parallelism)
        }
    }

    private fun deriveArgon2idLegacyNative(
        passwordBytes: ByteArray,
        saltBytes: ByteArray,
        iterations: Int,
        memoryKib: Int,
        parallelism: Int,
    ): ByteArray {
        val passwordBuffer = ByteBuffer.allocateDirect(passwordBytes.size).apply {
            put(passwordBytes)
            flip()
        }
        val saltBuffer = ByteBuffer.allocateDirect(saltBytes.size).apply {
            put(saltBytes)
            flip()
        }

        return try {
            val result = nativeArgon2.hash(
                mode = Argon2Mode.ARGON2_ID,
                password = passwordBuffer,
                salt = saltBuffer,
                tCostInIterations = iterations,
                mCostInKibibyte = memoryKib,
                parallelism = parallelism,
                hashLengthInBytes = KEY_BYTES,
                version = Argon2Version.V13,
            )
            val hash = result.rawHashAsByteArray()
            wipeDirectBuffer(result.rawHash)
            wipeDirectBuffer(result.encodedOutput)
            hash
        } finally {
            wipeDirectBuffer(passwordBuffer)
            wipeDirectBuffer(saltBuffer)
        }
    }

    private fun deriveArgon2idBouncyCastle(
        passwordBytes: ByteArray,
        saltBytes: ByteArray,
        iterations: Int,
        memoryKib: Int,
        parallelism: Int,
    ): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withSalt(saltBytes)
            .withIterations(iterations)
            .withMemoryAsKB(memoryKib)
            .withParallelism(parallelism)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .build()

        val generator = Argon2BytesGenerator()
        generator.init(params)
        val output = ByteArray(KEY_BYTES)
        try {
            generator.generateBytes(passwordBytes, output)
            return output
        } catch (error: OutOfMemoryError) {
            output.fill(0)
            throw MonicaCloudProtocolException("Out of memory while deriving Argon2id key.", error)
        }
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val extract = Mac.getInstance("HmacSHA256")
        extract.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = extract.doFinal(ikm)

        return try {
            val expand = Mac.getInstance("HmacSHA256")
            expand.init(SecretKeySpec(prk, "HmacSHA256"))
            expand.update(info)
            expand.update(0x01.toByte())
            expand.doFinal()
        } finally {
            prk.fill(0)
        }
    }

    private fun decodeStandardBase64(input: String, component: String): ByteArray {
        if (input.isEmpty() || input.length % 4 != 0) {
            throw MonicaCloudProtocolException("Invalid Base64 $component length.")
        }
        if (input.any { it.isWhitespace() || it == '-' || it == '_' }) {
            throw MonicaCloudProtocolException("Invalid Base64 $component characters.")
        }
        val decoded = try {
            Base64.getDecoder().decode(input)
        } catch (ex: IllegalArgumentException) {
            throw MonicaCloudProtocolException("Invalid Base64 $component.", ex)
        }
        if (Base64.getEncoder().encodeToString(decoded) != input) {
            throw MonicaCloudProtocolException("Non-canonical Base64 $component.")
        }
        return decoded
    }

    private fun writeChunkAad(target: ByteArray, chunkIndex: Long, isFinal: Boolean) {
        ByteBuffer.wrap(target).putLong(chunkIndex).put(if (isFinal) 0x01.toByte() else 0x00.toByte())
    }

    private fun ensureKeyLength(key: ByteArray, expected: Int, paramName: String) {
        require(key.size == expected) { "$paramName must be exactly $expected bytes." }
    }

    private fun validateChunkSize(chunkSize: Int) {
        if (chunkSize !in 1..MAX_BLOB_CHUNK_SIZE) {
            throw MonicaCloudProtocolException(
                "Blob chunk size must be between 1 and $MAX_BLOB_CHUNK_SIZE bytes."
            )
        }
    }

    private fun tryReadExact(stream: InputStream, destination: ByteArray): Boolean {
        var total = 0
        while (total < destination.size) {
            val read = stream.read(destination, total, destination.size - total)
            if (read < 0) return false
            total += read
        }
        return true
    }

    private fun readUpTo(stream: InputStream, destination: ByteArray, offset: Int, maxLen: Int): Int {
        var total = 0
        while (total < maxLen) {
            val read = stream.read(destination, offset + total, maxLen - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    private fun wipeDirectBuffer(buffer: ByteBuffer) {
        if (buffer.isReadOnly) return
        val duplicate = buffer.duplicate()
        duplicate.clear()
        while (duplicate.hasRemaining()) {
            duplicate.put(0.toByte())
        }
    }
}
