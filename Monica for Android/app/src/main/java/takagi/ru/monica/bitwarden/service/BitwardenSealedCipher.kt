package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.CipherUpdateRequest
import takagi.ru.monica.bitwarden.crypto.BitwardenCbor
import takagi.ru.monica.bitwarden.crypto.BitwardenCose
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto as Crypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import java.security.SecureRandom
import java.util.Base64

/** Adapter for the official version-1 vault blob. Plaintext exists only within the current
 * authenticated operation; the source store continues to retain the original encrypted document.
 * The existing editor consumes an ephemeral, encrypted field projection. Writes merge back into
 * the full original blob and seal with a fresh, single-use CEK; they never convert it to legacy Data. */
internal object BitwardenSealedCipher {
    private val sensitive = setOf("name", "notes", "login", "card", "identity", "secureNote", "sshKey", "fields", "passwordHistory")
    private val sections = mapOf(1 to "login", 2 to "secureNote", 3 to "card", 4 to "identity", 5 to "sshKey")
    private val textFields = mapOf(
        1 to setOf("username", "password", "totp"),
        3 to setOf("cardholderName", "brand", "number", "expMonth", "expYear", "code"),
        4 to setOf("title", "firstName", "middleName", "lastName", "address1", "address2", "address3", "city", "state", "postalCode", "country", "company", "email", "phone", "ssn", "username", "passportNumber", "licenseNumber"),
        5 to setOf("privateKey", "publicKey", "fingerprint")
    )
    internal val loginPreferences = setOf("autofillOnPageLoad", "httpAuthenticationEnabled")
    private val fidoText = setOf("credentialId", "keyType", "keyAlgorithm", "keyCurve", "keyValue", "rpId", "userHandle", "userName", "rpName", "userDisplayName", "creationDate")
    private val fidoNames = fidoText + setOf("counter", "discoverable")
    private val random = SecureRandom()

    fun isSealed(cipher: CipherApiResponse): Boolean = runCatching { container(cipher) != null }.getOrDefault(false)

    fun isSealedData(data: JsonElement?): Boolean = runCatching {
        data is JsonPrimitive && data.isString && "format_version" in BitwardenWireJson.parseObject(data.content)
    }.getOrDefault(false)

    private fun container(cipher: CipherApiResponse): JsonObject? {
        val data = cipher.data as? JsonPrimitive ?: return null
        if (!data.isString) return null
        val parsed = BitwardenWireJson.parseObject(data.content)
        return parsed.takeIf { "format_version" in it }
    }

    fun validateShape(cipher: CipherApiResponse) {
        require(cipher.type in 1..5 && cipher.partialData.let { it == null || it == JsonNull }) { "Unsupported sealed cipher type or restricted view" }
        val outer = BitwardenCipherDocument.canonicalForExport(requireNotNull(cipher.sourceDocument))
        require(sensitive.all { outer[it] == null || outer[it] == JsonNull }) { "Ambiguous sealed and field-level content" }
        val envelope = requireNotNull(container(cipher))
        require(envelope.keys == setOf("format_version", "wrapped_cek", "envelope") && envelope["format_version"] == JsonPrimitive(1)) { "Unsupported sealed container version" }
        require(envelope["wrapped_cek"] is JsonPrimitive && envelope["wrapped_cek"]!!.jsonPrimitive.isString)
        require(envelope["envelope"] is JsonPrimitive && envelope["envelope"]!!.jsonPrimitive.isString)
    }

