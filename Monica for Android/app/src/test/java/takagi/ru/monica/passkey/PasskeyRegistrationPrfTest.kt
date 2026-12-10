package takagi.ru.monica.passkey

import android.app.Application
import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.credentialexchange.CxfCredentialCodec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PasskeyRegistrationPrfTest {
    private val id = "AQID"
    private val eval = JSONObject("""{"eval":{"first":"","second":"AP-A"}}""")
    private fun create(prf: JSONObject = JSONObject()) =
        requireNotNull(PasskeyRegistrationPrf.prepare(JSONObject().put("prf", prf), id, true) { "https://example.com" })
    private fun material(reg: PasskeyRegistrationPrf) =
        requireNotNull(PasskeyBlobMaterial.unpack(reg.bindTo("key"))).blobs.fields.getValue("hmacCredentials").jsonObject

    @Test fun capabilityProbeAllocatesTwoIndependentSecretsPerCredential() {
        val a = create()
        val b = create()
        assertEquals(setOf("enabled"), a.clientOutput.keys().asSequence().toSet())
        assertTrue(a.clientOutput.getBoolean("enabled"))
        val secrets = listOf(a, b).map(::material).flatMap {
            PasskeyPrf.validate(it)
            assertEquals("hmac-sha256", it.getValue("algorithm").jsonPrimitive.content)
            listOf("credWithUV", "credWithoutUV").map { name -> it.getValue(name).jsonPrimitive.content }
        }
        assertEquals(4, secrets.distinct().size)
        assertTrue(secrets.all { it.length == 43 && Base64.getUrlDecoder().decode(it).size == 32 })
    }

    @Test fun noRequestOrUnsupportedDestinationDoesNotCreateSecrets() {
        for (extensions in listOf(null, JSONObject(), JSONObject("""{"credProps":true,"hmac-secret":true}"""))) {
            assertNull(PasskeyRegistrationPrf.prepare(extensions, id, true) { error("Unexpected origin check") })
        }
        val unsupported = requireNotNull(PasskeyRegistrationPrf.prepare(JSONObject().put("prf", eval), id, false) {
            error("No PRF should be evaluated")
        })
        assertFalse(unsupported.clientOutput.getBoolean("enabled"))
        assertEquals(1, unsupported.clientOutput.length())
        assertEquals("key", unsupported.bindTo("key"))
    }

    @Test fun invalidRegistrationInputsAndUnverifiedCallerCannotProduceResults() {
        val byId = assertThrows(CreatePublicKeyCredentialDomException::class.java) {
            create(JSONObject("""{"evalByCredential":{}}"""))
        }
        assertTrue(byId.domError is NotSupportedError)
        for (bad in listOf("""{"prf":true}""", """{"prf":{"eval":{"second":"AA"}}}""",
            """{"prf":{"eval":{"first":"$$"}}}""")) {
            val error = assertThrows(CreatePublicKeyCredentialDomException::class.java) {
                PasskeyRegistrationPrf.prepare(JSONObject(bad), id, true) { "https://example.com" }
            }
            assertTrue(error.domError is DataError)
        }
        assertThrows(SecurityException::class.java) {
            PasskeyRegistrationPrf.prepare(JSONObject().put("prf", eval), id, true) { throw SecurityException() }
        }
    }

    @Test fun registerBackupExchangeAndGetDeriveTheSameTwoOutputs() {
        val reg = create(eval)
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val key = Base64.getEncoder().encodeToString(pair.private.encoded)
        val packed = reg.bindTo(key)
        val normalize = PasskeyPrivateKeySupport::exportPkcs8Base64
        assertSame(PasskeyBackupPortabilityPolicy.ExportDecision.EncryptionRequired,
            PasskeyBackupPortabilityPolicy.prepareExport(false, "ref", { error("Plaintext export resolved the key") }, normalize))
        val exported = PasskeyBackupPortabilityPolicy.prepareExport(true, "ref", { packed }, normalize)
            as PasskeyBackupPortabilityPolicy.ExportDecision.Ready
        val restored = PasskeyBackupPortabilityPolicy.prepareRestore(exported.privateKeyMaterial, { it }, normalize)
        val parts = requireNotNull(PasskeyBlobMaterial.unpack(restored.privateKeyMaterial))
        assertEquals(key, parts.key)
        val entry = CxfCredentialCodec.Passkey(id, "example.com", "alice", "Alice", "BA",
            CxfCredentialCodec.base64Url(pair.private.encoded), -7, CxfCredentialCodec.base64Url(pair.public.encoded), blobs = parts.blobs)
        val item = CxfCredentialCodec.Item("1", "Test", passkeys = listOf(entry), createdAt = 1700000000000L)
        val wire = CxfCredentialCodec.encode(listOf(item), "Synthetic", setOf("passkey"))
        val imported = CxfCredentialCodec.decode(wire).items.single().passkeys.single()
        val seeds = imported.blobs!!.fields.getValue("hmacCredentials").jsonObject
        assertTrue("Both PRF secrets must survive", seeds == material(reg))
        // Independently precomputed SHA-256("WebAuthn PRF" || 0x00 || input) for empty and 00 ff 80.
        fun expected(hash: String): String = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(Base64.getUrlDecoder().decode(seeds.getValue("credWithUV").jsonPrimitive.content), "HmacSHA256"))
            CxfCredentialCodec.base64Url(doFinal(Base64.getDecoder().decode(hash)))
        }
        val byId = JSONObject().put("evalByCredential", JSONObject().put(id, eval.getJSONObject("eval")))
        val allow = JSONArray().put(JSONObject().put("type", "public-key").put("id", id))
        val get = requireNotNull(PasskeyPrf.evaluateVerified(seeds, byId, id, allow))
        for (result in listOf(reg.clientOutput, get)) {
            val values = result.getJSONObject("results")
            assertEquals(expected("an5ksqo0ySc2FDoGL6FJr/G9i7P37m80aIVIH5QUo9M="), values.getString("first"))
            assertEquals(expected("xNLFE6BS+raTG1RC/0g2n5/S6pE6lXn0HQ+1TRmM41k="), values.getString("second"))
        }
        assertFalse(get.has("enabled"))
        assertEquals(setOf("enabled", "results"), reg.clientOutput.keys().asSequence().toSet())
    }
}
