package takagi.ru.monica.credentialexchange

import takagi.ru.monica.passkey.decodeTransferBytes
import takagi.ru.monica.passkey.PasskeyBlobs

import kotlinx.serialization.json.*
import java.util.Base64
import java.util.UUID

/** CXF 1.0, August 14 2025. No Android, storage, or network side effects. */
object CxfCredentialCodec {
    const val MAX_DOCUMENT_CHARS = 32 * 1024 * 1024
    private const val MAX_ITEMS = 50_000
    private val json = Json { ignoreUnknownKeys = true }

    enum class FieldProblem { OBJECT, UNKNOWN_FIELD, BOOLEAN, STRING, BASE64, LIMIT, MISSING, UINT, DEFLATE, TRUNCATED, TRAILING, SIZE_MISMATCH, DICTIONARY, BATCH_LIMIT, ALGORITHM, SEED_SIZE, INVALID, EMPTY, TARGET_UNSUPPORTED }

    enum class SkipReason(val field: String = "", val problem: FieldProblem? = null, val limit: Int = 0) {
        UNSUPPORTED_CREDENTIAL, UNSUPPORTED_TOTP, INVALID_CREDENTIAL,
        PASSKEY_PAYMENT, PRIVATE_KEY, NONZERO_COUNTER,
        BW_RS256("RS256", FieldProblem.TARGET_UNSUPPORTED), BW_EDDSA("EdDSA", FieldProblem.TARGET_UNSUPPORTED),
        BW_OTHER_ALGORITHM("COSE ≠ ES256", FieldProblem.TARGET_UNSUPPORTED),
        BW_PRF("PRF", FieldProblem.TARGET_UNSUPPORTED), BW_CRED("credBlob", FieldProblem.TARGET_UNSUPPORTED),
        BW_LARGE("largeBlob", FieldProblem.TARGET_UNSUPPORTED), BW_PRF_CRED("PRF / credBlob", FieldProblem.TARGET_UNSUPPORTED),
        BW_PRF_LARGE("PRF / largeBlob", FieldProblem.TARGET_UNSUPPORTED), BW_CRED_LARGE("credBlob / largeBlob", FieldProblem.TARGET_UNSUPPORTED),
        BW_PRF_CRED_LARGE("PRF / credBlob / largeBlob", FieldProblem.TARGET_UNSUPPORTED),
        LEGACY_HMAC_SECRET("hmacSecret", FieldProblem.UNKNOWN_FIELD),
        RP_INVALID("rpId", FieldProblem.INVALID),
        ID_EMPTY("credentialId", FieldProblem.EMPTY),
        HANDLE_EMPTY("userHandle", FieldProblem.EMPTY),
        KEY_EMPTY("key", FieldProblem.EMPTY),
        ID_MISSING("credentialId", FieldProblem.MISSING),
        ID_TYPE("credentialId", FieldProblem.STRING),
        ID_ENCODING("credentialId", FieldProblem.BASE64),
        ID_LIMIT("credentialId", FieldProblem.LIMIT, 1023),
        HANDLE_MISSING("userHandle", FieldProblem.MISSING),
        HANDLE_TYPE("userHandle", FieldProblem.STRING),
        HANDLE_ENCODING("userHandle", FieldProblem.BASE64),
        HANDLE_LIMIT("userHandle", FieldProblem.LIMIT, 64),
        KEY_MISSING("key", FieldProblem.MISSING),
        KEY_TYPE("key", FieldProblem.STRING),
        KEY_ENCODING("key", FieldProblem.BASE64),
        KEY_LIMIT("key", FieldProblem.LIMIT, 16384),
        RP_MISSING("rpId", FieldProblem.MISSING),
        RP_TYPE("rpId", FieldProblem.STRING),
        USERNAME_MISSING("username", FieldProblem.MISSING),
        USERNAME_TYPE("username", FieldProblem.STRING),
        DISPLAY_MISSING("userDisplayName", FieldProblem.MISSING),
        DISPLAY_TYPE("userDisplayName", FieldProblem.STRING),
        EXT_OBJECT("fido2Extensions", FieldProblem.OBJECT),
        EXT_UNKNOWN_FIELD("fido2Extensions", FieldProblem.UNKNOWN_FIELD),
        PAYMENT_BOOLEAN("payments", FieldProblem.BOOLEAN),
        CRED_TYPE("credBlob", FieldProblem.STRING),
        CRED_ENCODING("credBlob", FieldProblem.BASE64),
        CRED_LIMIT("credBlob", FieldProblem.LIMIT, 255),
        LARGE_OBJECT("largeBlob", FieldProblem.OBJECT),
        LARGE_UNKNOWN_FIELD("largeBlob", FieldProblem.UNKNOWN_FIELD),
        LARGE_SIZE_MISSING("largeBlob.uncompressedSize", FieldProblem.MISSING),
        LARGE_SIZE_INVALID("largeBlob.uncompressedSize", FieldProblem.UINT),
        LARGE_SIZE_LIMIT("largeBlob.uncompressedSize", FieldProblem.LIMIT, 65536),
        LARGE_DATA_MISSING("largeBlob.data", FieldProblem.MISSING),
        LARGE_DATA_TYPE("largeBlob.data", FieldProblem.STRING),
        LARGE_DATA_ENCODING("largeBlob.data", FieldProblem.BASE64),
        LARGE_DATA_LIMIT("largeBlob.data", FieldProblem.LIMIT, 65664),
        LARGE_CORRUPT("largeBlob.data", FieldProblem.DEFLATE),
        LARGE_TRUNCATED("largeBlob.data", FieldProblem.TRUNCATED),
        LARGE_TRAILING("largeBlob.data", FieldProblem.TRAILING),
        LARGE_SIZE_MISMATCH("largeBlob", FieldProblem.SIZE_MISMATCH),
        LARGE_DICTIONARY("largeBlob.data", FieldProblem.DICTIONARY),
        LARGE_BATCH_LIMIT("largeBlob", FieldProblem.BATCH_LIMIT),
        PRF_OBJECT("hmacCredentials", FieldProblem.OBJECT),
        PRF_UNKNOWN_FIELD("hmacCredentials", FieldProblem.UNKNOWN_FIELD),
        PRF_ALGORITHM_MISSING("hmacCredentials.algorithm", FieldProblem.MISSING),
        PRF_ALGORITHM("hmacCredentials.algorithm", FieldProblem.ALGORITHM),
        PRF_UV_MISSING("credWithUV", FieldProblem.MISSING),
        PRF_UV_TYPE("credWithUV", FieldProblem.STRING),
        PRF_UV_ENCODING("credWithUV", FieldProblem.BASE64),
        PRF_UV_SIZE("credWithUV", FieldProblem.SEED_SIZE),
        PRF_NO_UV_MISSING("credWithoutUV", FieldProblem.MISSING),
        PRF_NO_UV_TYPE("credWithoutUV", FieldProblem.STRING),
        PRF_NO_UV_ENCODING("credWithoutUV", FieldProblem.BASE64),
        PRF_NO_UV_SIZE("credWithoutUV", FieldProblem.SEED_SIZE),
    }

