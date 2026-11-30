package takagi.ru.monica.passkey

import takagi.ru.monica.credentialexchange.CxfCredentialCodec.SkipReason.*
import takagi.ru.monica.credentialexchange.InvalidPasskeyField
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONArray
import org.json.JSONObject

/** CXF stores two authenticator secrets. WebAuthn PRF evaluation uses only the UV secret. */
internal object PasskeyPrf {
    private val prefix = "WebAuthn PRF\u0000".toByteArray(Charsets.UTF_8)

    private fun decodeUrl(text: String): ByteArray {
        val bytes = Base64.getUrlDecoder().decode(text)
        require(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) == text.trimEnd('='))
        return bytes
    }

    private fun seed(obj: JsonObject, name: String): ByteArray {
        val uv = name == "credWithUV"
        val element = obj[name] ?: throw InvalidPasskeyField(if (uv) PRF_UV_MISSING else PRF_NO_UV_MISSING)
        val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw InvalidPasskeyField(if (uv) PRF_UV_TYPE else PRF_NO_UV_TYPE)
        val sizeError = if (uv) PRF_UV_SIZE else PRF_NO_UV_SIZE
        if (text.length > 44) throw InvalidPasskeyField(sizeError)
        val bytes = decodeTransferBytes(text, 32, if (uv) PRF_UV_ENCODING else PRF_NO_UV_ENCODING, sizeError)
        if (bytes.size != 32) { bytes.fill(0); throw InvalidPasskeyField(sizeError) }
        return bytes
    }

    fun validate(value: JsonElement) {
        val obj = value as? JsonObject ?: throw InvalidPasskeyField(PRF_OBJECT)
        if (obj.keys.any { it !in setOf("algorithm", "credWithUV", "credWithoutUV") })
            throw InvalidPasskeyField(PRF_UNKNOWN_FIELD)
        val algorithm = obj["algorithm"] ?: throw InvalidPasskeyField(PRF_ALGORITHM_MISSING)
        if (algorithm != JsonPrimitive("hmac-sha256")) throw InvalidPasskeyField(PRF_ALGORITHM)
        seed(obj, "credWithUV").fill(0)
        seed(obj, "credWithoutUV").fill(0)
    }

    /** Called only for the verified user's selected credential, after the RP/caller check. */
    fun evaluateVerified(material: JsonObject, request: JSONObject, credentialId: String, allow: JSONArray?): JSONObject? {
        fun values(obj: JSONObject, name: String): JSONObject? {
            if (!obj.has(name)) return null
            return requireNotNull(obj.optJSONObject(name)) { "Invalid PRF inputs" }
        }
        val fallback = values(request, "eval")
        val byId = values(request, "evalByCredential")
        if (byId != null) {
            require(allow != null && allow.length() > 0) { "PRF credential map requires allowCredentials" }
            val allowed = (0 until allow.length()).mapNotNull { i ->
                allow.optJSONObject(i)?.takeIf { it.opt("type") == "public-key" }?.opt("id") as? String
            }.mapNotNull(PasskeyCredentialIdCodec::toWebAuthnId).toSet()
            byId.keys().forEach { id ->
                require(id.isNotEmpty() && id.length <= 1364 && '=' !in id && id in allowed) { "Invalid PRF credential ID" }
                decodeUrl(id)
            }
        }
        val webId = requireNotNull(PasskeyCredentialIdCodec.toWebAuthnId(credentialId))
        val selected = byId?.let { values(it, webId) } ?: fallback ?: return null
        val key = seed(material, "credWithUV")
        try {
            val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
            fun derive(name: String): String {
                val encoded = selected.opt(name) as? String ?: throw IllegalArgumentException("Invalid PRF input")
                val input = decodeUrl(encoded)
                val salt = try { MessageDigest.getInstance("SHA-256").run { update(prefix); digest(input) } }
                    finally { input.fill(0) }
                val output = try { mac.doFinal(salt) } finally { salt.fill(0) }
                return try { Base64.getUrlEncoder().withoutPadding().encodeToString(output) } finally { output.fill(0) }
            }
            return JSONObject().put("results", JSONObject().apply {
                put("first", derive("first"))
                if (selected.has("second")) put("second", derive("second"))
            })
        } finally { key.fill(0) }
    }
}
