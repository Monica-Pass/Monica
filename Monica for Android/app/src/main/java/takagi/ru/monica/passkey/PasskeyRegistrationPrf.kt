package takagi.ru.monica.passkey

import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject

/** The seed bundle goes to protected storage. Only the WebAuthn client output goes to the RP. */
internal class PasskeyRegistrationPrf private constructor(
    private val blobs: PasskeyBlobs?,
    val clientOutput: JSONObject,
    val verifiedOrigin: String?,
) {
    fun bindTo(signingKey: String): String = blobs?.let { PasskeyBlobMaterial.pack(signingKey, it) } ?: signingKey

    companion object {
        private val random = SecureRandom()

        private fun newSecret(): String {
            val bytes = ByteArray(32)
            return try {
                random.nextBytes(bytes)
                Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            } finally { bytes.fill(0) }
        }

        fun prepare(
            extensions: JSONObject?,
            credentialId: String,
            canStoreSeeds: Boolean,
            verifyCaller: () -> String,
        ): PasskeyRegistrationPrf? {
            if (extensions == null || !extensions.has("prf")) return null
            val prf = extensions.optJSONObject("prf")
                ?: throw CreatePublicKeyCredentialDomException(DataError(), "Invalid PRF inputs")
            if (prf.has("evalByCredential")) throw CreatePublicKeyCredentialDomException(
                NotSupportedError(), "evalByCredential is only supported during authentication"
            )
            val output = JSONObject().put("enabled", canStoreSeeds)
            if (!canStoreSeeds) return PasskeyRegistrationPrf(null, output, null)

            val origin = verifyCaller()
            val seeds = buildJsonObject {
                put("algorithm", "hmac-sha256")
                put("credWithUV", newSecret())
                put("credWithoutUV", newSecret())
            }
            // The same parser and validator used by backup and credential exchange.
            val blobs = PasskeyBlobs.parse(buildJsonObject { put("hmacCredentials", seeds) })
            try {
                PasskeyPrf.evaluateVerified(seeds, prf, credentialId, null)?.let {
                    output.put("results", it.getJSONObject("results"))
                }
            } catch (_: IllegalArgumentException) {
                throw CreatePublicKeyCredentialDomException(DataError(), "Invalid PRF inputs")
            }
            return PasskeyRegistrationPrf(blobs, output, origin)
        }
    }
}