    data class Login(val username: String, val password: String) {
        override fun toString() = "Login(<redacted>)"
    }

    data class Passkey(
        val credentialId: String,
        val rpId: String,
        val username: String,
        val userDisplayName: String,
        val userHandle: String,
        val key: String,
        val algorithm: Int,
        val publicKey: String,
        val signCount: Long = 0,
        val blobs: PasskeyBlobs? = null,
    ) {
        override fun toString() = "Passkey(<redacted>)"
    }

    data class Item(
        val id: String,
        val title: String,
        val urls: List<String> = emptyList(),
        val logins: List<Login> = emptyList(),
        val passkeys: List<Passkey> = emptyList(),
        val notes: String = "",
        val createdAt: Long,
        val modifiedAt: Long = createdAt,
        val favorite: Boolean = false,
        val androidApps: JsonArray = JsonArray(emptyList()),
        // Export-only supplemental TOTP. Import capabilities remain explicitly limited.
        val totp: CxfTotpExport? = null,
    ) {
        override fun toString() = "Item(<redacted>, logins=${logins.size}, passkeys=${passkeys.size})"
    }

    data class Decoded(val items: List<Item>, val skipped: Map<SkipReason, Int>) {
        val passwordCount get() = items.sumOf { it.logins.size }
        val passkeyCount get() = items.sumOf { it.passkeys.size }
        val skippedCount get() = skipped.values.sum()
    }

