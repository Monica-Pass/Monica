package takagi.ru.monica.keepass

import app.keemobile.kotpass.models.EntryValue
import java.util.Base64
import java.util.Locale
import kotlinx.serialization.json.*
import takagi.ru.monica.data.model.ApiKeyEntryFields
import takagi.ru.monica.data.model.GpgEntryFields
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.utils.KeePassCustomFieldData

/** KDBX strings are a map. Only fields that cannot safely use their original key need a wrapper. */
internal object KeePassPortableFields {
    private const val PREFIX = "Monica.PortableField.v1."
    private const val SIGNATURE = "monica-custom-v1:"
    private const val MAP = "Monica.PortableMap.v1."
    private const val MAP_SIGNATURE = "monica-map-v1:"
    private fun wrappedName(name: String) = name.startsWith(PREFIX, true) || name.startsWith(MAP, true)

    data class Layout(val manifest: String, val names: List<String>, val wrappers: Set<String>) {
        val owned = wrappers + manifest
    }

    /** A foreign field with a lookalike name or value is just a field. Only a protected map and
     * matching protected records together identify this extension. Unknown/broken forms stay opaque. */
    fun layout(fields: Map<String, Pair<String, Boolean>>): Layout? {
        return fields.entries.mapNotNull { (name, data) ->
            if (!numbered(name, MAP) || !data.second || !data.first.startsWith(MAP_SIGNATURE)) return@mapNotNull null
            val names = try {
                Json.parseToJsonElement(Base64.getDecoder().decode(data.first.removePrefix(MAP_SIGNATURE)).decodeToString(throwOnInvalidSequence = true))
                    .jsonArray.map { (it as? JsonPrimitive)?.takeIf { v -> v.isString }?.content ?: return@mapNotNull null }
            } catch (_: IllegalArgumentException) { return@mapNotNull null } catch (_: java.nio.charset.CharacterCodingException) { return@mapNotNull null }
            if (name in names || names.size != names.distinct().size || names.any { it !in fields }) return@mapNotNull null
            val aliases = names.filterTo(mutableSetOf()) { it.startsWith(PREFIX) }
            if (aliases.isEmpty() || aliases.any { key -> fields[key]?.let { decode(key, it.first, it.second) } == null }) return@mapNotNull null
            // A map must never claim a native password, plug-in or a different map as a removable user field.
            if (names.any { it !in aliases && (it.isBlank() || wrappedName(it) || KeePassFieldRegistry.isReservedPasswordProjectionField(it)) }) return@mapNotNull null
            Layout(name, names, aliases)
        }.singleOrNull()
    }

    fun nativeLayout(fields: Map<String, EntryValue>): Layout? = if (fields.keys.none { it.startsWith(MAP) }) null
        else layout(fields.mapValues { (name, value) ->
            (if (wrappedName(name)) value.content else "") to (value is EntryValue.Encrypted)
        })

    private fun numbered(name: String, prefix: String): Boolean =
        name.startsWith(prefix) && name.removePrefix(prefix).toIntOrNull()?.let { it >= 0 && name == prefix + it } == true

    // An active native plug-in field or a reference is different from imported inert text.
    // The ordinary login projection cannot reproduce its behavior in a foreign database.
    fun requireProjectable(record: KeePassNativeEntryRecord) {
        val aliases = KeePassFieldRegistry.standardAliases + listOf(
            listOf("Email","E-mail","Mail"), listOf("Phone","Phone Number","Telephone"),
            listOf("Address","Address Line"), listOf("State","Province"),
            listOf("Postal Code","PostalCode","Zip Code","ZipCode"),
            listOf("App Package Name","AppPackageName","MonicaAppPackageName"),
            listOf("App Name","AppName","MonicaAppName"),
            listOf("Card Number","CardNumber","Credit Card Number","CreditCardNumber"),
            listOf("Card Holder","CardHolder","Credit Card Holder","CreditCardHolder"),
            listOf("Card Expiry","CardExpiry","Expiration Date","Expiry Date"),
            listOf("Card CVV","CardCVV","CVV","CVC"), listOf("SSO Provider","SsoProvider","MonicaSsoProvider")
        )
        val names = record.fields.map { KeePassFieldRegistry.normalize(it.name) }
        check(record.fields.none { it.role == KeePassFieldRole.KEEPASS_PLUGIN ||
            (it.role != KeePassFieldRole.UNKNOWN && it.name != it.name.trim()) ||
            (it.role == KeePassFieldRole.STANDARD && it.isProtected &&
                KeePassFieldRegistry.standardAliases[2].none { key -> key.equals(it.name, true) }) ||
            takagi.ru.monica.utils.KeePassFieldReferenceResolver.hasExpression(it.rawValue) } &&
            aliases.none { group -> names.count { name -> group.any { it.equals(name,true) } } > 1 }) {
            "This KeePass entry uses native field references, plug-ins or conflicting aliases. Its source was retained."
        }
    }

