package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.*
import takagi.ru.monica.bitwarden.crypto.*
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenSealedCipherTest {
    private val fixtures by lazy { Json.parseToJsonElement(requireNotNull(javaClass.getResource("/bitwarden-modern/official-vectors.json")).readText()).jsonObject }
    private val revision = "2026-12-08T00:00:00.000Z"
    private fun key() = Crypto.SymmetricCryptoKey(ByteArray(32) { it.toByte() }, ByteArray(32) { (it + 32).toByte() })
    private fun source(data: JsonElement, type: Int = 2) = buildJsonObject {
        put("id", "record"); put("type", type); put("data", data); put("revisionDate", revision)
        put("favorite", false); put("reprompt", 0); put("edit", true)
    }
    private fun note() = Json.parseToJsonElement("""{"version":"1","content":{"name":"Original","notes":"Note body","typeData":{"type":"secureNote","secureNoteType":0},"fields":[],"passwordHistory":[]}}""").jsonObject
    private fun request(projection: CipherApiResponse, key: Crypto.SymmetricCryptoKey, name: String = "Updated") = CipherUpdateRequest(
        type = projection.type, name = Crypto.encryptString(name, key), notes = projection.notes,
        login = projection.login, card = projection.card, identity = projection.identity, sshKey = projection.sshKey,
        secureNote = projection.secureNote, fields = projection.fields, favorite = projection.favorite,
        lastKnownRevisionDate = projection.revisionDate
    )
    private fun response(request: JsonObject) = JsonObject(request + mapOf("id" to JsonPrimitive("record"), "revisionDate" to JsonPrimitive(revision)))
    private fun opened(source: JsonObject, wrapping: Crypto.SymmetricCryptoKey): Map<*, *> {
        val container = Json.parseToJsonElement(source.getValue("data").jsonPrimitive.content).jsonObject
        val cek = Crypto.decryptSymmetricKey(container.getValue("wrapped_cek").jsonPrimitive.content, wrapping)
        assertEquals(setOf(4L), cek.operations)
        try {
            val plaintext = BitwardenCose.open(Base64.getDecoder().decode(container.getValue("envelope").jsonPrimitive.content), cek, document = true).bytes
            return try { BitwardenCbor.decode(plaintext) as Map<*, *> } finally { plaintext.fill(0) }
        } finally { cek.clear() }
    }

    @Test fun bothPinnedOfficialFullSealedVectorsAreReadable() {
        for (value in fixtures.getValue("sealed").jsonArray) {
            val vector = value.jsonObject
            val key = BitwardenKeyCodec.decode(Base64.getDecoder().decode(vector.getValue("key").jsonPrimitive.content))
            try {
                val wire = source(vector.getValue("data"))
                val cipher = BitwardenCipherDocument.decode(wire)
                assertTrue(BitwardenCipherDocument.canProject(cipher))
                val projected = BitwardenCipherDocument.project(cipher, key)
                assertEquals("Test Cipher", Crypto.decryptToString(requireNotNull(projected.name), key))
                assertEquals("Some notes", Crypto.decryptToString(requireNotNull(projected.notes), key))
                assertEquals(wire, projected.sourceDocument)
                assertNull(projected.data)
                BitwardenCipherFieldValidator.validate(projected, key)
            } finally { key.clear() }
        }
    }

    @Test fun editRetainsSealedFormatAndUsesFreshDecryptOnlyContentKey() {
        val key = key()
        try {
            val wire = source(BitwardenSealedCipher.seal(note(), key))
            val original = wire.toString()
            val projected = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(wire), key)
            val update = BitwardenCipherDocument.update(wire, request(projected, key), key)
            val second = BitwardenCipherDocument.update(wire, request(projected, key), key)
            assertNotEquals(update["data"], second["data"])
            assertTrue(update["name"] == JsonNull)
            assertTrue(update["secureNote"] == JsonNull)
            assertEquals(revision, update["lastKnownRevisionDate"]?.jsonPrimitive?.content)
            assertEquals("Updated", (opened(update, key)["content"] as Map<*, *>)["name"])
            val readBack = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(response(update)), key)
            assertEquals("Updated", Crypto.decryptToString(requireNotNull(readBack.name), key))
            assertEquals("Note body", Crypto.decryptToString(requireNotNull(readBack.notes), key))
            assertEquals(original, wire.toString())
            assertTrue(BitwardenCipherDocument.confirms(update, response(update).let { JsonObject(it.filterValues { v -> v != JsonNull }) }))
        } finally { key.clear() }
    }

    @Test fun allFiveSupportedTypesReadEditAndKeepOfficialLoginFeatures() {
        val types = mapOf("LOGIN" to 1, "SECURE_NOTE" to 2, "CARD" to 3, "IDENTITY" to 4, "SSH_KEY" to 5)
        val key = key()
        try {
            for (entry in fixtures.getValue("documents").jsonArray) {
                val vector = entry.jsonObject
                val type = types[vector.getValue("kind").jsonPrimitive.content] ?: continue
                val cek = BitwardenKeyCodec.decode(Base64.getDecoder().decode(vector.getValue("key").jsonPrimitive.content))
                val wire = try { source(JsonPrimitive(buildJsonObject {
                    put("format_version", 1); put("wrapped_cek", Crypto.wrapSymmetricKey(cek, key)); put("envelope", vector.getValue("envelope"))
                }.toString()), type) } finally { cek.clear() }
                val projected = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(wire), key)
                BitwardenCipherFieldValidator.validate(projected, key)
                val updated = BitwardenCipherDocument.update(wire, request(projected, key), key)
                val roundTrip = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(response(updated)), key)
                assertEquals("Updated", Crypto.decryptToString(requireNotNull(roundTrip.name), key))
                val content = opened(updated, key)["content"] as Map<*, *>
                if (type == 1) {
                    val login = content["typeData"] as Map<*, *>
                    assertEquals(true, login["autofillOnPageLoad"])
                    assertEquals(false, login["httpAuthenticationEnabled"])
                    val fido = (login["fido2Credentials"] as List<*>).single() as Map<*, *>
                    assertEquals(42L, fido["counter"])
                    assertEquals(true, fido["discoverable"])
                    assertEquals("key-value-base64", fido["keyValue"])
                    assertEquals(1, (content["passwordHistory"] as List<*>).size)
                }
            }
        } finally { key.clear() }
    }

    @Test fun unknownObjectAndArrayMetadataSurvivesAnOrdinaryEdit() {
        val key = key()
        try {
            val content = note().getValue("content").jsonObject
            val blob = JsonObject(note() + mapOf("futureRoot" to JsonPrimitive("root"), "content" to JsonObject(content + mapOf(
                "futureContent" to buildJsonObject { put("mode", 19) },
                "typeData" to JsonObject(content.getValue("typeData").jsonObject + ("futureNote" to JsonPrimitive(true))),
                "fields" to JsonArray(listOf(buildJsonObject { put("name", "Custom"); put("value", "value"); put("type", 0); put("futureField", "keep") }))
            ))))
            val wire = source(BitwardenSealedCipher.seal(blob, key))
            val projected = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(wire), key)
            val updated = BitwardenCipherDocument.update(wire, request(projected, key), key)
            val document = opened(updated, key)
            assertEquals("root", document["futureRoot"])
            val saved = document["content"] as Map<*, *>
            assertEquals(19L, (saved["futureContent"] as Map<*, *>)["mode"])
            assertEquals(true, (saved["typeData"] as Map<*, *>)["futureNote"])
            assertEquals("keep", ((saved["fields"] as List<*>).single() as Map<*, *>)["futureField"])
            assertThrows(Exception::class.java) {
                BitwardenCipherDocument.update(wire, request(projected, key).copy(fields = emptyList()), key)
            }
            assertThrows(Exception::class.java) { BitwardenSealedCipher.exportDocument(BitwardenCipherDocument.decode(wire), key) }
        } finally { key.clear() }
    }

    @Test fun mismatchedTypesPartialViewsMixedFormatsAndFutureVersionsAreBlocked() {
        val key = key()
        try {
            val wire = source(BitwardenSealedCipher.seal(note(), key))
            for (invalid in listOf(
                JsonObject(wire + ("partialData" to JsonPrimitive("restricted"))),
                JsonObject(wire + ("name" to JsonPrimitive(Crypto.encryptString("conflicting", key))))
            )) {
                val cipher = BitwardenCipherDocument.decode(invalid)
                assertFalse(BitwardenCipherDocument.canProject(cipher))
                assertThrows(Exception::class.java) { BitwardenCipherDocument.project(cipher, key) }
            }
            assertThrows(Exception::class.java) {
                BitwardenCipherDocument.project(BitwardenCipherDocument.decode(JsonObject(wire + ("type" to JsonPrimitive(1)))), key)
            }
            val future = source(BitwardenSealedCipher.seal(JsonObject(note() + ("version" to JsonPrimitive("2"))), key))
            assertThrows(Exception::class.java) { BitwardenCipherDocument.project(BitwardenCipherDocument.decode(future), key) }
            val projected = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(wire), key)
            assertThrows(Exception::class.java) {
                BitwardenCipherDocument.update(wire, request(projected, key).copy(lastKnownRevisionDate = "2026-12-07T00:00:00Z"), key)
            }
            assertFalse(folderCopyDocumentIsSafe(wire))
        } finally { key.clear() }
    }

    @Test fun contentKeyAlgorithmNamespaceAndKeyIdAreIndependentlyBound() {
        val key = key()
        try {
            val wire = source(BitwardenSealedCipher.seal(note(), key))
            val envelope = Json.parseToJsonElement(wire.getValue("data").jsonPrimitive.content).jsonObject
            val tree = BitwardenCbor.decode(Base64.getDecoder().decode(envelope.getValue("envelope").jsonPrimitive.content)) as List<*>
            val header = BitwardenCbor.decode(tree[0] as ByteArray) as Map<*, *>
            for ((field, value) in listOf(-80002L to 3L, -80001L to 2L, 1L to BitwardenCose.XAES, 4L to ByteArray(16), 3L to BitwardenCose.TEXT)) {
                val changed = BitwardenCbor.encode(listOf(BitwardenCbor.encode(header.toMutableMap().apply { this[field] = value }), tree[1], tree[2]))
                val invalid = source(JsonPrimitive(JsonObject(envelope + ("envelope" to JsonPrimitive(Base64.getEncoder().encodeToString(changed)))).toString()))
                assertThrows(Exception::class.java) { BitwardenCipherDocument.project(BitwardenCipherDocument.decode(invalid), key) }
            }
        } finally { key.clear() }
    }
}
