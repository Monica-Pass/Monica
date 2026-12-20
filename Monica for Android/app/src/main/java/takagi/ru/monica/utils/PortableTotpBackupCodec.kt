package takagi.ru.monica.utils

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import takagi.ru.monica.R
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.security.LocalCipherEnvelope

/** Removes installation-bound encryption from both the TOTP payload and its nested secret fields. */
internal object PortableTotpBackupCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val otpFields = mapOf(
        "secret" to R.string.totp_secret,
        "key" to R.string.totp_secret,
        "pin" to R.string.pin_code,
        "steamSharedSecretBase64" to R.string.steam_key_only_secret_label,
        "steamRevocationCode" to R.string.steam_revocation_code_label,
        "steamIdentitySecret" to R.string.export_option_steam_mafile,
        "steamRawJson" to R.string.import_type_steam_guard_json_label,
    )
    private val maFileFields = mapOf(
        "shared_secret" to R.string.steam_key_only_secret_label,
        "sharedSecret" to R.string.steam_key_only_secret_label,
        "identity_secret" to R.string.export_option_steam_mafile,
        "identitySecret" to R.string.export_option_steam_mafile,
        "revocation_code" to R.string.steam_revocation_code_label,
        "revocationCode" to R.string.steam_revocation_code_label,
    )

    /** Change installation-specific bindings without rebuilding (and truncating) the OTP payload. */
    fun withBindings(payload: String, data: TotpData): String {
        val original = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return json.encodeToString(data)
        return JsonObject(original + mapOf(
            "boundPasswordId" to (data.boundPasswordId?.let(::JsonPrimitive) ?: JsonNull),
            "categoryId" to (data.categoryId?.let(::JsonPrimitive) ?: JsonNull),
            "keepassDatabaseId" to (data.keepassDatabaseId?.let(::JsonPrimitive) ?: JsonNull),
        )).toString()
    }

    fun encode(
        storedItemData: String,
        entryTitle: String,
        decryptIfNeeded: (String) -> String
    ): String {
        fun read(value: String, field: Int? = null): String = PortableSecretExportPolicy.resolve(
            value, entryTitle, R.string.nav_authenticator, field,
        ) { stored ->
            decryptIfNeeded(stored).also { check(LocalCipherEnvelope.format(it) == null) }
        }
        val portablePayload = read(storedItemData)
        if (!portablePayload.trimStart().startsWith('{')) return portablePayload

        fun parseObject(raw: String, field: Int? = null): JsonObject = try {
            json.parseToJsonElement(raw) as? JsonObject ?: throw IllegalArgumentException()
        } catch (error: IllegalArgumentException) {
            throw PortableSecretExportException(entryTitle, error, R.string.nav_authenticator, field)
        }

        fun portableFields(root: JsonObject, fields: Map<String, Int>): JsonObject = JsonObject(root.mapValues { (name, element) ->
            val field = fields[name] ?: return@mapValues element
            if (element !is JsonPrimitive || !element.isString) return@mapValues element
            val value = read(element.content, field)
            if (name == "steamRawJson" && value.trimStart().startsWith('{')) {
                val raw = parseObject(value, field)
                val portable = portableFields(raw, maFileFields)
                if (portable != raw) return@mapValues JsonPrimitive(portable.toString())
            }
            JsonPrimitive(value)
        })
        return portableFields(parseObject(portablePayload), otpFields).toString()
    }
}