    fun decode(name: String, value: String, protected: Boolean): KeePassCustomFieldData? {
        if (!protected || !numbered(name, PREFIX) || !value.startsWith(SIGNATURE)) return null
        val slot = name.removePrefix(PREFIX).toIntOrNull()?.takeIf { it >= 0 } ?: return null
        // No references or other KeePass expressions in the on-disk value are evaluated.
        return try {
            val parts = Json.parseToJsonElement(Base64.getDecoder().decode(value.removePrefix(SIGNATURE)).decodeToString(throwOnInvalidSequence = true)) as? JsonArray ?: return null
            if (parts.size != 3) return null
            val key = (parts[0] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            val text = (parts[1] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            val hidden = (parts[2] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull ?: return null
            KeePassCustomFieldData(key, text, hidden, slot, fromPortableField = true)
        } catch (_: IllegalArgumentException) { null } catch (_: java.nio.charset.CharacterCodingException) { null }
    }

    private fun needsEscaping(text: String) = text.any { it < ' ' && it !in "\n\t" || it == '\uFFFE' || it == '\uFFFF' }

    fun encode(row: PasswordEntry, fields: List<KeePassCustomFieldData>, existing: Map<String, EntryValue> = emptyMap()): List<KeePassCustomFieldData> {
        val taken = mutableSetOf<String>()
        val owned = nativeLayout(existing)?.owned.orEmpty()
        val occupied = existing.keys.filter { wrappedName(it) && it !in owned }.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
        fields.filter { wrappedName(it.title) }.forEach { occupied += it.title.lowercase(Locale.ROOT) }
        var alias = 0
        val encoded = fields.sortedBy { it.sortOrder }.mapIndexed { index, f ->
            val key = f.title
            val direct = key.isNotBlank() && !wrappedName(key) && !KeePassFieldRegistry.isReservedPasswordProjectionField(key) &&
                !(ApiKeyEntryFields.owns(key) && !row.isApiKeyEntry()) && !(GpgEntryFields.owns(key) && row.loginType != GpgEntryFields.TYPE) &&
                !needsEscaping(key) && !needsEscaping(f.value) && !takagi.ru.monica.utils.KeePassFieldReferenceResolver.hasExpression(f.value) &&
                taken.add(key.lowercase(Locale.ROOT))
            if (direct) f.copy(sortOrder = index) else {
                var physical: String
                do { physical = PREFIX + alias++ } while (!occupied.add(physical.lowercase(Locale.ROOT)))
                val json = buildJsonArray { add(key); add(f.value); add(f.isProtected) }
                val payload = SIGNATURE + Base64.getEncoder().encodeToString(json.toString().encodeToByteArray(throwOnInvalidSequence = true))
                KeePassCustomFieldData(physical, payload, true, index)
            }
        }
        if (alias == 0) return encoded
        var mapSlot = 0
        var name: String
        do { name = MAP + mapSlot++ } while (name.lowercase(Locale.ROOT) in occupied)
        val names = buildJsonArray { encoded.forEach { add(it.title) } }
        return encoded + KeePassCustomFieldData(name, MAP_SIGNATURE + Base64.getEncoder().encodeToString(names.toString().encodeToByteArray()), true, encoded.size)
    }
}