    class InvalidDocument : IllegalArgumentException("Invalid or unsupported CXF document")

    fun decode(document: String, nowMillis: Long = System.currentTimeMillis()): Decoded {
        if (document.length > MAX_DOCUMENT_CHARS) throw InvalidDocument()
        val root = try { json.parseToJsonElement(document) as? JsonObject } catch (_: Exception) { null }
            ?: throw InvalidDocument()
        val version = root["version"] as? JsonObject ?: throw InvalidDocument()
        if (version.unsignedNumber("major") != 1L ||
            version.unsignedNumber("minor")?.let { it in 0..255 } != true) throw InvalidDocument()
        if (root.textOrNull("exporterRpId") == null || root.textOrNull("exporterDisplayName") == null ||
            root.unsignedNumber("timestamp") == null) throw InvalidDocument()
        val accounts = root["accounts"] as? JsonArray ?: throw InvalidDocument()
        val items = mutableListOf<Item>()
        val skipped = mutableMapOf<SkipReason, Int>()
        fun skip(reason: SkipReason) { skipped[reason] = (skipped[reason] ?: 0) + 1 }
        var visited = 0
        var remainingBlobBytes = MAX_DOCUMENT_CHARS.toLong()
        for (accountElement in accounts) {
            val account = accountElement as? JsonObject ?: throw InvalidDocument()
            if (!account.hasEntityId() || account.textOrNull("username") == null ||
                account.textOrNull("email") == null || account["collections"] !is JsonArray) throw InvalidDocument()
            val accountItems = account["items"] as? JsonArray ?: throw InvalidDocument()
            for (element in accountItems) {
                if (++visited > MAX_ITEMS) throw InvalidDocument()
                val source = element as? JsonObject
                val credentials = source?.get("credentials") as? JsonArray
                if (source == null || credentials == null || !source.hasEntityId() || source.textOrNull("title") == null) {
                    skip(SkipReason.INVALID_CREDENTIAL)
                    continue
                }
                val logins = mutableListOf<Login>()
                val passkeys = mutableListOf<Passkey>()
                val notes = mutableListOf<String>()
                for (credentialElement in credentials) {
                    val credential = credentialElement as? JsonObject
                    if (credential == null) {
                        skip(SkipReason.INVALID_CREDENTIAL)
                        continue
                    }
                    when (credential.textOrNull("type")) {
                        "basic-auth" -> {
                            val username = credential.editableValue("username", "string")
                            val password = credential.editableValue("password", "concealed-string")
                            if (("username" in credential && username == null) ||
                                ("password" in credential && password == null) ||
                                (username == null && password == null)) skip(SkipReason.INVALID_CREDENTIAL)
                            else logins += Login(username.orEmpty(), password.orEmpty())
                        }
                        "note" -> credential.editableValue("content", "string")?.let(notes::add)
                        "passkey" -> {
                            // Losing an hmac-secret / PRF seed can make encrypted RP data unrecoverable.
                            val extensionSkip = passkeyExtensionSkipReason(credential["fido2Extensions"])
                            if (extensionSkip != null) {
                                skip(extensionSkip)
                                continue
                            }
                            val blobFields = (credential["fido2Extensions"] as? JsonObject)?.filter {
                                it.key in setOf("credBlob", "largeBlob", "hmacCredentials") && it.value != JsonNull
                            }.orEmpty()
                            val blobs = if (blobFields.isEmpty()) null else try {
                                PasskeyBlobs.parse(JsonObject(blobFields), remainingBlobBytes).also {
                                    remainingBlobBytes -= it.uncompressedSize
                                }
                            } catch (error: InvalidPasskeyField) {
                                skip(error.reason)
                                continue
                            }
                            try {
                                val id = credential.binary(SkipReason.ID_MISSING, SkipReason.ID_TYPE, SkipReason.ID_ENCODING, SkipReason.ID_LIMIT, SkipReason.ID_EMPTY)
                                val handle = credential.binary(SkipReason.HANDLE_MISSING, SkipReason.HANDLE_TYPE, SkipReason.HANDLE_ENCODING, SkipReason.HANDLE_LIMIT, SkipReason.HANDLE_EMPTY)
                                val rpId = credential.text(SkipReason.RP_MISSING, SkipReason.RP_TYPE)
                                if (rpId.isBlank() || rpId.length > 253 ||
                                    rpId.any { it.isWhitespace() || it == '/' || it == ':' || it == '\\' })
                                    throw InvalidPasskeyField(SkipReason.RP_INVALID)
                                val key = credential.binary(SkipReason.KEY_MISSING, SkipReason.KEY_TYPE, SkipReason.KEY_ENCODING, SkipReason.KEY_LIMIT, SkipReason.KEY_EMPTY)
                                val keyBytes = Base64.getUrlDecoder().decode(key)
                                val material = try { CxfPasskeyMaterial.decode(keyBytes) } finally { keyBytes.fill(0) }
                                if (material == null) {
                                    skip(SkipReason.PRIVATE_KEY)
                                    continue
                                }
                                passkeys += Passkey(
                                    credentialId = id, rpId = rpId,
                                    username = credential.text(SkipReason.USERNAME_MISSING, SkipReason.USERNAME_TYPE),
                                    userDisplayName = credential.text(SkipReason.DISPLAY_MISSING, SkipReason.DISPLAY_TYPE),
                                    userHandle = handle, key = key,
                                    algorithm = material.algorithm, publicKey = material.cosePublicKey,
                                    signCount = 0, blobs = blobs,
                                )
                            } catch (error: InvalidPasskeyField) {
                                skip(error.reason)
                            }
                        }
                        "totp" -> skip(SkipReason.UNSUPPORTED_TOTP)
                        else -> skip(SkipReason.UNSUPPORTED_CREDENTIAL)
                    }
                }
                if (logins.isNotEmpty() || passkeys.isNotEmpty()) {
                    val scope = source["scope"] as? JsonObject
                    val urls = (scope?.get("urls") as? JsonArray).orEmpty().mapNotNull {
                        (it as? JsonPrimitive)?.takeIf { value -> value.isString }?.content
                    }
                    items += Item(
                        id = "$visited", title = source.textOrNull("title").orEmpty(),
                        urls = urls, logins = logins, passkeys = passkeys,
                        notes = notes.joinToString("\n\n"),
                        createdAt = source.timeMillis("creationAt", nowMillis),
                        modifiedAt = source.timeMillis("modifiedAt", nowMillis),
                        favorite = (source["favorite"] as? JsonPrimitive)?.booleanOrNull == true,
                        androidApps = (scope?.get("androidApps") as? JsonArray) ?: JsonArray(emptyList()),
                    )
                }
            }
        }
        return Decoded(items, skipped)
    }

