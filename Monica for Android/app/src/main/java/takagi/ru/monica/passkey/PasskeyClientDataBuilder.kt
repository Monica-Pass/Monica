package takagi.ru.monica.passkey

import org.json.JSONObject
import java.security.MessageDigest

/**
 * Builds WebAuthn CollectedClientData JSON and its SHA-256 hash consistently across
 * software passkey authentication and creation ceremonies.
 */
internal object PasskeyClientDataBuilder {

    data class Result(
        val clientDataJson: String,
        val clientDataJsonBytes: ByteArray,
        val clientDataHash: ByteArray,
        val hasAndroidPackageName: Boolean,
    )

    fun build(
        type: String,
        challenge: String,
        origin: String,
        callingPackageName: String?,
        hasDelegatedOrigin: Boolean,
        suppliedClientDataHash: ByteArray?,
    ): Result {
        val isSuppliedHashFlow = suppliedClientDataHash != null
        // Delegated web origins and browser-supplied clientDataHash flows represent web origins,
        // not native Android app origins; omit androidPackageName to match WebAuthn / browser behavior.
        val includeAndroidPackageName = !isSuppliedHashFlow && !hasDelegatedOrigin && !callingPackageName.isNullOrBlank()
        // When Monica constructs and hashes clientDataJSON itself (native apps or delegated origins
        // without a supplied clientDataHash), include crossOrigin=false per WebAuthn.
        val includeCrossOrigin = !isSuppliedHashFlow
        val json = JSONObject().apply {
            put("type", type)
            put("challenge", challenge)
            put("origin", origin)
            if (includeAndroidPackageName) {
                put("androidPackageName", callingPackageName)
            }
            if (includeCrossOrigin) {
                put("crossOrigin", false)
            }
        }.toString().replace("\\/", "/")
        val bytes = json.toByteArray(Charsets.UTF_8)
        val hash = suppliedClientDataHash?.copyOf()
            ?: MessageDigest.getInstance("SHA-256").digest(bytes)
        return Result(
            clientDataJson = json,
            clientDataJsonBytes = bytes,
            clientDataHash = hash,
            hasAndroidPackageName = includeAndroidPackageName,
        )
    }
}
