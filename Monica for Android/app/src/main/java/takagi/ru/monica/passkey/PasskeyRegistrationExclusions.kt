package takagi.ru.monica.passkey

import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import java.net.IDN
import java.util.Base64
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal object PasskeyRegistrationExclusions {
    /** Consult the final website request only after user verification, before generating a key. */
    suspend fun check(request: JSONObject, rpId: String, registeredIds: suspend (List<String>) -> List<String>) {
        if (!request.has("excludeCredentials")) return
        fun malformed(): Nothing = throw CreatePublicKeyCredentialDomException(DataError(), "Invalid excludeCredentials")
        val list = request.opt("excludeCredentials") as? JSONArray ?: malformed()
        val excluded = buildSet {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: malformed()
                if (item.opt("type") != "public-key") continue
                val id = item.opt("id") as? String ?: malformed()
                val bytes = try { Base64.getUrlDecoder().decode(id) } catch (_: IllegalArgumentException) { malformed() }
                val canonical = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
                if (bytes.isEmpty() || canonical != id.trimEnd('=')) malformed()
                add(canonical)
            }
        }
        if (excluded.isEmpty()) return
        val ascii = requireNotNull(PasskeyRpIdNormalizer.normalize(rpId))
        val rpIds = listOf(ascii, IDN.toUnicode(ascii).lowercase(Locale.ROOT)).distinct()
        if (registeredIds(rpIds).any { PasskeyCredentialIdCodec.toWebAuthnId(it) in excluded }) {
            throw CreatePublicKeyCredentialDomException(InvalidStateError(), "An excluded credential is already registered")
        }
    }
}