    fun encode(
        items: List<Item>,
        accountName: String,
        requestedTypes: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
    ): String = buildJsonObject {
        putJsonObject("version") { put("major", 1); put("minor", 0) }
        put("exporterRpId", "monica-pass.github.io")
        put("exporterDisplayName", "Monica")
        put("timestamp", nowMillis / 1000)
        putJsonArray("accounts") {
            addJsonObject {
                put("id", opaqueId("monica"))
                put("username", accountName)
                put("email", "")
                putJsonArray("collections") {}
                putJsonArray("items") {
                    for (item in items) {
                        val credentials = buildJsonArray {
                            if ("basic-auth" in requestedTypes) item.logins.forEach { login ->
                                addJsonObject {
                                    put("type", "basic-auth")
                                    put("username", editableField("string", login.username))
                                    put("password", editableField("concealed-string", login.password))
                                }
                            }
                            if ("passkey" in requestedTypes) item.passkeys.filter { it.signCount == 0L }.forEach { key ->
                                addJsonObject {
                                    put("type", "passkey")
                                    put("credentialId", requireBase64Url(key.credentialId, 1, 1023))
                                    put("rpId", key.rpId)
                                    put("username", key.username)
                                    put("userDisplayName", key.userDisplayName)
                                    put("userHandle", requireBase64Url(key.userHandle, 1, 64))
                                    put("key", requireBase64Url(key.key, 16, 16_384))
                                    key.blobs?.let { put("fido2Extensions", it.exchangeFields()) }
                                }
                            }
                            if ("totp" in requestedTypes) item.totp?.let { otp ->
                                addJsonObject {
                                    put("type", "totp")
                                    put("secret", otp.secret)
                                    put("period", otp.period)
                                    put("digits", otp.digits)
                                    put("algorithm", otp.algorithm)
                                    put("username", otp.username)
                                    put("issuer", otp.issuer)
                                }
                            }
                            if (item.notes.isNotEmpty() && "note" in requestedTypes) addJsonObject {
                                put("type", "note")
                                put("content", editableField("string", item.notes))
                            }
                        }
                        if (credentials.isEmpty()) continue
                        addJsonObject {
                            put("id", opaqueId(UUID.randomUUID().toString()))
                            put("title", item.title)
                            put("creationAt", item.createdAt.coerceAtLeast(0) / 1000)
                            put("modifiedAt", item.modifiedAt.coerceAtLeast(0) / 1000)
                            put("favorite", item.favorite)
                            putJsonObject("scope") {
                                putJsonArray("urls") { item.urls.filter { it.isNotBlank() }.forEach { add(it) } }
                                put("androidApps", item.androidApps)
                            }
                            put("credentials", credentials)
                        }
                    }
                }
            }
        }
    }.toString()

