package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.keepass.KeePassWriteMapping

/**
 * 注册视角的 KeePass 写出映射断言（R1/R5/R12）：声明覆盖全部角色、历史结局为声明提示、
 * create 路径补齐的 overlay 角色为通道（而非提示）、保护位按 U3 口径落位。
 */
class KeePassWriteMappingTest {

    private val mapping = KeePassWriteMapping

    @Test
    fun `declarations cover every role exactly once`() {
        assertEquals(EntryFieldRole.entries.toSet(), mapping.declarations.keys)
    }

    @Test
    fun `target is the kee pass vault`() {
        assertSame(KeePassTarget, mapping.target)
    }

    @Test
    fun `password history is a declared notice this round`() {
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.PASSWORD_HISTORY))
    }

    @Test
    fun `create-aligned overlay roles are channels not notices`() {
        listOf(
            EntryFieldRole.PASSKEY_BINDING,
            EntryFieldRole.ICON,
            EntryFieldRole.FAVORITE,
            EntryFieldRole.SORT_ORDER,
            EntryFieldRole.ARCHIVED,
            EntryFieldRole.LINK_REFS,
        ).forEach { role ->
            assertTrue(
                "角色 ${role.name} 应为通道（归位表 C-Fix/P），实际 ${mapping.outcome(role)}",
                mapping.outcome(role) is FieldOutcome.Channel,
            )
        }
    }

    @Test
    fun `secret material channels declare encrypted protection`() {
        listOf(
            EntryFieldRole.PASSWORD,
            EntryFieldRole.TOTP,
            EntryFieldRole.SSH_KEY,
        ).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应声明加密保护",
                Protection.ENCRYPTED,
                (mapping.outcome(role) as FieldOutcome.Channel).protection,
            )
        }
    }

    @Test
    fun `display-protected channels declare protected bit`() {
        listOf(
            EntryFieldRole.CUSTOM_FIELD,
            EntryFieldRole.CONTENT_EXTENSIONS,
        ).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应声明显示级保护位",
                Protection.PROTECTED,
                (mapping.outcome(role) as FieldOutcome.Channel).protection,
            )
        }
    }

    @Test
    fun `remaining channels stay plaintext`() {
        listOf(
            EntryFieldRole.TITLE,
            EntryFieldRole.USERNAME,
            EntryFieldRole.URL,
            EntryFieldRole.NOTES,
            EntryFieldRole.ATTACHMENT,
            EntryFieldRole.WIFI_METADATA,
            EntryFieldRole.SSO_PROVIDER,
            EntryFieldRole.PASSKEY_BINDING,
            EntryFieldRole.ICON,
            EntryFieldRole.FAVORITE,
            EntryFieldRole.SORT_ORDER,
            EntryFieldRole.ARCHIVED,
            EntryFieldRole.CATEGORY,
            EntryFieldRole.ENTRY_UUID,
            EntryFieldRole.LINK_REFS,
            EntryFieldRole.BOUND_RELATIONS,
        ).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应声明原样承载",
                Protection.PLAINTEXT,
                (mapping.outcome(role) as FieldOutcome.Channel).protection,
            )
        }
    }

    @Test
    fun `standard kdbx spellings ride their declared channels`() {
        val keyOf = { role: EntryFieldRole -> (mapping.outcome(role) as FieldOutcome.Channel).fieldKey }
        assertEquals("Title", keyOf(EntryFieldRole.TITLE))
        assertEquals("UserName", keyOf(EntryFieldRole.USERNAME))
        assertEquals("Password", keyOf(EntryFieldRole.PASSWORD))
        assertEquals("URL", keyOf(EntryFieldRole.URL))
        assertEquals("Notes", keyOf(EntryFieldRole.NOTES))
        assertEquals("MonicaIsFavorite", keyOf(EntryFieldRole.FAVORITE))
        assertEquals("MonicaSortOrder", keyOf(EntryFieldRole.SORT_ORDER))
        assertEquals("MonicaIsArchived", keyOf(EntryFieldRole.ARCHIVED))
        assertEquals("MonicaPasskeyBindings", keyOf(EntryFieldRole.PASSKEY_BINDING))
    }

    @Test
    fun `registry accepts the kee pass mapping next to monica local`() {
        val registry = EntryFieldMappingRegistry(listOf(MonicaLocalWriteMapping, KeePassWriteMapping))
        assertSame(KeePassWriteMapping, registry.requireMappingFor(KeePassTarget))
        assertSame(MonicaLocalWriteMapping, registry.requireMappingFor(MonicaLocalTarget))
        EntryFieldRole.entries.forEach { role ->
            registry.requireMappingFor(KeePassTarget).outcome(role)
        }
    }
}