    private fun open(cipher: CipherApiResponse, key: SymmetricCryptoKey): JsonObject = BitwardenCipherFieldValidator.at("data") {
        validateShape(cipher)
        val envelope = requireNotNull(container(cipher))
        val cek = Crypto.decryptSymmetricKey(envelope.getValue("wrapped_cek").jsonPrimitive.content, key)
        try {
            val encoded = Base64.getDecoder().decode(envelope.getValue("envelope").jsonPrimitive.content)
            val opened = try { BitwardenCose.open(encoded, cek, document = true) } finally { encoded.fill(0) }
            try {
                val tree = BitwardenCbor.decode(opened.bytes)
                try {
                    val versioned = toJson(tree).jsonObject
                    require(versioned["version"] == JsonPrimitive("1")) { "Unsupported sealed document version" }
                    val content = versioned["content"] as? JsonObject ?: error("Missing sealed content")
                    require(content["name"] is JsonPrimitive && content["name"]!!.jsonPrimitive.isString)
                    val typeData = content["typeData"] as? JsonObject ?: error("Missing sealed type data")
                    require(typeData["type"] == JsonPrimitive(sections.getValue(cipher.type))) { "Sealed record type mismatch" }
                    return versioned
                } finally { BitwardenCbor.wipe(tree) }
            } finally { opened.bytes.fill(0) }
        } finally { cek.clear() }
    }

    fun project(cipher: CipherApiResponse, key: SymmetricCryptoKey): CipherApiResponse = BitwardenCipherFieldValidator.at("data") {
        if (!isSealed(cipher)) return cipher
        val content = open(cipher, key).getValue("content").jsonObject
        val projected = projectionDocument(cipher, content, key)
        return BitwardenCipherDocument.decode(projected).copy(sourceDocument = cipher.sourceDocument)
    }

    /** JSON export cannot carry future blob-only semantics. Report the whole item as unavailable
     * in that case; ordinary reading/editing still preserves those values inside the blob. */
    fun exportDocument(
        cipher: CipherApiResponse,
        key: SymmetricCryptoKey,
        forBitwardenJson: Boolean = false
    ): JsonObject = BitwardenCipherFieldValidator.at("data") {
        if (!isSealed(cipher)) return requireNotNull(cipher.sourceDocument)
        val versioned = open(cipher, key)
        require(versioned.keys == setOf("version", "content")) { "Unknown sealed export metadata" }
        val content = versioned.getValue("content").jsonObject
        require(content.keys.all { it in setOf("name", "notes", "typeData", "fields", "passwordHistory") })
        val data = content.getValue("typeData").jsonObject
        val known = setOf("type") + textFields[cipher.type].orEmpty() + when (cipher.type) {
            1 -> setOf("passwordRevisionDate", "uris", "fido2Credentials") + loginPreferences
            2 -> setOf("secureNoteType")
            else -> emptySet()
        }
        require(data.keys.all { it in known }) { "Unknown sealed export metadata" }
        // Only the official JSON format omits enabled preferences. Cross-vault copies must preserve them.
        for (name in loginPreferences) {
            val value = data[name]
            require(value == null || value == JsonNull || value == JsonPrimitive(false) ||
                (forBitwardenJson && value == JsonPrimitive(true))) { "Unsupported sealed export setting" }
        }
        fun knownArray(container: JsonObject, field: String, names: Set<String>) {
            require(array(container, field).all { it.jsonObject.keys.all { name -> name in names } }) { "Unknown sealed export array metadata" }
        }
        knownArray(content, "fields", setOf("name", "value", "type", "linkedId"))
        knownArray(content, "passwordHistory", setOf("password", "lastUsedDate"))
        knownArray(data, "uris", setOf("uri", "match"))
        knownArray(data, "fido2Credentials", fidoNames)
        return projectionDocument(cipher, content, key)
    }

