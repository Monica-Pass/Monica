package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.service.BitwardenWireJson

/** Shared interpretation of the supported v1 login envelopes; never used to replace native JSON. */
internal object MdbxLoginPayload {
    data class Envelope(val root: JsonObject, val source: JsonObject, val wrapped: Boolean)

    fun read(payload: String): Envelope {
        val root = BitwardenWireJson.parseObject(payload, MdbxAutofillReader.MAX_PAYLOAD_BYTES)
        val data = root["data"] as? JsonObject
        val entry = data?.get("entry") as? JsonObject ?: data?.takeIf { "id" in it }
        val source = entry ?: root
        require(root["schema"] == null && source["schema"] == null) { "Unsupported MDBX login schema" }
        require(entry == null || listOf("username", "password", "password_plain", "passwordPlain", "website").none(root::containsKey))
        for (container in listOf(root, source)) {
            val encoding = container["monica_password_encoding"]
            require(encoding == null || encoding == JsonNull || encoding == JsonPrimitive("") || encoding == JsonPrimitive("plaintext-v1"))
        }
        val fields = alias(source, "custom_fields", "customFields")
        val outerFields = if (entry != null) data?.get("customFields") else null
        require(fields == null || outerFields == null || fields == outerFields)
        val normalized = source.toMutableMap()
        (fields ?: outerFields)?.let { normalized["custom_fields"] = it }
        return Envelope(root, JsonObject(normalized), entry != null)
    }

    fun alias(value: JsonObject, key: String, other: String): JsonElement? {
        require(value[key] == null || value[other] == null || value[key] == value[other]) { "Conflicting MDBX field aliases" }
        return value[key] ?: value[other]
    }

    /** Canonical view only. Unknown properties remain available for the export loss check. */
    fun exportView(payload: String): JsonObject {
        val envelope = read(payload)
        val result = envelope.source.toMutableMap()
        aliases.forEach { (canonical, camel) ->
            alias(envelope.source, canonical, camel)?.let { result[canonical] = it }
            result.remove(camel)
        }
        if (envelope.wrapped && result["login_type"] == JsonPrimitive(0)) result["login_type"] = JsonPrimitive("PASSWORD")
        if (result.containsKey("custom_fields") && result["custom_fields"] != JsonNull) {
            val fields = result.getValue("custom_fields") as? JsonArray ?: error("Unsupported MDBX custom fields")
            result["custom_fields"] = JsonArray(fields.map { raw ->
                val field = raw.jsonObject
                val title = alias(field, "title", "label")
                require(title is JsonPrimitive && title.isString)
                val protected = alias(field, "is_protected", "isProtected") ?: JsonPrimitive(false)
                require(protected == JsonPrimitive(true) || protected == JsonPrimitive(false))
                val value = field["value"]
                require(value is JsonPrimitive && value.isString)
                JsonObject(field.filterKeys { it !in setOf("label", "isProtected") } +
                    mapOf("title" to title, "is_protected" to protected))
            })
        }
        return JsonObject(result)
    }

    private val aliases = mapOf(
        "password_plain" to "passwordPlain", "custom_fields" to "customFields", "login_type" to "loginType",
        "app_package_name" to "appPackageName", "app_name" to "appName", "authenticator_key" to "authenticatorKey",
        "address_line" to "addressLine", "zip_code" to "zipCode", "credit_card_number_plain" to "creditCardNumberPlain",
        "credit_card_holder" to "creditCardHolder", "credit_card_expiry" to "creditCardExpiry", "credit_card_cvv_plain" to "creditCardCvvPlain",
        "is_archived" to "isArchived", "is_deleted" to "isDeleted", "is_favorite" to "isFavorite", "sort_order" to "sortOrder",
        "created_at" to "createdAt", "updated_at" to "updatedAt", "deleted_at" to "deletedAt", "password_group_id" to "passwordGroupId",
        "sso_provider" to "ssoProvider", "ssh_key_data" to "sshKeyData", "passkey_bindings" to "passkeyBindings", "wifi_metadata" to "wifiMetadata")
}
