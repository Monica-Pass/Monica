package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R10/R12：Monica 本地写出映射的字段级断言。声明口径与
 * `copyPasswordToMonicaLocal` / `buildMonicaLocalCopy` 既有行为一致。
 */
class MonicaLocalWriteMappingTest {

    private val mapping = MonicaLocalWriteMapping

    @Test
    fun `custom fields ride a protected side-table channel`() {
        val outcome = mapping.outcome(EntryFieldRole.CUSTOM_FIELD)
        val channel = outcome as FieldOutcome.Channel
        assertEquals(Protection.PROTECTED, channel.protection)
        assertTrue(channel.fieldKey.contains("custom_fields"))
    }

    @Test
    fun `password history has a channel this round`() {
        val outcome = mapping.outcome(EntryFieldRole.PASSWORD_HISTORY)
        assertTrue(outcome is FieldOutcome.Channel)
        assertEquals(Protection.ENCRYPTED, (outcome as FieldOutcome.Channel).protection)
    }

    @Test
    fun `secret columns declare encrypted protection`() {
        listOf(EntryFieldRole.PASSWORD, EntryFieldRole.TOTP, EntryFieldRole.SSH_KEY).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应声明加密保护",
                Protection.ENCRYPTED,
                (mapping.outcome(role) as FieldOutcome.Channel).protection,
            )
        }
    }

    @Test
    fun `new-entry identity is declared drop as inherent copy semantics`() {
        assertEquals(FieldOutcome.DeclaredDrop, mapping.outcome(EntryFieldRole.ENTRY_UUID))
    }

    @Test
    fun `declarations cover every role exactly once`() {
        assertEquals(EntryFieldRole.entries.toSet(), mapping.declarations.keys)
    }
}
