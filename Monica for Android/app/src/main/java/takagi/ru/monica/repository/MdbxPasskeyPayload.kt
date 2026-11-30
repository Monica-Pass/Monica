package takagi.ru.monica.repository

import takagi.ru.monica.passkey.PasskeyBlobs

import takagi.ru.monica.passkey.PasskeyBlobMaterial

import kotlinx.serialization.json.*
import takagi.ru.monica.data.PasskeyEntry

/** The adapter changes known values only. Native extensions never pass through org.json. */
internal object MdbxPasskeyPayload {
    private const val EXTENSIONS = "fido2_extensions"
    fun material(key: String, extensions: JsonElement?): String = if (extensions == null) key else
        PasskeyBlobMaterial.pack(key, PasskeyBlobs.parse(requireNotNull(extensions as? JsonObject) { "Invalid MDBX Passkey extensions" }))
    fun material(payload: org.json.JSONObject): String = material(payload.getString("private_key_alias"),
        if (payload.has(EXTENSIONS)) Json.parseToJsonElement(payload.getJSONObject(EXTENSIONS).toString()) else null)
    fun putMaterial(payload: org.json.JSONObject, value: String) {
        val parts = PasskeyBlobMaterial.unpack(value)
        payload.put("private_key_alias", parts?.key ?: value)
        parts?.let { payload.put(EXTENSIONS, org.json.JSONObject(it.blobs.fields.toString())) }
    }

    fun known(entry: PasskeyEntry, resolveKey: (String) -> String): JsonObject = buildJsonObject {
        put("credential_id", entry.credentialId); put("rp_id", entry.rpId); put("rp_name", entry.rpName)
        put("user_id", entry.userId); put("user_name", entry.userName); put("user_display_name", entry.userDisplayName)
        put("public_key_algorithm", entry.publicKeyAlgorithm); put("public_key", entry.publicKey)
        val material = resolveKey(entry.privateKeyAlias)
        val parts = PasskeyBlobMaterial.unpack(material)
        put("private_key_alias", parts?.key ?: material)
        parts?.let { put(EXTENSIONS, it.blobs.fields) }
        put("transports", entry.transports)
        put("aaguid", entry.aaguid); put("sign_count", entry.signCount)
        put("backup_eligible", entry.backupEligible?.let(::JsonPrimitive) ?: JsonNull)
        put("backup_state", entry.backupState?.let(::JsonPrimitive) ?: JsonNull)
        put("notes", entry.notes); put("passkey_mode", entry.passkeyMode)
        put("created_at", entry.createdAt); put("last_used_at", entry.lastUsedAt); put("use_count", entry.useCount)
        put("icon_url", entry.iconUrl?.let(::JsonPrimitive) ?: JsonNull)
        put("is_discoverable", entry.isDiscoverable); put("is_user_verification_required", entry.isUserVerificationRequired)
    }
    fun encode(source: JsonObject?, before: PasskeyEntry?, requested: PasskeyEntry,
        resolveKey: (String) -> String, boundPasswordId: String?, bindingChanged: Boolean): String {
        val next = known(requested, resolveKey)
        val old = before?.let { known(it, resolveKey) }
        if (old != null) {
            listOf("credential_id", "rp_id", "user_id", "public_key_algorithm", "public_key", "private_key_alias", EXTENSIONS).forEach {
                require(old[it] == next[it]) { "Passkey identity/key cannot be changed by metadata editing" }
            }
        }
        val result = if (old == null) next.toMutableMap() else
            requireNotNull(MdbxLosslessPatch.apply(source, old, next)).jsonObject.toMutableMap()
        if (before == null) { result["kind"] = JsonPrimitive("passkey"); result["key_status"] = JsonPrimitive("portable") }
        if (before == null || bindingChanged) result["bound_password_entry_id"] = boundPasswordId?.let(::JsonPrimitive) ?: JsonNull
        return JsonObject(result).toString()
    }
    fun decode(source: JsonObject, base: PasskeyEntry): PasskeyEntry {
        fun string(key: String, default: String = ""): String = when (val v = source[key]) {
            null, JsonNull -> default
            is JsonPrimitive -> { require(v.isString); v.content }
            else -> error("Unsupported MDBX Passkey field")
        }
        fun long(key: String, default: Long = 0): Long = when (val v = source[key]) {
            null, JsonNull -> default
            is JsonPrimitive -> requireNotNull(v.longOrNull)
            else -> error("Unsupported MDBX Passkey number")
        }
        fun bool(key: String, default: Boolean? = null): Boolean? = when (val v = source[key]) {
            null, JsonNull -> default
            is JsonPrimitive -> requireNotNull(v.booleanOrNull)
            else -> error("Unsupported MDBX Passkey flag")
        }
        require(source["kind"] == null || string("kind") == "passkey")
        require(string("credential_id").isNotBlank() && string("rp_id").isNotBlank())
        val count = long("use_count"); require(count in 0..Int.MAX_VALUE.toLong())
        val algorithm = long("public_key_algorithm", -7); require(algorithm in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        return base.copy(credentialId = string("credential_id"), rpId = string("rp_id"), rpName = string("rp_name"),
            userId = string("user_id"), userName = string("user_name"), userDisplayName = string("user_display_name"),
            publicKeyAlgorithm = algorithm.toInt(), publicKey = string("public_key"), privateKeyAlias = material(string("private_key_alias"), source[EXTENSIONS]),
            transports = string("transports", "internal"), aaguid = string("aaguid"), signCount = long("sign_count"),
            backupEligible = bool("backup_eligible"), backupState = bool("backup_state"), notes = string("notes"),
            passkeyMode = string("passkey_mode", PasskeyEntry.MODE_LEGACY), createdAt = long("created_at", base.createdAt),
            lastUsedAt = long("last_used_at"), useCount = count.toInt(), iconUrl = string("icon_url").takeIf { it.isNotEmpty() },
            isDiscoverable = bool("is_discoverable", true)!!, isUserVerificationRequired = bool("is_user_verification_required", true)!!)
    }
}
