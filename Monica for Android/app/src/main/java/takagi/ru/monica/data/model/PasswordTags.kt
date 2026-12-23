package takagi.ru.monica.data.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.CustomFieldDraft

/** One ordered value per password. A native KeePass save consumes it as entry properties. */
internal object PasswordTags {
    const val FIELD = "monica.content.tags.v1"
    private const val PREFIX = "tags:"
    private val delimiters = charArrayOf(',', '，', ';', '；', '\n', '\r')

    fun lastSeparator(text: String) = text.lastIndexOfAny(delimiters)

    fun parse(text: String): List<String> = text.split(*delimiters)
        .map(String::trim).filter(String::isNotEmpty).distinct()

    fun decode(value: String): List<String>? {
        if (!value.startsWith(PREFIX)) return null
        return try {
            Json.decodeFromString<List<String>>(value.removePrefix(PREFIX))
                .takeIf { tags -> tags.none(String::isBlank) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun read(fields: List<CustomField>): List<String> = fields.asSequence()
        .filter { it.title == FIELD }.flatMap { decode(it.value).orEmpty() }.distinct().toList()

    fun owns(field: CustomField) = field.title == FIELD && decode(field.value) != null

    fun owns(field: CustomFieldDraft) = field.title == FIELD && decode(field.value) != null

    fun put(fields: List<CustomFieldDraft>, tags: List<String>, clearNative: Boolean): List<CustomFieldDraft> {
        val previous = fields.firstOrNull(::owns)
        val others = fields.filterNot(::owns).mapNotNull { field ->
            if (tags.isNotEmpty() || field.title != EntryContentFields.ORDER) return@mapNotNull field
            val order = field.value.split(',')
            if ("TAGS" !in order) return@mapNotNull field
            val remaining = order.filterNot { it == "TAGS" }.joinToString(",")
            field.copy(value = remaining).takeIf { remaining.isNotBlank() }
        }
        // Absence means preserve native properties. An explicit [] requests removal.
        if (tags.isEmpty() && !clearNative) return others
        val value = PREFIX + Json.encodeToString(tags)
        val updated = previous?.copy(value = value, isProtected = true) ?: CustomFieldDraft(
            id = CustomFieldDraft.nextTempId(fields.map { it.id }),
            title = FIELD,
            value = value,
            isProtected = true,
        )
        return others + updated
    }
}
