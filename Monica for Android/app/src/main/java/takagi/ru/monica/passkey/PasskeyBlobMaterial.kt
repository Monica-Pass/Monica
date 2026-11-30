package takagi.ru.monica.passkey

import kotlinx.serialization.json.*
import java.util.Base64
import java.util.zip.Inflater

/** Validated CXF extension fields kept with the private key. largeBlob uses raw RFC 1951 DEFLATE. */
class PasskeyBlobs private constructor(val fields: JsonObject) {
    override fun toString() = "PasskeyBlobs(<redacted>)"
    fun credentialBytes(): ByteArray? = fields["credBlob"]?.let { decode(it, 255) }
    fun largeBytes(): ByteArray? = fields["largeBlob"]?.let { inflate(it.jsonObject) }

    companion object {
        private const val LIMIT = 65536
        private fun decode(value: JsonElement, limit: Int): ByteArray {
            val s = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            require(s != null && s.length <= ((limit + 2) / 3) * 4)
            val bytes = Base64.getUrlDecoder().decode(s)
            require(bytes.size <= limit && Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) == s.trimEnd('='))
            return bytes
        }
        private fun inflate(obj: JsonObject): ByteArray {
            require(obj.keys == setOf("data", "uncompressedSize"))
            val length = (obj["uncompressedSize"] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
            require(length != null && length in 0..LIMIT)
            val compressed = decode(obj.getValue("data"), LIMIT + 128)
            val inflater = Inflater(true)
            try {
                inflater.setInput(compressed)
                // One extra byte distinguishes exact size from truncated output.
                val result = ByteArray(length + 1)
                var size = 0
                while (!inflater.finished()) {
                    val n = inflater.inflate(result, size, result.size - size)
                    size += n
                    require(size <= length && (n != 0 || inflater.finished()))
                }
                require(size == length && inflater.remaining == 0)
                return result.copyOf(length)
            } finally { inflater.end() }
        }
        fun parse(fields: JsonObject): PasskeyBlobs {
            require(fields.isNotEmpty() && fields.keys.all { it == "credBlob" || it == "largeBlob" || it == "hmacCredentials" })
            fields["hmacCredentials"]?.let(PasskeyPrf::validate)
            return PasskeyBlobs(fields).also { it.credentialBytes()?.fill(0); it.largeBytes()?.fill(0) }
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