    private fun projectionDocument(cipher: CipherApiResponse, content: JsonObject, key: SymmetricCryptoKey): JsonObject {
        val result = BitwardenCipherDocument.canonicalForExport(requireNotNull(cipher.sourceDocument)).toMutableMap()
        result.remove("data")
        sensitive.forEach(result::remove)
        fun encrypted(value: JsonElement?): JsonElement = if (value == null || value == JsonNull) JsonNull else {
            require(value is JsonPrimitive && value.isString) { "Invalid sealed text" }
            JsonPrimitive(Crypto.encryptString(value.content, key))
        }
        result["name"] = encrypted(content["name"])
        result["notes"] = encrypted(content["notes"])
        val data = content.getValue("typeData").jsonObject
        val section = linkedMapOf<String, JsonElement>()
        textFields[cipher.type].orEmpty().forEach { field ->
            section[if (field == "fingerprint") "keyFingerprint" else field] = encrypted(data[field])
        }
        if (cipher.type == 2) {
            require(data["secureNoteType"]?.jsonPrimitive?.intOrNull == 0) { "Unsupported secure note type" }
            section["type"] = JsonPrimitive(0)
        }
        if (cipher.type == 1) {
            section["passwordRevisionDate"] = data["passwordRevisionDate"] ?: JsonNull
            section["uris"] = JsonArray(array(data, "uris").map { element ->
                val uri = element.jsonObject
                buildJsonObject { put("uri", encrypted(uri["uri"])); put("match", uri["match"] ?: JsonNull) }
            })
            section["fido2Credentials"] = JsonArray(array(data, "fido2Credentials").map { element ->
                val credential = element.jsonObject
                buildJsonObject {
                    fidoText.forEach { put(it, encrypted(credential[it])) }
                    val counter = credential["counter"]?.jsonPrimitive?.longOrNull ?: error("Invalid passkey counter")
                    require(counter in 0L..0xffffffffL) { "Unsupported passkey counter" }
                    put("counter", JsonPrimitive(Crypto.encryptString(counter.toString(), key)))
                    val discoverable = credential["discoverable"]?.jsonPrimitive?.booleanOrNull ?: error("Invalid passkey discoverability")
                    put("discoverable", JsonPrimitive(Crypto.encryptString(discoverable.toString(), key)))
                }
            })
        }
        result[sections.getValue(cipher.type)] = JsonObject(section)
        result["fields"] = JsonArray(array(content, "fields").map { entry ->
            val field = entry.jsonObject
            require(field["type"]?.jsonPrimitive?.intOrNull in 0..3) { "Unsupported custom field type" }
            buildJsonObject {
                put("name", encrypted(field["name"])); put("value", encrypted(field["value"]))
                put("type", field.getValue("type")); put("linkedId", field["linkedId"] ?: JsonNull)
            }
        })
        result["passwordHistory"] = JsonArray(array(content, "passwordHistory").map { entry ->
            val history = entry.jsonObject
            buildJsonObject { put("password", encrypted(history["password"])); put("lastUsedDate", history.getValue("lastUsedDate")) }
        })
        return JsonObject(result)
    }

    fun update(source: JsonObject, request: CipherUpdateRequest, key: SymmetricCryptoKey,
        archiveIntent: JsonElement?, historyIntent: JsonElement?, passwordRevisionDateIntent: String?): JsonObject = BitwardenCipherFieldValidator.at("data") {
        val cipher = BitwardenCipherDocument.decode(source)
        val versioned = open(cipher, key)
        val content = versioned.getValue("content").jsonObject
        val projected = projectionDocument(cipher, content, key)
        val patched = BitwardenCipherDocument.update(projected, request, key, archiveIntent, historyIntent, passwordRevisionDateIntent)
        return reseal(source, cipher, versioned, patched, key)
    }

    /** Used for narrow mutations such as a passkey counter: existing caller checks remain in force. */
    fun updateProjected(source: JsonObject, key: SymmetricCryptoKey, patch: (JsonObject) -> JsonObject): JsonObject = BitwardenCipherFieldValidator.at("data") {
        val cipher = BitwardenCipherDocument.decode(source)
        val versioned = open(cipher, key)
        val projected = projectionDocument(cipher, versioned.getValue("content").jsonObject, key)
        return reseal(source, cipher, versioned, patch(projected), key)
    }

    private fun reseal(source: JsonObject, cipher: CipherApiResponse, versioned: JsonObject, patched: JsonObject, key: SymmetricCryptoKey): JsonObject {
        require(patched["type"]?.jsonPrimitive?.intOrNull == cipher.type)
        val original = versioned.getValue("content").jsonObject
        val content = mergeContent(original, cipher.type, patched, key)
        val result = patched.toMutableMap()
        sensitive.forEach { result[it] = JsonNull }
        result["data"] = if (content == original) BitwardenCipherDocument.canonicalForExport(source).getValue("data")
            else seal(JsonObject(versioned + ("content" to content)), key)
        return JsonObject(result)
    }

