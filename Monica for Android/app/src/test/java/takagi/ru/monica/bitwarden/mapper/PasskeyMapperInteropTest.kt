package takagi.ru.monica.bitwarden.mapper

import java.security.KeyPairGenerator
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.CipherLoginApiData
import takagi.ru.monica.bitwarden.api.CipherLoginFido2CredentialApiData
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.passkey.PasskeyCredentialIdCodec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class PasskeyMapperInteropTest {
    private val mapper = PasskeyMapper()
    private val registeredId = "sPRk4p1Z8GKaHlkk_iwpSRZ5B9HeqPZNWg5optdhDfI"
    private fun row(key: String, algorithm: Int = -7, notes: String = "") = PasskeyEntry(
        credentialId = registeredId, rpId = "example.com", rpName = "Example", userId = "dXNlcg",
        userName = "account", userDisplayName = "Account", privateKeyAlias = key, publicKey = "",
        publicKeyAlgorithm = algorithm, notes = notes, signCount = 0xffffffffL)

    @Test fun supportedCurvesPreservePrivateKeysIdsCountersAndNotesAcrossNativeMapping() {
        for ((bits, cose, signatureName) in listOf(Triple(256, -7, "SHA256withECDSA"), Triple(384, -35, "SHA384withECDSA"))) {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(bits)
            val original = generator.generateKeyPair()
            for (notes in listOf("", "  ", "before---after", " 中文\r\n---\r\nnotes ")) {
                var item = row(Base64.getEncoder().encodeToString(original.private.encoded), cose, notes)
                repeat(3) {
                    val request = mapper.toCreateRequest(item, null)
                    assertEquals(notes, request.notes)
                    assertEquals("4294967295", request.login!!.fido2Credentials!!.single().counter)
                    item = mapper.fromCipherResponse(CipherApiResponse(id = "synthetic", name = request.name,
                        notes = request.notes, login = request.login), 1)
                    assertEquals("P-$bits", request.login!!.fido2Credentials!!.single().keyCurve)
                    assertEquals(cose, item.publicKeyAlgorithm)
                    assertEquals(notes, item.notes)
                    assertEquals(registeredId, PasskeyCredentialIdCodec.toWebAuthnId(item.credentialId))
                    assertArrayEquals(original.private.encoded, Base64.getDecoder().decode(item.privateKeyAlias))
                    assertEquals(0xffffffffL, item.signCount)
                }
                val restored = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(item.privateKeyAlias)))
                val message = "registered key regression".toByteArray()
                val signature = Signature.getInstance(signatureName).run { initSign(restored); update(message); sign() }
                assertTrue(Signature.getInstance(signatureName).run { initVerify(original.public); update(message); verify(signature) })
            }
        }
    }

    @Test fun legacyRsaRemainsReadableWithoutWritingItAsAnEcCredential() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val legacy = CipherLoginFido2CredentialApiData(
            credentialId = registeredId, rpId = "example.com", keyAlgorithm = "RSA", keyCurve = "P-256",
            keyValue = Base64.getEncoder().encodeToString(pair.private.encoded), counter = "4294967295"
        )
        val cipher = CipherApiResponse(id = "legacy-rsa", name = "Example", notes = "  legacy---note ",
            login = CipherLoginApiData(fido2Credentials = listOf(legacy)))
        val item = mapper.fromCipherResponse(cipher, 1)
        assertEquals(-257, item.publicKeyAlgorithm)
        assertEquals(registeredId, PasskeyCredentialIdCodec.toWebAuthnId(item.credentialId))
        assertEquals(0xffffffffL, item.signCount)
        assertEquals(cipher.notes, item.notes)
        val bytes = Base64.getDecoder().decode(item.privateKeyAlias)
        assertArrayEquals(pair.private.encoded, bytes)
        val restored = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes))
        val message = "legacy mapping".toByteArray()
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(restored)
        signer.update(message)
        val signed = signer.sign()
        signer.initVerify(pair.public)
        signer.update(message)
        assertTrue(signer.verify(signed))
        assertThrows(NoSuchElementException::class.java) { mapper.toCreateRequest(item, null) }
    }

    @Test fun nonExportableLegacyReferenceRetainsRecoveryMetadataAndExactUserNotes() {
        val item = row("old-device-keystore-alias", notes = "  existing---note\n ")
        val request = mapper.toCreateRequest(item, null)
        assertNull(request.login!!.fido2Credentials)
        val returned = mapper.fromCipherResponse(CipherApiResponse(id = "legacy", name = request.name,
            notes = request.notes, login = request.login), 1)
        assertEquals(item.credentialId, returned.credentialId)
        assertEquals(item.userId, returned.userId)
        assertEquals(item.notes, returned.notes)
        assertEquals("REFERENCE", returned.syncStatus)
    }
}
