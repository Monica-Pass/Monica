package takagi.ru.monica.transfer

import kotlinx.serialization.json.*
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.CustomFieldBackupEntry

/** Conversion exports use the same typed v1 decoder as the editor, with native hierarchy. */
internal object MdbxConversionLogin {
    fun decode(entry: MdbxStoredVaultEntry, databaseId: Long, id: Long, security: SecurityManager):
        Pair<PasswordEntry, List<CustomFieldBackupEntry>> {
        val reference = requireNotNull(MdbxNativeReference.decode(entry.nativeRef))
        require(reference.databaseId == databaseId && reference.schema == 1 && reference.type == "login")
        val envelope = MdbxLoginPayload.read(entry.payloadJson)
        require(!envelope.wrapped || envelope.root.keys.all { it in setOf("data", "kind", "monica_entry_id", "monica_password_encoding") })
        if (envelope.wrapped) {
            val data = envelope.root.getValue("data").jsonObject
            require(data["entry"] == null || data.keys.all { it in setOf("entry", "customFields") }) {
                "Wrapper extensions require a native backup"
            }
        }
        val json = MdbxLoginPayload.exportView(entry.payloadJson)
        for (key in listOf("is_favorite", "is_archived", "is_deleted", "bitwarden_mode", "keepass_mode")) {
            val value = json[key]
            require(value == null || value == JsonNull || value == JsonPrimitive(true) || value == JsonPrimitive(false))
        }
        for (key in listOf("created_at", "updated_at", "deleted_at", "sort_order")) {
            val value = json[key]
            require(value == null || value == JsonNull ||
                (value is JsonPrimitive && !value.isString && value.longOrNull != null))
        }
        json["sort_order"]?.takeUnless { it == JsonNull }?.jsonPrimitive?.longOrNull?.let {
            require(it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        }
        // Unsupported extensions remain intact in the native source. Conversion must not silently drop them.
        require(json.all { (key, value) -> key in representedKeys ||
            (key in setOf("bound_note_room_id", "bound_note_entry_id") &&
                (value == JsonNull || value == JsonPrimitive("") || value == JsonPrimitive(0))) })
        require(listOf("username", "password", "password_plain", "website", "ssh_key_data").any(json::containsKey))
        val detail = MdbxNativeObjectDetail(MdbxNativeObjectSummary(reference.objectId,
            reference.collectionId, "login", entry.title, 1u, reference.revision), json.toString(), emptyList())
        val legacy = !envelope.wrapped && json["kind"] == JsonPrimitive("password") &&
            (json["room_id"] as? JsonPrimitive)?.longOrNull != null &&
            (json["monica_entry_id"] as? JsonPrimitive)?.contentOrNull?.let {
                it.startsWith("password:") && mdbx2PhysicalEntryId(reference.vaultId, it) == reference.objectId
            } == true
        val decrypt: (String) -> String = if (legacy) security::decryptDataIfMonicaCiphertext else { value -> value }
        val decoded = MdbxPasswordEditorPayload.decode(detail,
            PasswordEntry(id = id, title = entry.title, website = "", username = "", password = ""),
            Mdbx2VaultSessionExecutor.rootProjectId(reference.vaultId), security::encryptData, decrypt)
            .let { value -> value.copy(id = id, mdbxDatabaseId = databaseId, replicaGroupId = entry.entryId,
                isDeleted = entry.deleted,
                updatedAt = json["updated_at"]?.takeUnless { it == JsonNull }?.jsonPrimitive?.longOrNull?.let { java.util.Date(it) } ?: value.updatedAt) }
        (json["custom_fields"] as? JsonArray)?.forEach {
            require(it.jsonObject.keys.all { key -> key in setOf("title", "value", "is_protected", "sort_order", "sortOrder") })
        }
        val fields = MdbxPasswordEditorPayload.fields(detail, id).map {
            CustomFieldBackupEntry(it.title, if (it.isProtected) decrypt(it.value) else it.value, it.isProtected)
        }
        return decoded to fields
    }

    private val representedKeys = setOf("id", "title", "kind", "room_id", "monica_entry_id", "monica_password_encoding",
        "mdbx_database_id", "mdbxDatabaseId", "mdbx_folder_id", "mdbxFolderId", "category_id", "categoryId", "replicaGroupId",
        "username", "password", "password_plain", "website", "notes", "app_package_name", "app_name", "custom_fields",
        "authenticator_key", "login_type", "sso_provider", "ssh_key_data", "passkey_bindings", "password_group_id", "wifi_metadata",
        "email", "phone", "address_line", "city", "state", "zip_code", "country", "credit_card_number_plain", "credit_card_holder",
        "credit_card_expiry", "credit_card_cvv_plain", "created_at", "updated_at", "is_favorite", "sort_order", "is_deleted",
        "deleted_at", "is_archived", "bitwarden_mode", "keepass_mode")
}
