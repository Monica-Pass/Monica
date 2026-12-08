package takagi.ru.monica.bitwarden

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.crypto.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto
import java.util.Base64
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenModernCryptoTest {
    private val fixtures by lazy { Json.parseToJsonElement(requireNotNull(javaClass.getResource("/bitwarden-modern/official-vectors.json")).readText()).jsonObject }
    private fun bytes(value: String) = Base64.getDecoder().decode(value)
    private fun legacy() = Crypto.SymmetricCryptoKey(ByteArray(32) { it.toByte() }, ByteArray(32) { (it + 32).toByte() })
    private fun modern(algorithm: Long) = Crypto.SymmetricCryptoKey(ByteArray(32) { it.toByte() }, byteArrayOf(), algorithm, ByteArray(16) { it.toByte() })
    private fun rejected(block: () -> Unit) { assertThrows(Exception::class.java, block) }

    @Test fun officialXchachaEncrypt0Vector() {
        val key = modern(BitwardenCose.XCHACHA)
        try {
            val opened = BitwardenCose.open(bytes(fixtures.getValue("xchacha").jsonPrimitive.content), key)
            try {
                assertEquals(BitwardenCose.OCTETS, opened.contentType)
                assertEquals("Message test vector", opened.bytes.toString(Charsets.UTF_8))
            } finally { opened.bytes.fill(0) }
        } finally { key.clear() }
    }

    @Test fun officialC2spXaesVectorsExerciseBothCmacBranches() {
        for ((byte, aad, hex) in listOf(
            Triple(1, "", "ce546ef63c9cc60765923609b33a9a1974e96e52daf2fcf7075e2271"),
            Triple(3, "c2sp.org/XAES-256-GCM", "986ec1832593df5443a179437fd083bf3fdb41abd740a21f71eb769d")
        )) {
            val key = ByteArray(32) { byte.toByte() }
            val nonce = "ABCDEFGHIJKLMNOPQRSTUVWX".toByteArray()
            val ciphertext = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            assertArrayEquals(ciphertext, BitwardenCose.aes(BitwardenCose.XAES, Cipher.ENCRYPT_MODE, key, nonce, "XAES-256-GCM".toByteArray(), aad.toByteArray()))
            assertEquals("XAES-256-GCM", BitwardenCose.decryptAead(BitwardenCose.XAES, key, nonce, ciphertext, aad.toByteArray()).toString(Charsets.UTF_8))
            rejected { BitwardenCose.decryptAead(BitwardenCose.XAES, key, nonce, ciphertext, "wrong".toByteArray()) }
            key.fill(0)
        }
    }

    @Test fun officialType7CbcVectorAuthenticatesAndLegacyWritesStayType2() {
        val key = legacy()
        try {
            val encoded = fixtures.getValue("cbcText").jsonPrimitive.content
            assertEquals("Type 7 AES-256-CBC-HMAC test vector", Crypto.decryptToString(encoded, key))
            assertTrue(Crypto.encryptString("updated", key).startsWith("2."))
            val tree = BitwardenCbor.decode(bytes(encoded.substringAfter('.'))) as List<*>
            val header = (BitwardenCbor.decode(tree[0] as ByteArray) as Map<*, *>).toMutableMap()
            header[3L] = BitwardenCose.OCTETS
            rejected { BitwardenCose.open(BitwardenCbor.encode(listOf(BitwardenCbor.encode(header), tree[1], tree[2])), key) }
        } finally { key.clear() }
    }

    @Test fun officialTypedKeyEncodingRoundTripsWithoutLosingTypeOrPermissions() {
        val encoded = fixtures.getValue("xaesKey").jsonPrimitive.content
        val key = BitwardenKeyCodec.decode(bytes(encoded))
        try {
            assertEquals(BitwardenCose.XAES, key.algorithm)
            assertEquals(setOf(3L, 4L), key.operations)
            assertEquals(encoded, Base64.getEncoder().encodeToString(key.toEncoded()))
            val copy = key.copyOwned()
            val stored = BitwardenKeyCodec.storageEncryptionPart(key)
            val restored = BitwardenKeyCodec.fromStorageParts(stored, byteArrayOf())
            try { assertEquals(key, copy); assertEquals(key, restored); copy.clear(); assertEquals(key, restored) }
            finally { stored.fill(0); restored.clear() }
            assertFalse(key.toString().contains("0, 1, 2"))
        } finally { key.clear() }
    }

    @Test fun textBinaryAndWrappedKeysRoundTripUnderBothModernAlgorithms() {
        for (algorithm in listOf(BitwardenCose.XCHACHA, BitwardenCose.XAES)) {
            val parent = modern(algorithm)
            for (value in listOf("", "密码\u0000é", "x".repeat(32), "x".repeat(65))) {
                val encoded = Crypto.encryptString(value, parent)
                assertTrue(encoded.startsWith("7."))
                assertEquals(value, Crypto.decryptToString(encoded, parent))
            }
            for (item in listOf(legacy(), modern(BitwardenCose.XAES), modern(BitwardenCose.XCHACHA))) {
                try {
                    val wrapper = Crypto.wrapSymmetricKey(item, parent)
                    val recovered = Crypto.decryptSymmetricKey(wrapper, parent)
                    try { assertEquals(item, recovered) } finally { recovered.clear() }
                    rejected { Crypto.decryptToString(wrapper, parent) }
                } finally { item.clear() }
            }
            val blob = byteArrayOf(0, -1, 2)
            assertArrayEquals(blob, Crypto.decrypt(Crypto.encrypt(blob, parent), parent))
            rejected { Crypto.decryptToString(Crypto.encrypt(blob, parent), parent) }
            rejected { Crypto.decryptSymmetricKey(Crypto.encryptString("not a key", parent), parent) }
            parent.clear()
        }
    }

    @Test fun legacyWrappingKeyCanUnwrapAnOfficialTypedKey() {
        val parent = legacy(); val key = modern(BitwardenCose.XAES)
        try {
            val recovered = Crypto.decryptSymmetricKey(Crypto.wrapSymmetricKey(key, parent), parent)
            try { assertEquals(key, recovered) } finally { recovered.clear() }
        } finally { parent.clear(); key.clear() }
    }

    @Test fun officialSealedDocumentVectorsDecryptWithMatchingTypedContentKeys() {
        val vectors = fixtures.getValue("documents").jsonArray
        assertTrue(vectors.size >= 5)
        for (entry in vectors) {
            val vector = entry.jsonObject
            val key = BitwardenKeyCodec.decode(bytes(vector.getValue("key").jsonPrimitive.content))
            try {
                val opened = BitwardenCose.open(bytes(vector.getValue("envelope").jsonPrimitive.content), key, document = true)
                try {
                    val document = BitwardenCbor.decode(opened.bytes) as Map<*, *>
                    assertEquals("1", document["version"])
                    val content = document["content"] as Map<*, *>
                    assertTrue((content["name"] as String).startsWith("Test "))
                    assertNotNull(content["typeData"])
                } finally { opened.bytes.fill(0) }
            } finally { key.clear() }
        }
    }

    @Test fun mismatchedKeyAlgorithmIdNonceTagOrProtectedHeaderCannotDecrypt() {
        for (algorithm in listOf(BitwardenCose.XCHACHA, BitwardenCose.XAES)) {
            val key = modern(algorithm)
            try {
                val encoded = bytes(Crypto.encryptString("secret", key).substringAfter('.'))
                val tree = BitwardenCbor.decode(encoded) as List<*>
                val protected = tree[0] as ByteArray
                val header = BitwardenCbor.decode(protected) as Map<*, *>
                for ((label, value) in listOf(1L to 3L, 4L to ByteArray(16) { 9 }, 3L to BitwardenCose.LEGACY_KEY, 2L to listOf(999L), -80002L to 2L)) {
                    val mutated = header.toMutableMap().apply { this[label] = value }
                    rejected { BitwardenCose.open(BitwardenCbor.encode(listOf(BitwardenCbor.encode(mutated), tree[1], tree[2])), key) }
                }
                for (index in 0 until minOf(8, encoded.size)) rejected { BitwardenCose.open(encoded.copyOf(index), key) }
                rejected { BitwardenCose.open(encoded + 0, key) }
                rejected { BitwardenCose.open(BitwardenCbor.encode(listOf(protected, mapOf(5L to ByteArray(23)), tree[2])), key) }
                val corrupt = (tree[2] as ByteArray).copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
                rejected { BitwardenCose.open(BitwardenCbor.encode(listOf(protected, tree[1], corrupt)), key) }
                val wrong = key.copyOwned().also { it.encKey[0] = 99 }
                try { rejected { BitwardenCose.open(encoded, wrong) } } finally { wrong.clear() }
                val decryptOnly = key.copy(operations = setOf(4L))
                rejected { Crypto.encryptString("forbidden", decryptOnly) }
            } finally { key.clear() }
        }
    }

    @Test fun malformedCborAndKeyShapesFailClosed() {
        for (value in listOf(byteArrayOf(0xa2.toByte(), 1, 1, 1, 2), byteArrayOf(0x9f.toByte(), 0xff.toByte()),
            byteArrayOf(0x7a, 0x7f, 0x7f, 0x7f, 0x7f), byteArrayOf(0x62, 0xc3.toByte(), 0x28),
            ByteArray(30) { 0x81.toByte() } + 0, byteArrayOf(0x00, 0x00))) rejected { BitwardenCbor.decode(value) }
        rejected { BitwardenKeyCodec.decode(ByteArray(32)) }
        rejected { BitwardenKeyCodec.decode(ByteArray(65)) }
        rejected { BitwardenCose.unpad(byteArrayOf(1, 3, 2)) }
        val key = modern(BitwardenCose.XAES)
        val data = BitwardenCbor.decode(BitwardenKeyCodec.encodeCose(key)) as Map<*, *>
        try {
            for ((field, value) in listOf(1L to 2L, 3L to 999L, 2L to ByteArray(15), 4L to listOf(3L, 3L), -1L to ByteArray(31))) {
                rejected { BitwardenKeyCodec.decodeCose(BitwardenCbor.encode(data.toMutableMap().apply { this[field] = value })) }
            }
        } finally { BitwardenCbor.wipe(data); key.clear() }
    }

    @Test fun modernKeysPersistAndWrapLegacyStreamingAttachments() {
        for (algorithm in listOf(BitwardenCose.XAES, BitwardenCose.XCHACHA)) {
            val key = modern(algorithm)
            try {
                val stored = BitwardenKeyCodec.storageEncryptionBase64(key)
                val restored = BitwardenKeyCodec.fromStorageBase64(stored, "")
                try {
                    assertEquals(key, restored)
                    val attachment = takagi.ru.monica.attachments.crypto.BitwardenAttachmentCrypto.generateAndWrapAttachmentKey(restored)
                    try {
                        val unwrapped = takagi.ru.monica.attachments.crypto.BitwardenAttachmentCrypto.unwrapAttachmentKey(attachment.second, key)
                        try { assertEquals(attachment.first, unwrapped); assertTrue(unwrapped.isLegacy) }
                        finally { unwrapped.clear() }
                    } finally { attachment.first.clear() }
                    val fields = listOf(takagi.ru.monica.bitwarden.api.CipherFieldApiData(
                        name = Crypto.encryptString("custom", key), value = Crypto.encryptString("retained", key), type = 1))
                    val projected = takagi.ru.monica.bitwarden.service.BitwardenCustomFieldRecovery.inspect(fields, restored)
                    assertTrue(projected.unreadableIndexes.isEmpty())
                    assertEquals(fields, projected.readableFields)
                } finally { restored.clear() }
            } finally { key.clear() }
        }
    }

    /** Optional public synthetic output for the separately implemented interoperability reader. */
    @Test fun independentReaderSamplesUseRealWriters() {
        val samples = JsonArray(listOf(2L, BitwardenCose.XCHACHA, BitwardenCose.XAES).map { algorithm ->
            val key = if (algorithm == 2L) legacy() else modern(algorithm)
            try {
                val document = Json.parseToJsonElement("""{"version":"1","content":{"name":"Interop 密码","notes":"Synthetic","typeData":{"type":"secureNote","secureNoteType":0},"fields":[],"passwordHistory":[]}}""").jsonObject
                val text = Crypto.encryptString("Interop 密码", key)
                assertEquals("Interop 密码", Crypto.decryptToString(text, key))
                buildJsonObject {
                    put("key", Base64.getEncoder().encodeToString(key.toEncoded()))
                    put("text", text); put("expectedText", "Interop 密码")
                    put("sealed", takagi.ru.monica.bitwarden.service.BitwardenSealedCipher.seal(document, key))
                    put("expectedDocument", document)
                }
            } finally { key.clear() }
        })
        System.getProperty("monica.modern.interop.output")?.let { path ->
            java.io.File(path).writeText(samples.toString())
        }
    }
}
