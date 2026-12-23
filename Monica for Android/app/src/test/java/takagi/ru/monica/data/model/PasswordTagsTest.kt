package takagi.ru.monica.data.model

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.password.passwordProjectTags

class PasswordTagsTest {
    @Test fun multipleTagsRoundTripAndRemovalPreservesUnrelatedData() {
        val labels = PasswordTags.parse(" Team, Team；项目:甲，  ; A B\nTeam")
        assertEquals(listOf("Team", "项目:甲", "A B"), labels)
        val custom = CustomFieldDraft(id = 9, title = PasswordTags.FIELD, value = "ordinary value")
        val fields = PasswordTags.put(listOf(custom), labels, clearNative = false)
        val field = fields.single(PasswordTags::owns)
        assertTrue(field.isProtected)
        assertEquals(labels, PasswordTags.decode(field.value))
        assertEquals(fields, PasswordTags.put(fields, labels, clearNative = false))
        assertEquals(listOf(custom), PasswordTags.put(fields, emptyList(), clearNative = false))
        val order = CustomFieldDraft(title = EntryContentFields.ORDER, value = "NOTES,TAGS,ADDRESS")
        assertEquals(listOf(custom, order.copy(value = "NOTES,ADDRESS")),
            PasswordTags.put(fields + order, emptyList(), clearNative = false))
        val clear = PasswordTags.put(fields, emptyList(), clearNative = true).single(PasswordTags::owns)
        assertEquals(emptyList<String>(), PasswordTags.decode(clear.value))
        assertNull(PasswordTags.decode("tags:[broken"))
    }

    @Test fun projectTagsRespectVaultAndExplicitMembership() {
        val owner = PasswordEntry(id = 1, title = "project", username = "", website = "", password = "", passwordGroupId = "g")
        val entries = listOf(owner, owner.copy(id = 2), owner.copy(id = 3, passwordGroupId = null),
            owner.copy(id = 4, bitwardenVaultId = 10), owner.copy(id = 5, mdbxDatabaseId = 11))
        val fields = mapOf(1L to listOf("local"), 4L to listOf("remote"), 5L to listOf("mdbx"))
        val local = mapOf(1L to listOf("local"), 2L to listOf("local"))
        assertEquals(local, passwordProjectTags(entries, emptySet(), emptySet()) { fields[it].orEmpty() })
        assertEquals(fields + local, passwordProjectTags(entries, setOf(11L), setOf(10L)) { fields[it].orEmpty() })
    }
}
