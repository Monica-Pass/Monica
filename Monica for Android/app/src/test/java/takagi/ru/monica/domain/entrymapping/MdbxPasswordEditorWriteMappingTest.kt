package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.repository.MdbxNativeEditorRoute
import takagi.ru.monica.repository.MdbxPasswordEditorPayload
import takagi.ru.monica.repository.MdbxPasswordEditorWriteMapping
import takagi.ru.monica.repository.MdbxPasswordPayloadBuilder
import takagi.ru.monica.repository.MdbxWriteMapping

/** 注册视角的 MDBX 原生编辑器通道断言（R1/R5/R12）。 */
class MdbxPasswordEditorWriteMappingTest {

    private val mapping = MdbxPasswordEditorWriteMapping

    private fun channel(role: EntryFieldRole) = mapping.outcome(role) as FieldOutcome.Channel

    @Test
    fun `target and route identify the native editor channel`() {
        assertSame(MdbxTarget, mapping.target)
        assertSame(MdbxNativeEditorRoute, mapping.route)
        assertSame(DefaultWriteRoute, MdbxWriteMapping.route)
    }

    @Test
    fun `declarations cover every role exactly once`() {
        assertEquals(EntryFieldRole.entries.toSet(), mapping.declarations.keys)
    }

    @Test
    fun `editor specific channels follow native payload semantics`() {
        assertEquals("password_plain + password + monica_password_encoding", channel(EntryFieldRole.PASSWORD).fieldKey)
        assertEquals("custom_fields + customFields", channel(EntryFieldRole.CUSTOM_FIELD).fieldKey)
        assertEquals("is_archived", channel(EntryFieldRole.ARCHIVED).fieldKey)
        assertEquals("native object id", channel(EntryFieldRole.ENTRY_UUID).fieldKey)
        assertEquals(
            "native collection + mdbx_folder_id + kind + password_group_id + created_at",
            channel(EntryFieldRole.CATEGORY).fieldKey,
        )
    }

    @Test
    fun `history and icon remain notices`() {
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.PASSWORD_HISTORY))
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.ICON))
    }

    @Test
    fun `editor declarations do not claim portable builder only keys`() {
        val builderOnlyKeys = setOf("monica_entry_id", "room_id", "category_id", "bitwarden_mode", "keepass_mode")
        val declaredKeys = mapping.declarations.values.filterIsInstance<FieldOutcome.Channel>()
            .flatMap { it.fieldKey.split(" + ") }
            .toSet()
        assertTrue(declaredKeys.none { it in builderOnlyKeys })
        assertTrue(declaredKeys.none { it in MdbxPasswordPayloadBuilder.payloadKeys && it !in MdbxPasswordEditorPayload.ownedPayloadKeys })
    }

    @Test
    fun `secret channels retain encrypted and protected declarations`() {
        listOf(
            EntryFieldRole.PASSWORD,
            EntryFieldRole.TOTP,
            EntryFieldRole.SSH_KEY,
            EntryFieldRole.WIFI_METADATA,
            EntryFieldRole.CONTENT_EXTENSIONS,
        ).forEach { role ->
            assertEquals(Protection.ENCRYPTED, channel(role).protection)
        }
        assertEquals(Protection.PROTECTED, channel(EntryFieldRole.CUSTOM_FIELD).protection)
    }

    @Test
    fun `registry resolves default and native editor routes independently`() {
        val registry = EntryFieldMappingRegistry(listOf(MdbxWriteMapping, mapping))
        assertSame(MdbxWriteMapping, registry.requireMappingFor(MdbxTarget))
        assertSame(mapping, registry.requireMappingFor(MdbxTarget, MdbxNativeEditorRoute))
        assertEquals(setOf(DefaultWriteRoute, MdbxNativeEditorRoute), registry.routesFor(MdbxTarget))
        assertEquals(setOf(MdbxTarget), registry.registeredTargets)
    }
}
