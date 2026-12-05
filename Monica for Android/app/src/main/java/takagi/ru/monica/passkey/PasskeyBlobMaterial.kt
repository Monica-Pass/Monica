package takagi.ru.monica.passkey

import kotlinx.serialization.json.*
import takagi.ru.monica.credentialexchange.CxfCredentialCodec.SkipReason
import takagi.ru.monica.credentialexchange.CxfCredentialCodec.SkipReason.*
import takagi.ru.monica.credentialexchange.InvalidPasskeyField
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** A CXF field may use either complete RFC 4648 alphabet; reject mixed alphabets and nonzero pad bits. */
internal fun decodeTransferBytes(text: String, limit: Int, encoding: SkipReason, tooLarge: SkipReason): ByteArray {
    if (text.length > ((limit + 2) / 3) * 4) throw InvalidPasskeyField(tooLarge)
    val standard = '/' in text || '+' in text
    val bytes = try {
        (if (standard) Base64.getDecoder() else Base64.getUrlDecoder()).decode(text)
    } catch (_: IllegalArgumentException) { throw InvalidPasskeyField(encoding) }
    if (bytes.size > limit) { bytes.fill(0); throw InvalidPasskeyField(tooLarge) }
    val encoder = if (standard) Base64.getEncoder() else Base64.getUrlEncoder()
    if (encoder.withoutPadding().encodeToString(bytes) != text.trimEnd('=')) {
        bytes.fill(0)
        throw InvalidPasskeyField(encoding)
    }
    return bytes
}

/** Original extension fields for re-export. Only validated bytes are returned to the authenticator. */
class PasskeyBlobs private constructor(val fields: JsonObject, internal val uncompressedSize: Int, private val frame: Frame) {
    private enum class Frame { RAW, ZLIB, EXPLICIT_EMPTY }
    override fun toString() = "PasskeyBlobs(<redacted>)"
    fun credentialBytes(): ByteArray? = fields["credBlob"]?.let {
        decodeTransferBytes(it.string(CRED_TYPE), 255, CRED_ENCODING, CRED_LIMIT)
    }
    fun largeBytes(): ByteArray? = (fields["largeBlob"] as? JsonObject)?.let { obj ->
        if (frame == Frame.EXPLICIT_EMPTY) return@let byteArrayOf()
        val compressed = compressedBytes(obj)
        try { inflate(compressed, uncompressedSize, raw = frame == Frame.RAW) } finally { compressed.fill(0) }
    }

    /** Keep original fields in the vault, but emit the CXF alphabet, uint and raw DEFLATE for other readers. */
    internal fun exchangeFields(): JsonObject = buildJsonObject {
        fun asUrl(value: JsonElement) = JsonPrimitive(value.jsonPrimitive.content.replace('+', '-').replace('/', '_').trimEnd('='))
        fields["credBlob"]?.let { put("credBlob", asUrl(it)) }
        (fields["hmacCredentials"] as? JsonObject)?.let { prf ->
            put("hmacCredentials", JsonObject(prf.mapValues { (name, value) ->
                if (name == "algorithm") value else asUrl(value)
            }))
        }
        (fields["largeBlob"] as? JsonObject)?.let { obj ->
            putJsonObject("largeBlob") {
                put("uncompressedSize", uncompressedSize)
                if (frame == Frame.EXPLICIT_EMPTY) put("data", "AwA") // canonical empty RFC 1951 stream
                else if (frame == Frame.RAW) put("data", asUrl(obj.getValue("data"))) else {
                    // The RFC 1950 header/checksum were verified at parse. Preserve its RFC 1951 bitstream.
                    val zlib = compressedBytes(obj)
                    val raw = try { zlib.copyOfRange(2, zlib.size - 4) } finally { zlib.fill(0) }
                    try { put("data", Base64.getUrlEncoder().withoutPadding().encodeToString(raw)) }
                    finally { raw.fill(0) }
                }
            }
        }
    }

