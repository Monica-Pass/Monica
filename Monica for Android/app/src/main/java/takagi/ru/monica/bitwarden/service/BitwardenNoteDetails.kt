package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import takagi.ru.monica.data.model.NoteData
import takagi.ru.monica.data.model.SecureCustomField
import takagi.ru.monica.data.model.SecureCustomFieldType
import takagi.ru.monica.notes.domain.NoteContentCodec

/** Bitwarden exposes a single note body. Keep Monica's independent properties in an ordinary
 * encrypted hidden field; editing the body in another client must still win. */
internal object BitwardenNoteDetails {
    private const val NAME = "Monica.Note.v1."
    private const val SIGNATURE = "monica-note-v1:"

    @Serializable private data class Details(
        val tags: List<String>, val markdown: Boolean, val separateNotes: String?, val formattedBody: String?
    )

    fun encode(note: NoteData, notes: String, displayed: String): List<SecureCustomField> {
        val details = Details(note.tags, note.isMarkdown, notes.takeUnless { it == displayed },
            note.content.takeUnless { it == displayed })
        if (details == Details(emptyList(), false, null, null)) return note.customFields
        val names = note.customFields.mapTo(hashSetOf()) { it.label }
        val fieldName = generateSequence(0) { it + 1 }.map { NAME + it }.first { it !in names }
        return note.customFields + SecureCustomField(fieldName, SIGNATURE + Json.encodeToString(details), SecureCustomFieldType.HIDDEN)
    }

    fun decode(body: String, fields: List<SecureCustomField>): Pair<NoteData, String> {
        val match = fields.mapIndexedNotNull { i, field ->
            if (field.type != SecureCustomFieldType.HIDDEN || !field.label.startsWith(NAME) ||
                field.label.removePrefix(NAME).toUIntOrNull()?.toString() != field.label.removePrefix(NAME) ||
                !field.value.startsWith(SIGNATURE)) return@mapIndexedNotNull null
            try { Json.decodeFromString<Details>(field.value.removePrefix(SIGNATURE))
                .takeUnless { it == Details(emptyList(), false, null, null) }?.let { i to it } }
            catch (_: SerializationException) { null }
        }.singleOrNull() ?: return NoteData(content = body, customFields = fields) to body
        val (index, details) = match
        val content = details.formattedBody?.takeIf { NoteContentCodec.toExternalReadableContent(it) == body } ?: body
        return NoteData(content, details.tags, details.markdown, fields.filterIndexed { i, _ -> i != index }) to
            (details.separateNotes ?: body)
    }
}
