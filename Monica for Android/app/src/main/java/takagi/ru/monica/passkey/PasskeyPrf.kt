package takagi.ru.monica.passkey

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
    class InvalidMaterial : IllegalArgumentException("Unsupported or incomplete Passkey PRF material")

    private fun decodeUrl(text: String): ByteArray {
        val bytes = Base64.getUrlDecoder().decode(text)
        require(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) == text.trimEnd('='))
        return bytes
    }

    private fun seed(obj: JsonObject, name: String): ByteArray {
        val value = (obj[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (value == null || value.length !in 43..44) throw InvalidMaterial()
        val bytes = try { decodeUrl(value) } catch (_: IllegalArgumentException) { throw InvalidMaterial() }
        if (bytes.size != 32) { bytes.fill(0); throw InvalidMaterial() }
        return bytes
    }

    fun validate(value: JsonElement) {
        val obj = value as? JsonObject ?: throw InvalidMaterial()
        if (obj.keys != setOf("algorithm", "credWithUV", "credWithoutUV") ||
            obj["algorithm"] != JsonPrimitive("hmac-sha256")) throw InvalidMaterial()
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
