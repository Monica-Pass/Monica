package takagi.ru.monica.bitwarden.service

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.domain.entrymapping.*
import takagi.ru.monica.ui.collectEntryMappingDegradationReport

class BitwardenEmojiTransferTest {
    private val base = PasswordEntry(id = 1, title = "Synthetic", website = "", username = "", password = "fixture")

    @Test fun mixedTransferWarnsOnlyForIconsWithoutAWireRepresentation() {
        val entries = listOf(base, base.copy(id = 2, customIconType = "EMOJI", customIconValue = "👩🏽‍💻"),
            base.copy(id = 3, customIconType = "UPLOADED", customIconValue = "synthetic.png"),
            base.copy(id = 4, customIconType = "EMOJI", customIconValue = "bad"),
            base.copy(id = 5, customIconType = "SIMPLE_ICON", customIconValue = "linux"))
        val report = collectEntryMappingDegradationReport(EntryFieldMappingRegistry(listOf(BitwardenWriteMapping)),
            BitwardenTarget, entries, emptyMap(), emptyMap())
        assertEquals(listOf(3L, 4L, 5L), report.degradations.filter { it.role == EntryFieldRole.ICON }.map { it.entryId })
    }

    @Test fun validEmojiReachesTheActualPasswordSystemFieldBuilder() {
        val symbol = "👩🏽‍💻"
        val fields = buildPasswordSystemFields(base.copy(customIconType = "EMOJI", customIconValue = symbol))
        assertTrue("No wire field for the emoji", fields.any { symbol in it.name || symbol in it.value })
        assertTrue(buildPasswordSystemFields(base).isEmpty())
        assertTrue(buildPasswordSystemFields(base.copy(customIconType = "UPLOADED", customIconValue = "a.png")).isEmpty())
    }

    @Test fun checkboxOwnershipRequiresTheExactNameTypeValueAndNoLink() {
        val icon = BitwardenEmojiIcon("👩🏽‍💻")
        val field = BitwardenPlainCustomField(icon.uploadField().name, "true", 2)
        val others = listOf(field.copy(type = 0), field.copy(type = 1), field.copy(linkedId = 100),
            field.copy(name = field.name + " "), field.copy(value = "maybe"),
            field.copy(name = BitwardenEmojiIcon.FIELD_PREFIX + "text"))
        assertEquals(icon, BitwardenEmojiIcon.read(others + field))
        assertTrue(runCatching { BitwardenEmojiIcon.read(listOf(field, field)) }.isFailure)
        assertNull(BitwardenEmojiIcon.read(others))
        assertEquals(icon.copy(enabled = false), BitwardenEmojiIcon.read(listOf(field.copy(value = "false"))))
        // Even once initialized, the linked and unknown checkbox shapes stay byte-for-byte remote fields.
        val adapter = BitwardenPasswordCustomFieldAdapter
        assertEquals(setOf(2, 3, 4, 5), adapter.remoteIndexesToPreserveForUpload(others + field, emptyList(),
            emptySet(), initialized = true, replaceEmoji = true))
        assertEquals(setOf(2, 3, 4, 5, 6), adapter.remoteIndexesToPreserveForUpload(others + field, emptyList(),
            emptySet(), initialized = true, replaceEmoji = false))
    }

    @Test fun onlyAnExplicitPortableChoiceMayReplaceTheRemoteMarker() {
        assertFalse(BitwardenEmojiIcon.hasLocalChoice(base))
        assertFalse(BitwardenEmojiIcon.hasLocalChoice(base.copy(customIconType = "UPLOADED", customIconUpdatedAt = 1)))
        assertTrue(BitwardenEmojiIcon.hasLocalChoice(base.copy(customIconUpdatedAt = 1)))
        val ssh = base.copy(loginType = "SSH_KEY", customIconType = "EMOJI", customIconValue = "❤️")
        assertTrue(BitwardenEmojiIcon.fromEntry(ssh)!!.uploadField() in buildPasswordSystemFields(ssh))
        assertNull(BitwardenEmojiIcon.fromEntry(ssh.copy(customIconValue = " ❤️ ")))
    }
}
