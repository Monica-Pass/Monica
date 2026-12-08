package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import takagi.ru.monica.keepass.KeePassWriteMapping
import takagi.ru.monica.repository.MdbxWriteMapping

/**
 * 注册视角的 MDBX 写出映射断言（R1/R5/R12）：声明覆盖全部角色、历史/图标/归档结局为
 * 声明提示（本轮不写载荷键）、保护位按 U4 口径落位（收敛后两写入器的共同口径）。
 */
class MdbxWriteMappingTest {

    private val mapping = MdbxWriteMapping

    @Test
    fun `declarations cover every role exactly once`() {
        assertEquals(EntryFieldRole.entries.toSet(), mapping.declarations.keys)
    }

    @Test
    fun `target is the mdbx vault`() {
        assertSame(MdbxTarget, mapping.target)
    }

    @Test
    fun `history icon and archived are declared notices this round`() {
        listOf(
            EntryFieldRole.PASSWORD_HISTORY,
            EntryFieldRole.ICON,
            EntryFieldRole.ARCHIVED,
        ).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应为声明提示（载荷无通道，归位表 MDBX 列）",
                FieldOutcome.Notice,
                mapping.outcome(role),
            )
        }
    }

    @Test
    fun `mdbx mapping declares no declared drop outcomes`() {
        assertEquals(
            "归位表 MDBX 列无 DD 结局；fido2/新建标识类 DD 属其他目标",
            0,
            mapping.declarations.values.count { it is FieldOutcome.DeclaredDrop },
        )
    }

    @Test
    fun `secret channels declare encrypted protection`() {
        listOf(
            EntryFieldRole.PASSWORD,
            EntryFieldRole.TOTP,
            EntryFieldRole.SSH_KEY,
            EntryFieldRole.WIFI_METADATA,
            EntryFieldRole.CONTENT_EXTENSIONS,
        ).forEach { role ->
            assertEquals(
                "角色 ${role.name} 应声明加密保护（可搬运明文出口进引擎加密载荷）",
                Protection.ENCRYPTED,
                (mapping.outcome(role) as FieldOutcome.Channel).protection,
            )
        }
    }

    @Test
    fun `custom fields declare the display protection bit`() {
        assertEquals(
            Protection.PROTECTED,
            (mapping.outcome(EntryFieldRole.CUSTOM_FIELD) as FieldOutcome.Channel).protection,
        )
    }

    @Test
    fun `remaining channels stay plaintext`() {
        listOf(
            EntryFieldRole.TITLE,
            EntryFieldRole.USERNAME,
            EntryFieldRole.URL,
            EntryFieldRole.NOTES,
            EntryFieldRole.ATTACHMENT,
            EntryFieldRole.SSO_PROVIDER,
            EntryFieldRole.PASSKEY_BINDING,
            EntryFieldRole.FAVORITE,
            EntryFieldRole.SORT_ORDER,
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
    fun `payload channel spellings match the converged builder keys`() {
        val keyOf = { role: EntryFieldRole -> (mapping.outcome(role) as FieldOutcome.Channel).fieldKey }
        assertEquals("password_plain", keyOf(EntryFieldRole.PASSWORD))
        assertEquals("username", keyOf(EntryFieldRole.USERNAME))
        assertEquals("website", keyOf(EntryFieldRole.URL))
        assertEquals("notes", keyOf(EntryFieldRole.NOTES))
        assertEquals("authenticator_key", keyOf(EntryFieldRole.TOTP))
        assertEquals("custom_fields", keyOf(EntryFieldRole.CUSTOM_FIELD))
        assertEquals("wifi_metadata", keyOf(EntryFieldRole.WIFI_METADATA))
        assertEquals("sso_provider", keyOf(EntryFieldRole.SSO_PROVIDER))
        assertEquals("passkey_bindings", keyOf(EntryFieldRole.PASSKEY_BINDING))
        assertEquals("is_favorite", keyOf(EntryFieldRole.FAVORITE))
        assertEquals("sort_order", keyOf(EntryFieldRole.SORT_ORDER))
        assertEquals("monica_entry_id + room_id", keyOf(EntryFieldRole.ENTRY_UUID))
        assertEquals("bound_note_room_id + bound_note_entry_id", keyOf(EntryFieldRole.LINK_REFS))
        assertEquals("login_type + ssh_key_data", keyOf(EntryFieldRole.SSH_KEY))
    }

    @Test
    fun `registry accepts the mdbx mapping next to the other targets`() {
        val registry = EntryFieldMappingRegistry(
            listOf(MonicaLocalWriteMapping, KeePassWriteMapping, MdbxWriteMapping)
        )
        assertSame(MdbxWriteMapping, registry.requireMappingFor(MdbxTarget))
        EntryFieldRole.entries.forEach { role ->
            registry.requireMappingFor(MdbxTarget).outcome(role)
        }
    }
}