    private fun passkeyExtensionSkipReason(value: JsonElement?): SkipReason? {
        // Some exporters explicitly serialize absent optional values as null. They carry no state.
        if (value == null || value == JsonNull) return null
        val extensions = value as? JsonObject ?: return SkipReason.EXT_OBJECT
        fun hasState(name: String) = extensions[name]?.let { it != JsonNull } == true
        // Never strip PRF seeds or blob data: a signing-only import can lose RP functionality.
        if (hasState("payments")) {
            val payments = extensions["payments"] as? JsonPrimitive
            if (payments?.isString != false || payments.booleanOrNull == null) return SkipReason.PAYMENT_BOOLEAN
            if (payments.booleanOrNull == true) return SkipReason.PASSKEY_PAYMENT
        }
        if ("hmacSecret" in extensions) return SkipReason.LEGACY_HMAC_SECRET
        if (extensions.keys.any { it !in setOf("hmacCredentials", "credBlob", "largeBlob", "payments") }) {
            return SkipReason.EXT_UNKNOWN_FIELD
        }
        return null
    }

    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun requireBase64Url(value: String, minBytes: Int, maxBytes: Int): String {
        require(value.length <= ((maxBytes + 2) / 3) * 4 && value.matches(Regex("[A-Za-z0-9_-]+={0,2}")))
        val bytes = Base64.getUrlDecoder().decode(value)
        require(bytes.size in minBytes..maxBytes)
        return base64Url(bytes)
    }

    private fun JsonObject.text(missing: SkipReason, type: SkipReason): String {
        val el = this[missing.field] ?: throw InvalidPasskeyField(missing)
        return (el as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw InvalidPasskeyField(type)
    }

    private fun JsonObject.binary(missing: SkipReason, type: SkipReason, encoding: SkipReason, limit: SkipReason, empty: SkipReason): String {
        val text = text(missing, type)
        if (text.isEmpty()) throw InvalidPasskeyField(empty)
        val bytes = decodeTransferBytes(text, limit.limit, encoding, limit)
        return try { base64Url(bytes) } finally { bytes.fill(0) }
    }

    private fun JsonObject.textOrNull(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.requiredText(name: String): String = textOrNull(name) ?: throw InvalidDocument()

    private fun JsonObject.unsignedNumber(name: String): Long? =
        (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it >= 0 }

    private fun JsonObject.hasEntityId(): Boolean = runCatching {
        requireBase64Url(requiredText("id"), 1, 64)
    }.isSuccess

    private fun JsonObject.editableValue(name: String, type: String): String? {
        val field = this[name] as? JsonObject ?: return null
        if (field.textOrNull("fieldType") != type) return null
        return field.textOrNull("value")
    }

    private fun JsonObject.timeMillis(name: String, default: Long): Long {
        val seconds = unsignedNumber(name) ?: return default
        return if (seconds in 0..Long.MAX_VALUE / 1000) seconds * 1000 else default
    }

    private fun editableField(type: String, value: String) = buildJsonObject {
        put("fieldType", type)
        put("value", value)
    }

    private fun opaqueId(value: String) = base64Url(value.toByteArray(Charsets.UTF_8))
}
