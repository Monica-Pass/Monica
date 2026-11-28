package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*

class MdbxSecurePayloadTest {
    private fun payload(data: String) = buildJsonObject { put("item_data", data); put("future", Json.parseToJsonElement("90071992547409939999")) }
    private fun row(type: ItemType, data: String) = SecureItem(itemType = type, title = "title", itemData = data)
    @Test fun changedAddressPreservesNestedExtensionAndExactNumber() {
        val original = """{"cardNumber":"123","cardholderName":"A","expiryMonth":"1","expiryYear":"2030","billingAddress":"{\"city\":\"old\",\"future\":90071992547409939999}","thirdParty":null}"""
        val before = row(ItemType.BANK_CARD, original)
        val after = before.copy(itemData = original.replace("\\\"old\\\"", "\\\"new\\\""))
        val result = Json.parseToJsonElement(MdbxSecurePayload.encode(payload(original), before, after, { it })).jsonObject
        val data = Json.parseToJsonElement(result.getValue("item_data").jsonPrimitive.content).jsonObject
        assertEquals(JsonNull, data["thirdParty"])
        val address = Json.parseToJsonElement(data.getValue("billingAddress").jsonPrimitive.content).jsonObject
        assertEquals("new", address.getValue("city").jsonPrimitive.content)
        assertEquals("90071992547409939999", address.getValue("future").jsonPrimitive.content)
        assertEquals(payload(original)["future"], result["future"])
    }
    @Test fun unchangedSaveKeepsRawItemDataAndMissingDefaults() {
        val original = """{"content":"note","foreign":{"x":null}}"""
        val before = row(ItemType.NOTE, original)
        val normalized = before.copy(itemData = """{"content":"note","tags":[],"isMarkdown":false,"customFields":[]}""")
        assertEquals(payload(original), Json.parseToJsonElement(MdbxSecurePayload.encode(payload(original), before, normalized, { it })))
    }
    @Test fun legacyPlainNoteRemainsEditable() {
        val before = row(ItemType.NOTE, "legacy text")
        val after = before.copy(itemData = """{"content":"changed"}""")
        val result = Json.parseToJsonElement(MdbxSecurePayload.encode(payload(before.itemData), before, after, { it })).jsonObject
        assertEquals("changed", Json.parseToJsonElement(result.getValue("item_data").jsonPrimitive.content).jsonObject.getValue("content").jsonPrimitive.content)
    }
    @Test fun newTotpDoesNotExportLocalForeignKeysAndCanRemoveBinding() {
        val before = row(ItemType.TOTP, """{"secret":"SYNTHETIC","boundPasswordId":42,"categoryId":7}""")
        val created = Json.parseToJsonElement(MdbxSecurePayload.encode(null, null, before, { it })).jsonObject
        val data = Json.parseToJsonElement(created.getValue("item_data").jsonPrimitive.content).jsonObject
        assertFalse(data.containsKey("boundPasswordId")); assertFalse(data.containsKey("categoryId"))
        val source = JsonObject(payload(before.itemData) + ("bound_password_entry_id" to JsonPrimitive("native-id")))
        val removed = Json.parseToJsonElement(MdbxSecurePayload.encode(source, before, before, { it }, bindingChanged = true)).jsonObject
        assertEquals(JsonNull, removed["bound_password_entry_id"])
    }
}