    companion object {
        private fun compressedBytes(obj: JsonObject): ByteArray {
            val data = obj["data"] ?: throw InvalidPasskeyField(LARGE_DATA_MISSING)
            return decodeTransferBytes(data.string(LARGE_DATA_TYPE), LIMIT + 128, LARGE_DATA_ENCODING, LARGE_DATA_LIMIT)
        }
        private const val LIMIT = 65536
        private fun JsonElement.string(reason: SkipReason) =
            (this as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw InvalidPasskeyField(reason)

        private fun claimedLength(obj: JsonObject): Int {
            val value = obj["uncompressedSize"] ?: throw InvalidPasskeyField(LARGE_SIZE_MISSING)
            val s = (value as? JsonPrimitive)?.content ?: throw InvalidPasskeyField(LARGE_SIZE_INVALID)
            // Some serializers quote unsigned integers. Only their canonical decimal spelling is unambiguous.
            if (s.isEmpty() || (s.length > 1 && s[0] == '0') || s.any { it !in '0'..'9' })
                throw InvalidPasskeyField(LARGE_SIZE_INVALID)
            return s.toIntOrNull()?.takeIf { it <= LIMIT } ?: throw InvalidPasskeyField(LARGE_SIZE_LIMIT)
        }

        private fun hasZlibHeader(bytes: ByteArray): Boolean {
            if (bytes.size < 2) return false
            val cmf = bytes[0].toInt() and 255
            val flg = bytes[1].toInt() and 255
            return cmf and 15 == 8 && cmf ushr 4 <= 7 && (cmf * 256 + flg) % 31 == 0
        }

        private fun inflate(compressed: ByteArray, length: Int, raw: Boolean): ByteArray {
            val inflater = Inflater(raw)
            val result = ByteArray(length + 1)
            try {
                inflater.setInput(compressed)
                var size = 0
                while (!inflater.finished()) {
                    val n = inflater.inflate(result, size, result.size - size)
                    size += n
                    if (size > length) throw InvalidPasskeyField(LARGE_SIZE_MISMATCH)
                    if (n == 0 && !inflater.finished()) throw InvalidPasskeyField(when {
                        inflater.needsDictionary() -> LARGE_DICTIONARY
                        inflater.needsInput() -> LARGE_TRUNCATED
                        else -> LARGE_CORRUPT
                    })
                }
                if (size != length) throw InvalidPasskeyField(LARGE_SIZE_MISMATCH)
                if (inflater.remaining != 0) throw InvalidPasskeyField(LARGE_TRAILING)
                return result.copyOf(length)
            } catch (_: DataFormatException) { throw InvalidPasskeyField(LARGE_CORRUPT) }
            finally { result.fill(0); inflater.end() }
        }

        fun parse(fields: JsonObject, remainingBytes: Long = Long.MAX_VALUE): PasskeyBlobs {
            if (fields.isEmpty() || fields.keys.any { it !in setOf("credBlob", "largeBlob", "hmacCredentials") })
                throw InvalidPasskeyField(EXT_UNKNOWN_FIELD)
            fields["hmacCredentials"]?.let(PasskeyPrf::validate)
            val size = fields["largeBlob"]?.let { value ->
                val obj = value as? JsonObject ?: throw InvalidPasskeyField(LARGE_OBJECT)
                if (obj.keys.any { it != "data" && it != "uncompressedSize" }) throw InvalidPasskeyField(LARGE_UNKNOWN_FIELD)
                claimedLength(obj)
            } ?: 0
            if (size > remainingBytes) throw InvalidPasskeyField(LARGE_BATCH_LIMIT)
            val frame = (fields["largeBlob"] as? JsonObject)?.let { obj ->
                val compressed = compressedBytes(obj)
                try {
                    // An explicitly present zero-length buffer paired with a declared zero has no payload bytes.
                    // Missing fields, a nonzero declaration or a damaged nonempty stream are never inferred empty.
                    if (compressed.isEmpty() && size == 0) return@let Frame.EXPLICIT_EMPTY
                    try {
                        inflate(compressed, size, raw = true).fill(0)
                        Frame.RAW
                    } catch (rawError: InvalidPasskeyField) {
                        if (!hasZlibHeader(compressed)) throw rawError
                        inflate(compressed, size, raw = false).fill(0)
                        Frame.ZLIB
                    }
                } finally { compressed.fill(0) }
            } ?: Frame.RAW
            return PasskeyBlobs(fields, size, frame).also { it.credentialBytes()?.fill(0) }
        }
    }
}

/** Only blob-aware boundaries unwrap this material. Legacy key-only exporters cannot
 * accidentally transfer a signing key stripped of its extensions. Room stores only
 * the existing protected reference; portable backups carry the whole validated value. */
internal object PasskeyBlobMaterial {
    private const val PREFIX = "monica-passkey-blobs-v1:"
    fun isBundle(value: String?) = value?.startsWith(PREFIX) == true
    class Parts(val key: String, val blobs: PasskeyBlobs) {
        override fun toString() = "Passkey material (<redacted>)"
    }
    fun pack(key: String, blobs: PasskeyBlobs): String {
        require(key.isNotEmpty() && key.length <= 24000 && key.none { it == ':' })
        return PREFIX + key + ":" + blobs.fields
    }
    fun unpack(value: String?): Parts? {
        if (value == null || !isBundle(value)) return null
        require(value.length <= 120000)
        val separator = value.indexOf(':', PREFIX.length)
        require(separator in (PREFIX.length + 1)..(PREFIX.length + 24000))
        val fields = runCatching { Json.parseToJsonElement(value.substring(separator + 1)).jsonObject }.getOrNull()
        requireNotNull(fields) { "Invalid stored Passkey extensions" }
        return Parts(value.substring(PREFIX.length, separator), PasskeyBlobs.parse(fields))
    }
    fun signingKey(value: String?) = unpack(value)?.key ?: value

    fun normalizeForBackup(value: String?, normalize: (String?) -> String?): String? {
        val parts = unpack(value) ?: return normalize(value)
        return normalize(parts.key)?.let { pack(it, parts.blobs) }
    }
}