    /** The existing mappers supply a temporary field projection. Only the sealed form leaves the client. */
    fun create(request: takagi.ru.monica.bitwarden.api.CipherCreateRequest, key: SymmetricCryptoKey): JsonObject {
        val fields = createJson.encodeToJsonElement(request).jsonObject
        if (key.algorithm != BitwardenCose.XAES) return fields
        require(key.verifiedAccountId != null && key.verifiedAccountId == request.encryptedFor) {
            "A verified Bitwarden account is required before upload"
        }
        val initial = buildJsonObject { putJsonObject("typeData") { put("type", sections.getValue(request.type)) } }
        val content = mergeContent(initial, request.type, fields, key)
        val versioned = buildJsonObject { put("version", "1"); put("content", content) }
        val item = SymmetricCryptoKey(ByteArray(32).also(random::nextBytes), byteArrayOf(), BitwardenCose.XAES,
            ByteArray(16).also(random::nextBytes))
        return try {
            buildJsonObject {
                fields.filterKeys { it !in sensitive }.forEach { (name, value) -> put(name, value) }
                put("key", Crypto.wrapSymmetricKey(item, key))
                put("encryptedByKeyId", BitwardenCipherKeyResolver.legacyWrappingKeyId(key))
                put("data", seal(versioned, item))
            }
        } finally { item.clear() }
    }

    private val createJson = Json { encodeDefaults = true; explicitNulls = false }

    private fun mergeContent(original: JsonObject, type: Int, patched: JsonObject, key: SymmetricCryptoKey): JsonObject {
        fun plain(value: JsonElement?): JsonElement = if (value == null || value == JsonNull) JsonNull
            else JsonPrimitive(Crypto.decryptToString(value.jsonPrimitive.content, key))
        val content = original.toMutableMap()
        content["name"] = plain(patched["name"])
        content["notes"] = plain(patched["notes"])
        val oldData = original.getValue("typeData").jsonObject
        val data = oldData.toMutableMap()
        val section = patched.getValue(sections.getValue(type)).jsonObject
        textFields[type].orEmpty().forEach { field -> data[field] = plain(section[if (field == "fingerprint") "keyFingerprint" else field]) }
        if (type == 2) {
            require(section["type"]?.jsonPrimitive?.intOrNull == 0)
            data["secureNoteType"] = JsonPrimitive(0)
        }
        if (type == 1) {
            data["passwordRevisionDate"] = section["passwordRevisionDate"] ?: JsonNull
            data["uris"] = mergeArray(array(oldData, "uris"), JsonArray(array(section, "uris").map { uri ->
                buildJsonObject { put("uri", plain(uri.jsonObject["uri"])); put("match", uri.jsonObject["match"] ?: JsonNull) }
            }), setOf("uri", "match"), "uri")
            data["fido2Credentials"] = mergeArray(array(oldData, "fido2Credentials"), JsonArray(array(section, "fido2Credentials").map { entry ->
                val credential = entry.jsonObject
                buildJsonObject {
                    fidoText.forEach { field ->
                        // New passkeys carry an ISO timestamp. An edited projection encrypts it.
                        val value = credential[field]
                        if (field == "creationDate") {
                            val encoded = requireNotNull(value).jsonPrimitive
                            require(encoded.isString)
                            val date = if (encoded.content.startsWith("7.") || encoded.content.startsWith("2."))
                                plain(encoded).jsonPrimitive.content else encoded.content
                            takagi.ru.monica.bitwarden.BitwardenWireTime.parse(date)
                            put(field, date)
                        } else put(field, plain(value))
                    }
                    val counter = plain(credential["counter"]).jsonPrimitive.content.toLong()
                    require(counter in 0L..0xffffffffL)
                    put("counter", JsonPrimitive(counter))
                    put("discoverable", JsonPrimitive(plain(credential["discoverable"]).jsonPrimitive.content.toBooleanStrict()))
                }
            }), fidoNames, "credentialId")
        }
        content["typeData"] = JsonObject(data)
        content["fields"] = mergeArray(array(original, "fields"), JsonArray(array(patched, "fields").map { entry ->
            val field = entry.jsonObject
            buildJsonObject {
                put("name", plain(field["name"])); put("value", plain(field["value"]))
                put("type", field.getValue("type")); put("linkedId", field["linkedId"] ?: JsonNull)
            }
        }), setOf("name", "value", "type", "linkedId"), "name")
        content["passwordHistory"] = mergeArray(array(original, "passwordHistory"), JsonArray(array(patched, "passwordHistory").map { entry ->
            val history = entry.jsonObject
            buildJsonObject { put("password", plain(history["password"])); put("lastUsedDate", history.getValue("lastUsedDate")) }
        }), setOf("password", "lastUsedDate"), "lastUsedDate")
        return JsonObject(content)
    }

