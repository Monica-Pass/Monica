package takagi.ru.monica.repository

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.*
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.*

/** Payload ownership lives in the Android adapter; the engine stores generic JSON. */
internal object MdbxSecurePayload {
    private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun type(item: SecureItem): String = when (item.itemType) {
        ItemType.NOTE -> "note"
        ItemType.TOTP -> "totp"
        ItemType.BANK_CARD -> "card"
        ItemType.DOCUMENT -> "document-ref"
        ItemType.BILLING_ADDRESS -> "billing-address"
        ItemType.PAYMENT_ACCOUNT -> "payment-account"
        else -> error("Unsupported MDBX secure item")
    }

    private fun <T> project(serializer: KSerializer<T>, raw: String): JsonObject =
        codec.encodeToJsonElement(serializer, codec.decodeFromString(serializer, raw)).jsonObject

    fun itemProjection(type: ItemType, raw: String): JsonObject {
        val projected = when (type) {
            ItemType.NOTE -> noteProjection(raw)
            ItemType.TOTP -> project(TotpData.serializer(), raw)
            ItemType.BANK_CARD -> project(BankCardData.serializer(), raw)
            ItemType.DOCUMENT -> project(DocumentData.serializer(), raw)
            ItemType.BILLING_ADDRESS -> project(BillingAddressData.serializer(), raw)
            ItemType.PAYMENT_ACCOUNT -> project(PaymentAccountData.serializer(), raw)
            else -> error("Unsupported MDBX secure item")
        }
        // A serialized address is still structured data with its own unknown fields.
        val address = projected["billingAddress"]?.jsonPrimitive?.contentOrNull
        return if (address.isNullOrEmpty()) projected else JsonObject(projected +
            ("billingAddress" to project(BillingAddress.serializer(), address)))
    }

    private fun noteProjection(raw: String): JsonObject {
        val parsed = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
        return if (parsed is JsonObject) project(NoteData.serializer(), raw)
        else codec.encodeToJsonElement(NoteData.serializer(), NoteData(content = raw)).jsonObject
    }

    private fun itemSource(type: ItemType, raw: String): JsonObject {
        val parsed = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
        val source = (parsed as? JsonObject) ?: if (type == ItemType.NOTE) noteProjection(raw)
            else error("Unsupported MDBX item data")
        val address = (source["billingAddress"] as? JsonPrimitive)?.contentOrNull
        return if (address.isNullOrEmpty()) source else JsonObject(source +
            ("billingAddress" to Json.parseToJsonElement(address)))
    }

    private fun storedItem(source: JsonObject): String {
        val address = source["billingAddress"]
        return if (address !is JsonObject) source.toString() else
            JsonObject(source + ("billingAddress" to JsonPrimitive(address.toString()))).toString()
    }

    /** Local foreign keys never identify an object in another client. */
    fun portableProjection(type: ItemType, raw: String): JsonObject {
        val result = itemProjection(type, raw)
        return if (type == ItemType.TOTP) JsonObject(result - setOf("boundPasswordId", "categoryId", "keepassDatabaseId")) else result
    }

    fun encode(source: JsonObject?, before: SecureItem?, requested: SecureItem,
        decrypt: (String) -> String, boundPasswordId: String? = null, bindingChanged: Boolean = false): String {
        val values = source?.toMutableMap() ?: mutableMapOf()
        fun patch(key: String, previous: Any?, value: JsonElement, requestedValue: Any?) {
            if (before == null || previous != requestedValue) values[key] = value
        }
        patch("notes", before?.notes, JsonPrimitive(requested.notes), requested.notes)
        patch("is_favorite", before?.isFavorite, JsonPrimitive(requested.isFavorite), requested.isFavorite)
        patch("sort_order", before?.sortOrder, JsonPrimitive(requested.sortOrder), requested.sortOrder)
        patch("is_archived", before?.isArchived, JsonPrimitive(requested.isArchived), requested.isArchived)
        val newData = decrypt(requested.itemData)
        val oldData = before?.let { decrypt(it.itemData) }
        if (oldData == null) values["item_data"] = JsonPrimitive(storedItem(portableProjection(requested.itemType, newData)))
        else {
            val originalData = (source?.get("item_data") as? JsonPrimitive)?.contentOrNull
                ?: error("Unsupported MDBX item data")
            val oldProjection = portableProjection(requested.itemType, oldData)
            val newProjection = portableProjection(requested.itemType, newData)
            if (oldProjection != newProjection) {
                val merged = requireNotNull(MdbxLosslessPatch.apply(itemSource(requested.itemType, originalData), oldProjection, newProjection)).jsonObject
                values["item_data"] = JsonPrimitive(storedItem(merged))
            }
        }
        if (before == null) {
            values["kind"] = JsonPrimitive(requested.itemType.name.lowercase())
            values["created_at"] = JsonPrimitive(requested.createdAt.time)
        }
        if (bindingChanged || before == null) values["bound_password_entry_id"] = boundPasswordId?.let(::JsonPrimitive) ?: JsonNull
        // Local image paths and Room IDs are projection metadata, never cross-client identity.
        return JsonObject(values).toString()
    }

    fun decode(source: JsonObject, base: SecureItem, encrypt: (String) -> String): SecureItem {
        fun string(key: String): String = when (val value = source[key]) {
            null, JsonNull -> ""
            is JsonPrimitive -> { require(value.isString); value.content }
            else -> error("Unsupported MDBX field type")
        }
        fun bool(key: String) = source[key]?.jsonPrimitive?.booleanOrNull ?: false
        require(source["kind"] == null || string("kind") == base.itemType.name.lowercase())
        require(!bool("bitwarden_mode") && !bool("keepass_mode")) { "MDBX object has another owner" }
        val data = string("item_data")
        itemProjection(base.itemType, data) // Fail closed on unsupported field shapes/enum values.
        return base.copy(notes = string("notes"), itemData = if (base.itemType == ItemType.NOTE) data else encrypt(data),
            isFavorite = bool("is_favorite"), isArchived = bool("is_archived"),
            sortOrder = source["sort_order"]?.jsonPrimitive?.intOrNull ?: 0)
    }
}
