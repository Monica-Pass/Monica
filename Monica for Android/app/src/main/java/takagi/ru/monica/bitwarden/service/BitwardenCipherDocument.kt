package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.bitwarden.BitwardenWireTime
import kotlinx.serialization.json.*
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.CipherUpdateRequest
import takagi.ru.monica.bitwarden.api.SyncResponse
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import okhttp3.ResponseBody
import okio.Buffer

/** Complete wire document used by the existing cipher upload paths. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
internal object BitwardenCipherDocument {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = true }
    private val topNames = names("id object organizationId collectionIds edit viewPassword permissions organizationUseTotp folderId type name notes login card identity secureNote sshKey fields favorite reprompt key revisionDate creationDate archivedDate deletedDate attachments passwordHistory encryptedFor lastKnownRevisionDate data partialData encryptedByKeyId")
    private val loginNames = names("username password passwordRevisionDate totp uri uris fido2Credentials")
    private val uriNames = names("uri match uriChecksum")
    private val fieldNames = names("name value type linkedId")
    private val cardNames = names("cardholderName brand number expMonth expYear code")
    private val identityNames = names("title firstName middleName lastName address1 address2 address3 city state postalCode country company email phone ssn username passportNumber licenseNumber")
    private val sshNames = names("privateKey publicKey keyFingerprint")
    private val historyNames = names("password lastUsedDate")
    private val attachmentNames = names("id url fileName key size sizeName")
    private val fidoNames = names("credentialId keyType keyAlgorithm keyCurve keyValue rpId rpName counter userHandle userName userDisplayName discoverable creationDate")
    private val responseOnly = setOf("id", "object", "revisionDate", "creationDate", "deletedDate", "edit", "viewPassword", "permissions", "organizationUseTotp")
    private val preserved = setOf("organizationId", "collectionIds", "key", "reprompt", "archivedDate", "passwordHistory", "attachments")

    /** An HTTP success alone cannot retire edits: the returned document must confirm the sent data. */
    fun confirms(request: JsonObject, response: JsonObject): Boolean = runCatching {
        equalSection(request, response, "cipher")
    }.getOrDefault(false)

    // /sync includes collection metadata omitted by GET /ciphers/{id}. Only an empty
    // personal membership is interchangeable with absence, and only between two reads.
    fun sameConflictSource(shown: CipherApiResponse, current: CipherApiResponse): Boolean {
        if (shown.id != current.id || !BitwardenCipherRevisionGuard.matches(shown.revisionDate, current.revisionDate) ||
            shown.deletedDate != current.deletedDate || shown.edit != current.edit || shown.viewPassword != current.viewPassword ||
            shown.organizationId != current.organizationId) return false
        fun comparable(cipher: CipherApiResponse): JsonObject {
            val source = normalize(requireNotNull(cipher.sourceDocument), topNames)
            if (cipher.organizationId != null) return source
            return JsonObject(source.filterNot { (name, value) ->
                (name == "collectionIds" || name.equals("sharedFolderIds", ignoreCase = true)) && emptyFields(value)
            })
        }
        val left = comparable(shown)
        val right = comparable(current)
        return left["permissions"] == right["permissions"] && left["organizationUseTotp"] == right["organizationUseTotp"] &&
            confirms(left, right)
    }

    internal fun confirmsPasswordHistory(expected: JsonElement?, actual: JsonElement?): Boolean =
        runCatching { equalSection(expected, actual, "passwordHistory") }.getOrDefault(false)

    /** On create the server can populate empty collections. They carry no remote-only data.
     * Do not apply this rule to updates, where omission can mean "preserve existing". */
    fun confirmsCreate(request: JsonObject, response: JsonObject): Boolean = runCatching {
        // Older list moves represent the root by an empty ID. A server returns null for it.
        val sent = canonical(request)
        val actual = canonical(response)
        val expected = if (sent["folderId"] == JsonPrimitive("") && !present(actual["folderId"])) JsonObject(sent - "folderId") else sent
        fun normalizeEmpty(sent: JsonObject, got: JsonObject, keys: Set<String>) = JsonObject(got.filterNot { (key, value) ->
            key in keys && !present(sent[key]) && value is JsonArray && value.isEmpty()
        })
        val normalized = normalizeEmpty(expected, actual, setOf("collectionIds", "attachments", "passwordHistory")).toMutableMap()
        // Vaultwarden checks the wrapping key ID on input but does not echo it. The sealed
        // payload and the randomly wrapped item key must still match the request exactly.
        if (!present(actual["encryptedByKeyId"]) && present(expected["encryptedByKeyId"]) &&
            !present(expected["organizationId"]) && present(expected["key"]) && BitwardenSealedCipher.isSealedData(expected["data"])) {
            normalized["encryptedByKeyId"] = expected.getValue("encryptedByKeyId")
        }
        // Vaultwarden emits these unused alternate types even for a freshly created login.
        // Any populated section or unrecognized key still has to match exactly.
        for (name in listOf("bankAccount", "driversLicense", "passport")) {
            if (name !in expected && actual[name] === JsonNull) normalized.remove(name)
        }
        val sentLogin = expected["login"] as? JsonObject
        val gotLogin = actual["login"] as? JsonObject
        if (sentLogin != null && gotLogin != null) {
            val login = normalizeEmpty(sentLogin, gotLogin, setOf("fido2Credentials", "uris"))
            val firstUri = ((sentLogin["uris"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("uri")
            // Older clients read a scalar mirror of the first URI. Retain the full ordered list
            // (including match rules and checksums) for the comparison below.
            normalized["login"] = if (!present(sentLogin["uri"]) && present(firstUri) && login["uri"] == firstUri)
                JsonObject(login - "uri") else login
        }
        (!present(actual["encryptedFor"]) || actual["encryptedFor"] == expected["encryptedFor"]) &&
            equalSection(expected, JsonObject(normalized), "cipher")
    }.getOrDefault(false)

    fun confirmsCreatedHistory(expected: JsonElement?, actual: JsonElement?): Boolean =
        (emptyFields(expected) && emptyFields(actual)) || confirmsPasswordHistory(expected, actual)

    private fun sectionNames(section: String): Map<String, String>? = when (section) {
            "cipher" -> topNames
            "login" -> loginNames
            "uris" -> uriNames
            "fields" -> fieldNames
            "card" -> cardNames
            "identity" -> identityNames
            "secureNote" -> names("type")
            "sshKey" -> sshNames
            "passwordHistory" -> historyNames
            "attachments" -> attachmentNames
            "fido2Credentials" -> fidoNames
            "legacy1", "legacy2", "legacy3", "legacy4", "legacy5" -> legacyNames(section.last().digitToInt())
            else -> null
        }

    /** A field-level update can retain extensions in place. A projected cross-vault copy cannot. */
    internal fun hasOnlyPortableMembers(cipher: CipherApiResponse): Boolean {
        val source = cipher.sourceDocument ?: return false
        fun known(value: JsonElement, section: String): Boolean {
            val schema = sectionNames(section) ?: return true
            if (value is JsonArray) return value.all { known(it, section) }
            if (value !is JsonObject) return true
            return normalize(value, schema).all { (name, child) ->
                when {
                    section == "cipher" && name in setOf("bankAccount", "driversLicense", "passport") -> child == JsonNull
                    name !in schema.values -> false
                    section == "cipher" && name == "data" && present(child) ->
                        parseLegacyData(child, cipher.type)?.let { known(it, "legacy" + cipher.type) } == true
                    else -> known(child, name)
                }
            }
        }
        return canProject(cipher) && known(source, "cipher")
    }

    private fun equalSection(expected: JsonElement?, actual: JsonElement?, section: String): Boolean {
        val schema = sectionNames(section) ?: return expected == actual
        if (expected is JsonArray && actual is JsonArray) {
            return expected.size == actual.size && expected.indices.all { equalSection(expected[it], actual[it], section) }
        }
        if (expected !is JsonObject || actual !is JsonObject) return expected == actual
        val left = normalize(expected, schema)
        val right = normalize(actual, schema)
        val ignored = when (section) {
            "cipher" -> responseOnly + setOf("encryptedFor", "lastKnownRevisionDate")
            // Signed download URLs and formatted sizes are server presentation, not stored attachment content.
            "attachments" -> setOf("url", "sizeName")
            else -> emptySet()
        }
        val required = when (section) {
            "cipher" -> setOf("type", "favorite", "reprompt") + if (BitwardenSealedCipher.isSealedData(left["data"])) emptySet() else setOf("name")
            "fields", "secureNote" -> setOf("type")
            "attachments" -> setOf("id")
            else -> emptySet()
        }
        return (left.keys + right.keys - ignored).all { name ->
            val a = left[name]
            val b = right[name]
            when {
                // The server normalizes the absence of custom fields to an empty collection.
                section == "cipher" && name == "fields" && emptyFields(a) && emptyFields(b) -> true
                section.startsWith("legacy") && name == "fields" && emptyFields(a) && emptyFields(b) -> true
                section == "cipher" && name == "data" -> {
                    val type = left["type"]?.jsonPrimitive?.intOrNull ?: return@all false
                    val before = parseLegacyData(a, type)
                    val after = parseLegacyData(b, type)
                    when {
                        before != null && after != null -> equalSection(before, after, "legacy$type")
                        !present(a) && after != null -> matchesLegacyFields(after, right, type)
                        else -> a == b
                    }
                }
                // Only recognized nullable fields may equate absence with explicit null.
                name in schema.values && name !in required && !present(a) && !present(b) -> true
                name in setOf("archivedDate", "passwordRevisionDate", "lastUsedDate", "creationDate") &&
                    name in schema.values && a is JsonPrimitive && b is JsonPrimitive && a.isString && b.isString ->
                    a == b || runCatching {
                        BitwardenWireTime.parse(a.content) == BitwardenWireTime.parse(b.content)
                    }.getOrDefault(false)
                name in schema.values -> equalSection(a, b, name)
                else -> a == b
            }
        }
    }

    /** Bound the body before parsing; duplicate keys must be checked before JsonObject drops them. */
    fun read(body: ResponseBody, sync: Boolean = false): JsonObject = body.use {
        val limit = if (sync) 64 * 1024 * 1024 else 8 * 1024 * 1024
        val buffer = Buffer()
        val stream = it.source()
        while (stream.read(buffer, 8192) != -1L) require(buffer.size <= limit) { "Wire document exceeds limit" }
        BitwardenWireJson.parseObject(buffer.readUtf8(), limit)
    }

    fun decode(source: JsonObject): CipherApiResponse {
        val document = canonical(source)
        require((document["id"] as? JsonPrimitive)?.isString == true && document["id"]!!.jsonPrimitive.content.isNotBlank()) { "Missing cipher identity" }
        require((document["type"] as? JsonPrimitive)?.intOrNull != null) { "Missing cipher type" }
        return json.decodeFromJsonElement<CipherApiResponse>(document).copy(sourceDocument = source)
    }

    private val syncNames = names("profile folders ciphers collections policies sends")
    internal fun syncEnvelope(source: JsonObject) = normalize(source, syncNames)

    /** Creating a cipher needs every candidate, but does not depend on Send or folder contents. */
    fun decodeCreateReadback(source: JsonObject): SyncResponse = BitwardenDownloadSnapshot.decode(source).also {
        require(it.unreadable.none { (kind, _) -> kind == SyncIssueKind.CIPHER }) { "Incomplete cipher list" }
    }.response

    /** Exports must not use partial results. */
    fun decodeSync(source: JsonObject, requireFolders: Boolean = false): SyncResponse =
        BitwardenDownloadSnapshot.decode(source).also {
            require(it.unreadable.isEmpty() && (!requireFolders || it.folderIds != null)) { "Incomplete sync document" }
        }.response

    fun project(cipher: CipherApiResponse, key: SymmetricCryptoKey): CipherApiResponse = BitwardenSealedCipher.project(cipher, key)

    /** Supported full formats only; partial and unknown formats retain their original source. */
    fun canProject(cipher: CipherApiResponse): Boolean = projectionRejection(cipher) == null

    /** Fixed structural codes only: no field values, record identifiers or exception text. */
    internal enum class ProjectionRejection {
        TYPE, NAME, LEGACY_SHAPE, LEGACY_MIRROR, PARTIAL, KEY_ID, TYPE_SECTION, SEALED
    }

    internal fun projectionRejection(cipher: CipherApiResponse): ProjectionRejection? {
        if (cipher.type !in 1..5) return ProjectionRejection.TYPE
        if (BitwardenSealedCipher.isSealed(cipher)) {
            return if (runCatching { BitwardenSealedCipher.validateShape(cipher) }.isSuccess) null else ProjectionRejection.SEALED
        }
        if (cipher.name.isNullOrBlank()) return ProjectionRejection.NAME
        if (present(cipher.data)) {
            if (parseLegacyData(cipher.data, cipher.type) == null) return ProjectionRejection.LEGACY_SHAPE
            if (legacyData(cipher) == null) return ProjectionRejection.LEGACY_MIRROR
        }
        if (present(cipher.partialData)) return ProjectionRejection.PARTIAL
        if (present(cipher.encryptedByKeyId) && (cipher.encryptedByKeyId as? JsonPrimitive)?.let {
            it.isString && Regex("[0-9a-f]{32}").matches(it.content)
        } != true) return ProjectionRejection.KEY_ID
        val hasSection = when (cipher.type) {
            1 -> cipher.login != null
            2 -> cipher.secureNote != null
            3 -> cipher.card != null
            4 -> cipher.identity != null
            5 -> cipher.sshKey != null
            else -> false
        }
        return if (hasSection) null else ProjectionRejection.TYPE_SECTION
    }

    fun update(source: JsonObject, request: CipherUpdateRequest, key: SymmetricCryptoKey? = null, archiveIntent: JsonElement? = null, historyIntent: JsonElement? = null, passwordRevisionDateIntent: String? = null): JsonObject {
        val original = canonical(source)
        val cipher = decode(source)
        if (BitwardenSealedCipher.isSealed(cipher)) return BitwardenSealedCipher.update(source, request,
            requireNotNull(key) { "Sealed cipher update requires its key" }, archiveIntent, historyIntent, passwordRevisionDateIntent)
        require(canProject(cipher)) { "Cipher format is not editable by this client" }
        require(BitwardenCipherRevisionGuard.matches(request.lastKnownRevisionDate, cipher.revisionDate)) { "Cipher baseline changed" }
        if (key != null) BitwardenCustomFieldRecovery.requireReadableForUpdate(cipher.fields, key)
        // Typed serializers can use aliases such as Identity.Address1. Normalize them before
        // merging with the canonical source so a repeated edit cannot create address1/Address1.
        val patch = canonical(json.encodeToJsonElement(BitwardenCipherOwnership.preserve(request, cipher)).jsonObject)
        val result = (original - responseOnly).toMutableMap()
        patch.forEach { (name, value) ->
            if (name !in preserved) {
                result[name] = when (name) {
                    "login" -> mergeLogin(original[name], value, key)
                    "card" -> mergeObject(original[name], value)
                    "identity" -> mergeObject(original[name], value)
                    "secureNote" -> mergeObject(original[name], value)
                    "sshKey" -> mergeObject(original[name], value)
                    "fields" -> mergeArray(original[name], value, fieldNames, "name", key)
                    else -> value
                }
            }
        }
        // Include nulls only when supplied by the source. An absent preserved field is not an intent to clear it.
        preserved.forEach { name -> original[name]?.let { result[name] = it } }
        if (archiveIntent != null) {
            require(archiveIntent == JsonNull || archiveIntent is JsonPrimitive && archiveIntent.isString) { "Invalid archive intent" }
            if (archiveIntent != JsonNull) BitwardenWireTime.parse(archiveIntent.jsonPrimitive.content)
            result["archivedDate"] = archiveIntent
        }
        if (historyIntent != null) {
            require(historyIntent is JsonArray || historyIntent == JsonNull) { "Invalid password history intent" }
            requireNotNull(key) { "History mutation requires the item key" }
            BitwardenPasswordHistory.decode(historyIntent, key)
            result["passwordHistory"] = historyIntent
        }
        if (passwordRevisionDateIntent != null) {
            BitwardenWireTime.parse(passwordRevisionDateIntent)
            require(cipher.type == 1 && result["login"] is JsonObject) { "Password revision requires a login" }
            result["login"] = JsonObject(result.getValue("login").jsonObject +
                ("passwordRevisionDate" to JsonPrimitive(passwordRevisionDateIntent)))
        }
        legacyData(cipher)?.let { oldData ->
            val data = oldData.toMutableMap()
            legacyFields(JsonObject(result), cipher.type).forEach { (name, value) ->
                // Ordinary editing never rewrites the server's history or its opaque metadata.
                if (name == "passwordHistory" && historyIntent == null && oldData.containsKey(name)) return@forEach
                data[name] = when (name) {
                    "fields" -> mergeArray(oldData[name], value, fieldNames, "name", key)
                    "uris" -> mergeArray(oldData[name], value, uriNames, "uri", key)
                    "fido2Credentials" -> mergeArray(oldData[name], value, fidoNames, "credentialId", key)
                    else -> value
                }
            }
            result["data"] = if (cipher.data is JsonObject) JsonObject(data)
                else JsonPrimitive(legacyServerKeys(JsonObject(data), legacyNames(cipher.type)).toString())
        }
        result["lastKnownRevisionDate"] = JsonPrimitive(cipher.revisionDate)
        return JsonObject(result)
    }

    /** Official servers serialize legacy Data; older Vaultwarden returns the same fields as an object. */
    private fun legacyNames(type: Int): Map<String, String> = names("name notes fields passwordHistory") + when (type) {
        1 -> loginNames
        2 -> names("type")
        3 -> cardNames
        4 -> identityNames
        5 -> sshNames
        else -> emptyMap()
    }

    private fun parseLegacyData(value: JsonElement?, type: Int): JsonObject? = runCatching {
        require(type in 1..5)
        val document = when (value) {
            is JsonObject -> value
            is JsonPrimitive -> {
                require(value.isString)
                BitwardenWireJson.parseObject(value.content)
            }
            else -> error("Unsupported legacy data representation")
        }
        normalize(document, legacyNames(type))
    }.getOrNull()

    private fun legacyFields(document: JsonObject, type: Int): JsonObject {
        val section = when (type) { 1 -> "login"; 2 -> "secureNote"; 3 -> "card"; 4 -> "identity"; 5 -> "sshKey"; else -> error("Unknown legacy type") }
        val fields = document.filterKeys { it in setOf("name", "notes", "fields", "passwordHistory") } +
            (document[section] as? JsonObject).orEmpty()
        return JsonObject(fields.filterKeys { it in legacyNames(type).values })
    }

    private fun knownLegacyValue(value: JsonElement?, name: String): JsonElement? {
        val schema = when (name) { "fields" -> fieldNames; "uris" -> uriNames; "passwordHistory" -> historyNames; "fido2Credentials" -> fidoNames; else -> return value }
        return (value as? JsonArray)?.let { array -> JsonArray(array.map { element ->
            if (element is JsonObject) JsonObject(normalize(element, schema).filterKeys { it in schema.values }) else element
        }) } ?: value
    }

    private fun matchesLegacyFields(data: JsonObject, document: JsonObject, type: Int): Boolean {
        val expected = legacyFields(document, type)
        if (data["name"] !is JsonPrimitive || data["name"] != expected["name"]) return false
        // Unknown legacy fields remain sealed and are retained on upload; only known mirrors are compared.
        val known = data.filterKeys { it in legacyNames(type).values }
        val left = JsonObject(expected.filterKeys { it in known }.mapValues { knownLegacyValue(it.value, it.key) ?: JsonNull })
        val right = JsonObject(known.mapValues { knownLegacyValue(it.value, it.key) ?: JsonNull })
        return equalSection(left, right, "legacy$type")
    }

    private fun legacyData(cipher: CipherApiResponse): JsonObject? {
        val data = parseLegacyData(cipher.data, cipher.type) ?: return null
        val document = canonical(cipher.sourceDocument ?: json.encodeToJsonElement(cipher).jsonObject)
        return data.takeIf { matchesLegacyFields(it, document, cipher.type) }
    }

    /** C# Data models use PascalCase, including the nested URI/field/history models. */
    private fun legacyServerKeys(value: JsonObject, schema: Map<String, String>): JsonObject = JsonObject(value.map { (name, content) ->
        val canonical = schema[name.lowercase(java.util.Locale.ROOT)]
        val wireName = when (canonical) { null -> name; "ssn" -> "SSN"; else -> canonical.replaceFirstChar(Char::uppercaseChar) }
        val child = when (canonical) { "fields" -> fieldNames; "uris" -> uriNames; "passwordHistory" -> historyNames; "fido2Credentials" -> fidoNames; else -> null }
        wireName to if (child != null && content is JsonArray) JsonArray(content.map {
            if (it is JsonObject) legacyServerKeys(normalize(it, child), child) else it
        }) else content
    }.toMap())

    private fun mergeLogin(old: JsonElement?, patch: JsonElement, key: SymmetricCryptoKey?): JsonElement {
        if (patch == JsonNull) {
            require(!present(old)) { "Cannot discard login data" }
            return patch
        }
        val result = mergeObject(old, patch).jsonObject.toMutableMap()
        val original = old as? JsonObject
        for (name in listOf("passwordRevisionDate", "fido2Credentials")) {
            if (original?.containsKey(name) == true) result[name] = original.getValue(name) else result.remove(name)
        }
        result["uris"] = mergeArray(original?.get("uris"), patch.jsonObject["uris"] ?: JsonNull, uriNames, "uri", key)
        // Legacy primary URI is derived from the first modern URI, not independent opaque data.
        if (original?.containsKey("uri") == true) {
            result["uri"] = (result["uris"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("uri") ?: JsonNull
        }
        return JsonObject(result)
    }

    private fun mergeObject(old: JsonElement?, patch: JsonElement): JsonElement {
        if (patch == JsonNull) {
            require(!present(old)) { "Cannot discard cipher section" }
            return patch
        }
        return JsonObject((old as? JsonObject).orEmpty() + patch.jsonObject)
    }

    /** Match re-encrypted elements by their authenticated identity, retaining duplicate occurrences. */
    private fun mergeArray(old: JsonElement?, patch: JsonElement, schema: Map<String, String>, identity: String, key: SymmetricCryptoKey?): JsonElement {
        val original = (old as? JsonArray).orEmpty().map { normalize(it.jsonObject, schema) }
        val replacements = (patch as? JsonArray).orEmpty().map { normalize(it.jsonObject, schema) }
        fun opaque(item: JsonObject) = item.keys.any { it !in schema.values }
        if (original.none(::opaque)) return patch
        fun identityOf(item: JsonObject): List<JsonElement?> {
            val value = item[identity]
            val decoded = if (key != null && value is JsonPrimitive && value.isString) {
                JsonPrimitive(BitwardenCrypto.decryptToString(value.content, key))
            } else value
            fun optional(value: JsonElement?) = value?.takeUnless { it == JsonNull }
            val kind = if (identity == "uri") optional(item["match"]) else optional(item["type"]) ?: JsonPrimitive(0)
            return listOf(optional(decoded), kind, optional(item["linkedId"]))
        }
        val used = BooleanArray(original.size)
        // Reserve exact matches for every row before resolving a changed URI rule. Otherwise the
        // first changed row could consume a later unchanged duplicate's opaque metadata.
        val exactMatches = replacements.map { replacement ->
            original.indices.firstOrNull { !used[it] && identityOf(original[it]) == identityOf(replacement) }
                ?.also { used[it] = true }
        }
        val result = replacements.mapIndexed { replacementIndex, replacement ->
            val index = exactMatches[replacementIndex] ?: if (identity == "uri") {
                val sameUri = original.indices.filter { !used[it] && identityOf(original[it]).first() == identityOf(replacement).first() }
                require(sameUri.size <= 1) { "Ambiguous URI rule metadata" }
                sameUri.singleOrNull()
            } else null
            if (index == null) replacement else {
                used[index] = true
                JsonObject(original[index] + replacement)
            }
        }
        require(original.indices.none { !used[it] && opaque(original[it]) }) { "Cannot discard unknown array metadata" }
        return if (patch == JsonNull) JsonNull else JsonArray(result)
    }

    internal fun canonicalForExport(source: JsonObject): JsonObject = canonical(source)

    private fun canonical(source: JsonObject): JsonObject {
        val result = normalize(source, topNames).toMutableMap()
        fun section(name: String, schema: Map<String, String>) {
            val value = result[name]
            if (present(value)) result[name] = normalize(value!!.jsonObject, schema)
        }
        section("login", loginNames)
        section("card", cardNames)
        section("identity", identityNames)
        section("secureNote", names("type"))
        section("sshKey", sshNames)
        var login = result["login"] as? JsonObject
        val primaryUri = login?.get("uri")
        require(!present(primaryUri) || primaryUri is JsonPrimitive && primaryUri.isString) { "Invalid primary URI" }
        if (login != null && !present(login["uris"]) && present(primaryUri)) {
            login = JsonObject(login + ("uris" to JsonArray(listOf(JsonObject(mapOf("uri" to primaryUri!!))))))
            result["login"] = login
        }
        if (login != null && present(login["uris"])) {
            result["login"] = JsonObject(login + ("uris" to JsonArray(login["uris"]!!.jsonArray.map { normalize(it.jsonObject, uriNames) })))
        }
        fun validateArray(value: JsonElement?, schema: Map<String, String>) {
            if (present(value)) value!!.jsonArray.forEach { normalize(it.jsonObject, schema) }
        }
        validateArray(login?.get("fido2Credentials"), names("credentialId keyType keyAlgorithm keyCurve keyValue rpId rpName counter userHandle userName userDisplayName discoverable creationDate"))
        // Opaque history records need not have a shape understood by this client.
        (result["passwordHistory"] as? JsonArray)?.forEach {
            if (it is JsonObject) normalize(it, names("password lastUsedDate"))
        }
        validateArray(result["attachments"], names("id url fileName key size sizeName"))
        (result["permissions"] as? JsonObject)?.let { normalize(it, names("delete restore")) }
        if (present(result["fields"])) result["fields"] = JsonArray(result["fields"]!!.jsonArray.map { normalize(it.jsonObject, fieldNames) })
        return JsonObject(result)
    }

    private fun normalize(source: JsonObject, schema: Map<String, String>): JsonObject {
        val result = linkedMapOf<String, JsonElement>()
        source.forEach { (name, value) ->
            val canonical = schema[name.lowercase(java.util.Locale.ROOT)] ?: name
            require(!result.containsKey(canonical)) { "Ambiguous cipher field casing" }
            result[canonical] = value
        }
        return JsonObject(result)
    }

    private fun present(value: JsonElement?) = value != null && value != JsonNull
    private fun emptyFields(value: JsonElement?) = !present(value) || value is JsonArray && value.isEmpty()
    private fun names(value: String) = value.split(' ').associateBy { it.lowercase(java.util.Locale.ROOT) } +
        (if ("sshKey" in value.split(' ')) mapOf("ssh_key" to "sshKey") else emptyMap())
}
