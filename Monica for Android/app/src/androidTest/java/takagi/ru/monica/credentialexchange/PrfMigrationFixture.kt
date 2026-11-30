package takagi.ru.monica.credentialexchange

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.json.JSONObject
import org.junit.Assert.*
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Public synthetic RP fixture. The ciphertext was made before import with Python
 * hashlib/hmac + AESGCM, independently of Monica. first is a 32-byte raw input. */
internal object PrfMigrationFixture {
    const val material = """{"algorithm":"hmac-sha256","credWithUV":"AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8","credWithoutUV":"QEFCQ0RFRkdISUpLTE1OT1BRUlNUVVZXWFlaW1xdXl8"}"""
    const val blobFields = """"credBlob":"AP_-","largeBlob":{"uncompressedSize":5,"data":"y0jNyckHAA"}"""
    val combined get() = Json.parseToJsonElement("""{"hmacCredentials":$material,$blobFields}""").jsonObject
    val prfOnly get() = Json.parseToJsonElement("""{"hmacCredentials":$material}""").jsonObject

    fun request(id: String) = JSONObject().put("eval", JSONObject().put("first", ""))
        .put("evalByCredential", JSONObject().put(id, JSONObject().put("first", "oKGio6SlpqeoqaqrrK2ur7CxsrO0tba3uLm6u7y9vr8").put("second", "")))

    fun verifyResults(prf: JSONObject) {
        val results = prf.getJSONObject("results")
        assertEquals(1, prf.length())
        assertEquals(2, results.length())
        assertEquals("SL7OONb8mzsRO8wpQgyw9XXCWKg9NzMMJS_1R32uQZo", results.getString("second"))
        val decoder = Base64.getUrlDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(decoder.decode(results.getString("first")), "AES"),
            GCMParameterSpec(128, ByteArray(12) { it.toByte() }))
        cipher.updateAAD("rp.monica.test".toByteArray())
        assertEquals("Before transfer: a readable vault.", String(cipher.doFinal(decoder.decode("ICnOl_YOr44-wY1IZio6_TWak2RxpktpGV6KeUZqyQ9qb1pe6xnocVbNztLkugfgfpE")), Charsets.UTF_8))
    }
}