    /** Retain opaque metadata only when the old/new array member can be identified uniquely.
     * A deletion or ambiguous edit involving future metadata is refused before any HTTP request. */
    private fun mergeArray(old: JsonArray, fresh: JsonArray, known: Set<String>, identity: String): JsonArray {
        val used = mutableSetOf<Int>()
        val result = fresh.map { item ->
            val value = item.jsonObject
            val matches = old.indices.filter { it !in used && old[it].jsonObject[identity] == value[identity] }
            val opaque = matches.filter { old[it].jsonObject.keys.any { field -> field !in known } }
            require(matches.size <= 1 || opaque.isEmpty()) { "Ambiguous sealed array metadata" }
            val found = matches.firstOrNull()
            if (found == null) value else {
                used += found
                JsonObject(old[found].jsonObject + value)
            }
        }
        require(old.indices.none { it !in used && old[it].jsonObject.keys.any { name -> name !in known } }) { "Cannot discard unknown sealed array metadata" }
        return JsonArray(result)
    }

    internal fun seal(versioned: JsonObject, wrappingKey: SymmetricCryptoKey): JsonPrimitive {
        val plaintext = BitwardenCbor.encode(fromJson(versioned))
        try {
        val cek = SymmetricCryptoKey(ByteArray(32).also(random::nextBytes), byteArrayOf(), BitwardenCose.AES_GCM,
            ByteArray(16).also(random::nextBytes), setOf(3L, 4L))
        try {
            val encoded = BitwardenCose.seal(plaintext, cek, BitwardenCose.DOCUMENT, document = true)
            try {
                val wrapped = Crypto.wrapSymmetricKey(cek.copy(operations = setOf(4L)), wrappingKey)
                return JsonPrimitive(buildJsonObject {
                    put("format_version", 1); put("wrapped_cek", wrapped)
                    put("envelope", Base64.getEncoder().encodeToString(encoded))
                }.toString())
            } finally { encoded.fill(0) }
        } finally { cek.clear() }
        } finally { plaintext.fill(0) }
    }

    private fun array(value: JsonObject, name: String): JsonArray = when (val field = value[name]) {
        null, JsonNull -> JsonArray(emptyList())
        is JsonArray -> field
        else -> error("Invalid sealed array")
    }

    private fun toJson(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is String -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map(::toJson))
        is Map<*, *> -> {
            require(value.keys.all { it is String }) { "Unsupported document map key" }
            JsonObject(value.entries.associate { it.key as String to toJson(it.value) })
        }
        else -> error("Unsupported sealed document value; source retained")
    }

    private fun fromJson(value: JsonElement): Any? = when (value) {
        JsonNull -> null
        is JsonObject -> value.mapValues { fromJson(it.value) }
        is JsonArray -> value.map(::fromJson)
        is JsonPrimitive -> if (value.isString) value.content else value.booleanOrNull ?: value.longOrNull ?: error("Unsupported document number")
    }
}
