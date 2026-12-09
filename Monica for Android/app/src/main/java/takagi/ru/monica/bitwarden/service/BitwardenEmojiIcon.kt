package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_EMOJI
import takagi.ru.monica.ui.icons.PASSWORD_ICON_TYPE_NONE
import takagi.ru.monica.ui.icons.normalizeEmojiIcon

/** Bitwarden has no login icon slot. Use a namespaced, encrypted checkbox carrying one
 * canonical emoji in its name. Monica user fields are text/hidden; even a user field
 * with the exact same name and value stays distinct. Unchecking the marker clears it. */
internal data class BitwardenEmojiIcon(val glyph: String, val enabled: Boolean = true) {
    fun uploadField() = PasswordPlainUploadField(FIELD_PREFIX + glyph, enabled.toString(), BOOLEAN_TYPE)

    fun changes(entry: PasswordEntry): Boolean = when (entry.customIconType) {
        PASSWORD_ICON_TYPE_NONE -> enabled
        PASSWORD_ICON_TYPE_EMOJI -> if (enabled) entry.customIconValue != glyph else entry.customIconValue == glyph
        else -> false // never remove an independent device-local image
    }

    companion object {
        const val FIELD_PREFIX = "monica.icon.emoji.v1:"
        const val BOOLEAN_TYPE = 2

        private fun canonical(value: String?) = value?.takeIf { normalizeEmojiIcon(it) == it }

        fun fromEntry(entry: PasswordEntry): BitwardenEmojiIcon? =
            if (entry.customIconType == PASSWORD_ICON_TYPE_EMOJI) canonical(entry.customIconValue)?.let { BitwardenEmojiIcon(it) }
            else null

        // NONE with a selection timestamp is an explicit reset. An upgraded client that has
        // never chosen an icon must keep a remote checkbox when editing an unrelated field.
        fun hasLocalChoice(entry: PasswordEntry) = fromEntry(entry) != null ||
            (entry.customIconType == PASSWORD_ICON_TYPE_NONE && entry.customIconUpdatedAt > 0)

        fun fromField(field: BitwardenPlainCustomField): BitwardenEmojiIcon? {
            if (field.type != BOOLEAN_TYPE || field.linkedId != null) return null
            val name = field.name?.takeIf { it.startsWith(FIELD_PREFIX) } ?: return null
            val glyph = canonical(name.removePrefix(FIELD_PREFIX)) ?: return null
            return BitwardenEmojiIcon(glyph, field.value?.toBooleanStrictOrNull() ?: return null)
        }

        fun read(fields: List<BitwardenPlainCustomField>): BitwardenEmojiIcon? =
            fields.mapNotNull(::fromField).also { require(it.size <= 1) { "Ambiguous emoji icon fields" } }.singleOrNull()

        fun readWire(fields: List<CipherFieldApiData>?, key: BitwardenCrypto.SymmetricCryptoKey): BitwardenEmojiIcon? {
            fun text(raw: String?): String? = if (raw?.startsWith("2.") == true || raw?.startsWith("7.") == true)
                BitwardenCrypto.decryptToString(raw, key) else raw
            return read(fields.orEmpty().mapNotNull { field ->
                if (field.type != BOOLEAN_TYPE || field.linkedId != null) return@mapNotNull null
                val name = text(field.name)?.takeIf { it.startsWith(FIELD_PREFIX) } ?: return@mapNotNull null
                BitwardenPlainCustomField(name, text(field.value), field.type)
            })
        }
    }
}

internal fun PasswordEntry.withBitwardenEmojiIcon(icon: BitwardenEmojiIcon?): PasswordEntry =
    if (icon == null || !icon.changes(this)) this else copy(
        customIconType = if (icon.enabled) PASSWORD_ICON_TYPE_EMOJI else PASSWORD_ICON_TYPE_NONE,
        customIconValue = icon.glyph.takeIf { icon.enabled },
        customIconUpdatedAt = System.currentTimeMillis(),
    )
