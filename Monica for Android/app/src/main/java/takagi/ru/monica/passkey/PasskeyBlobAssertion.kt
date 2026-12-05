package takagi.ru.monica.passkey

import org.json.JSONObject
import takagi.ru.monica.passkey.hardware.cbor
import java.util.Base64

/** Inputs from the selected platform option, after user verification and RP origin authorization. */
internal class PasskeyBlobAssertion private constructor(
    val signedExtensions: ByteArray,
    val clientResults: JSONObject,
) {
    companion object {
        val empty get() = PasskeyBlobAssertion(byteArrayOf(), JSONObject())

        fun blobsRequested(extensions: JSONObject?) = extensions?.let {
            it.opt("getCredBlob") == true || it.has("largeBlob")
        } == true

        fun read(extensions: JSONObject, blobs: PasskeyBlobs): PasskeyBlobAssertion {
            val results = JSONObject()
            val credential = if (extensions.opt("getCredBlob") == true) blobs.credentialBytes() else null
            // CTAP authenticator extension output belongs in the signed CBOR map.
            val signed = credential?.let { cbor { map { "credBlob" to it } } } ?: byteArrayOf()
            credential?.let { results.put("getCredBlob", Base64.getUrlEncoder().withoutPadding().encodeToString(it)) }
            extensions.optJSONObject("largeBlob")?.takeIf { "largeBlob" in blobs.fields || "credBlob" in blobs.fields }?.let { request ->
                require(!request.has("support") && !(request.has("write") && request.has("read"))) {
                    "Invalid largeBlob assertion request"
                }
                if (request.has("write")) {
                    // Imported state is read-only; never acknowledge a write that did not persist.
                    results.put("largeBlob", JSONObject().put("written", false))
                } else if (request.opt("read") == true) {
                    val bytes = blobs.largeBytes()
                    results.put("largeBlob", JSONObject().apply {
                        if (bytes != null) put("blob", Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
                    })
                }
            }
            return PasskeyBlobAssertion(signed, results)
        }
    }
}
