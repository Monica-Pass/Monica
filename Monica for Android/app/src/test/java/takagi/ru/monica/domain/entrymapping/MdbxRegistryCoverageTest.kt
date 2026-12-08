package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.repository.MdbxPasswordEditorPayload
import takagi.ru.monica.repository.MdbxPasswordEditorWriteMapping
import takagi.ru.monica.repository.MdbxPasswordPayloadBuilder
import takagi.ru.monica.repository.MdbxWriteMapping

/**
 * R12 覆盖对照（U4）：MDBX 默认可移植构建器与原生编辑器两条写通道分别对照各自
 * 载荷键集——每个键有唯一角色归属，每个通道键段可对权威键或登记的描述性键解析，
 * 每个权威键出现在恰好一个声明通道中；Notice 角色不占用任何键。
 */
class MdbxRegistryCoverageTest {

    private val mapping = MdbxWriteMapping
    private val editorMapping = MdbxPasswordEditorWriteMapping

    /** 构建器权威键集（R12 对照的构建器侧权威）。 */
    private val authorityKeys = MdbxPasswordPayloadBuilder.payloadKeys.toSet()

    /** 编辑器可能写出的权威键集；补丁保留的未知键不属于此集合。 */
    private val editorAuthorityKeys = MdbxPasswordEditorPayload.ownedPayloadKeys

    /** 非载荷键的描述性通道键（与 KeePass 覆盖对照同一登记口径）。 */
    private val descriptiveChannelKeys = setOf(
        "native object title",
        "local-attachment-clone",
        "source-bound relation",
    )

    private val editorDescriptiveChannelKeys = setOf(
        "native object title",
        "native-attachment-retention",
        "source-bound relation",
        "native collection",
        "native object id",
    )

    /** 构建器权威键 → 承载角色（语义归位表 MDBX 列的代码化台账）。 */
    private val coverageLedger: Map<String, EntryFieldRole> = buildMap {
        // 基础字段
        put("website", EntryFieldRole.URL)
        put("username", EntryFieldRole.USERNAME)
        put("password_plain", EntryFieldRole.PASSWORD)
        put("notes", EntryFieldRole.NOTES)
        // 条目标识（原生 id 经 mutation projectId/entryId 承载，载荷内镜像）
        put("monica_entry_id", EntryFieldRole.ENTRY_UUID)
        put("room_id", EntryFieldRole.ENTRY_UUID)
        // 目标域投影元数据（分类归位表口径：不入跨格式字段通道）
        put("category_id", EntryFieldRole.CATEGORY)
        put("mdbx_folder_id", EntryFieldRole.CATEGORY)
        put("kind", EntryFieldRole.CATEGORY)
        put("password_group_id", EntryFieldRole.CATEGORY)
        put("created_at", EntryFieldRole.CATEGORY)
        put("bitwarden_mode", EntryFieldRole.CATEGORY)
        put("keepass_mode", EntryFieldRole.CATEGORY)
        // 收藏 / 排序
        put("is_favorite", EntryFieldRole.FAVORITE)
        put("sort_order", EntryFieldRole.SORT_ORDER)
        // 链接引用（绑定笔记）
        put("bound_note_room_id", EntryFieldRole.LINK_REFS)
        put("bound_note_entry_id", EntryFieldRole.LINK_REFS)
        // 身份类型通道
        put("login_type", EntryFieldRole.SSH_KEY)
        put("ssh_key_data", EntryFieldRole.SSH_KEY)
        put("sso_provider", EntryFieldRole.SSO_PROVIDER)
        put("wifi_metadata", EntryFieldRole.WIFI_METADATA)
        // 扩展语义通道
        put("authenticator_key", EntryFieldRole.TOTP)
        put("passkey_bindings", EntryFieldRole.PASSKEY_BINDING)
        put("custom_fields", EntryFieldRole.CUSTOM_FIELD)
        // 内容扩展组（wifi_metadata 归 WIFI_METADATA 角色，不在本组）
        put("app_package_name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("app_name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("email", EntryFieldRole.CONTENT_EXTENSIONS)
        put("phone", EntryFieldRole.CONTENT_EXTENSIONS)
        put("address_line", EntryFieldRole.CONTENT_EXTENSIONS)
        put("city", EntryFieldRole.CONTENT_EXTENSIONS)
        put("state", EntryFieldRole.CONTENT_EXTENSIONS)
        put("zip_code", EntryFieldRole.CONTENT_EXTENSIONS)
        put("country", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_number_plain", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_holder", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_expiry", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_cvv_plain", EntryFieldRole.CONTENT_EXTENSIONS)
    }

    /** 编辑器权威键 → 承载角色（只登记编辑器实际可能写出的键）。 */
    private val editorCoverageLedger: Map<String, EntryFieldRole> = buildMap {
        put("website", EntryFieldRole.URL)
        put("username", EntryFieldRole.USERNAME)
        put("password_plain", EntryFieldRole.PASSWORD)
        put("password", EntryFieldRole.PASSWORD)
        put("monica_password_encoding", EntryFieldRole.PASSWORD)
        put("notes", EntryFieldRole.NOTES)
        put("mdbx_folder_id", EntryFieldRole.CATEGORY)
        put("kind", EntryFieldRole.CATEGORY)
        put("password_group_id", EntryFieldRole.CATEGORY)
        put("created_at", EntryFieldRole.CATEGORY)
        put("is_favorite", EntryFieldRole.FAVORITE)
        put("is_archived", EntryFieldRole.ARCHIVED)
        put("sort_order", EntryFieldRole.SORT_ORDER)
        put("bound_note_room_id", EntryFieldRole.LINK_REFS)
        put("bound_note_entry_id", EntryFieldRole.LINK_REFS)
        put("login_type", EntryFieldRole.SSH_KEY)
        put("ssh_key_data", EntryFieldRole.SSH_KEY)
        put("sso_provider", EntryFieldRole.SSO_PROVIDER)
        put("wifi_metadata", EntryFieldRole.WIFI_METADATA)
        put("authenticator_key", EntryFieldRole.TOTP)
        put("passkey_bindings", EntryFieldRole.PASSKEY_BINDING)
        put("custom_fields", EntryFieldRole.CUSTOM_FIELD)
        put("customFields", EntryFieldRole.CUSTOM_FIELD)
        put("app_package_name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("app_name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("email", EntryFieldRole.CONTENT_EXTENSIONS)
        put("phone", EntryFieldRole.CONTENT_EXTENSIONS)
        put("address_line", EntryFieldRole.CONTENT_EXTENSIONS)
        put("city", EntryFieldRole.CONTENT_EXTENSIONS)
        put("state", EntryFieldRole.CONTENT_EXTENSIONS)
        put("zip_code", EntryFieldRole.CONTENT_EXTENSIONS)
        put("country", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_number_plain", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_holder", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_expiry", EntryFieldRole.CONTENT_EXTENSIONS)
        put("credit_card_cvv_plain", EntryFieldRole.CONTENT_EXTENSIONS)
    }

    @Test
    fun `every builder payload key is covered by exactly one declared role`() {
        assertEquals(37, authorityKeys.size)
        assertEquals(
            "构建器权威键集与映射台账必须一一对应（R12）",
            authorityKeys,
            coverageLedger.keys,
        )
    }

    @Test
    fun `every editor payload key is covered by exactly one declared role`() {
        assertEquals(36, editorAuthorityKeys.size)
        assertEquals(
            "编辑器权威键集与映射台账必须一一对应（R12）",
            editorAuthorityKeys,
            editorCoverageLedger.keys,
        )
    }

    @Test
    fun `builder and editor key sets have the expected route only keys`() {
        val builderOnlyKeys = setOf("monica_entry_id", "room_id", "category_id", "bitwarden_mode", "keepass_mode")
        val editorOnlyKeys = setOf("is_archived", "monica_password_encoding", "password", "customFields")
        assertEquals(builderOnlyKeys, authorityKeys - editorAuthorityKeys)
        assertEquals(editorOnlyKeys, editorAuthorityKeys - authorityKeys)
        assertEquals(32, authorityKeys.intersect(editorAuthorityKeys).size)
    }

    @Test
    fun `every declared builder channel key segment resolves against the builder authority`() {
        mapping.declarations.values.filterIsInstance<FieldOutcome.Channel>().forEach { channel ->
            channel.fieldKey.split(" + ").forEach { segment ->
                assertTrue(
                    "通道键段 $segment 必须是构建器权威键或登记的描述性键: $channel",
                    segment in authorityKeys || segment in descriptiveChannelKeys,
                )
            }
        }
    }

    @Test
    fun `every declared editor channel key segment resolves against the editor authority`() {
        editorMapping.declarations.values.filterIsInstance<FieldOutcome.Channel>().forEach { channel ->
            channel.fieldKey.split(" + ").forEach { segment ->
                assertTrue(
                    "编辑器通道键段 $segment 必须是编辑器权威键或登记的描述性键: $channel",
                    segment in editorAuthorityKeys || segment in editorDescriptiveChannelKeys,
                )
            }
        }
    }

    @Test
    fun `every builder key appears in exactly one declared channel`() {
        assertEachKeyAppearsOnce(mapping, authorityKeys)
    }

    @Test
    fun `every editor key appears in exactly one declared channel`() {
        assertEachKeyAppearsOnce(editorMapping, editorAuthorityKeys)
    }

    @Test
    fun `notice roles carry no builder key`() {
        val noticeRoles = mapping.declarations.filterValues { it == FieldOutcome.Notice }.keys
        assertEquals(
            setOf(EntryFieldRole.PASSWORD_HISTORY, EntryFieldRole.ICON, EntryFieldRole.ARCHIVED),
            noticeRoles,
        )
        noticeRoles.forEach { role ->
            assertTrue(
                "结局 Notice 的角色 ${role.name} 不得在台账中占用构建器键",
                role !in coverageLedger.values,
            )
        }
    }

    @Test
    fun `editor notice roles carry no editor key`() {
        val noticeRoles = editorMapping.declarations.filterValues { it == FieldOutcome.Notice }.keys
        assertEquals(setOf(EntryFieldRole.PASSWORD_HISTORY, EntryFieldRole.ICON), noticeRoles)
        noticeRoles.forEach { role ->
            assertTrue(
                "结局 Notice 的角色 ${role.name} 不得在台账中占用编辑器键",
                role !in editorCoverageLedger.values,
            )
        }
    }

    @Test
    fun `builder descriptive channel keys are exactly the registered set`() {
        assertEquals(descriptiveChannelKeys, descriptiveKeys(mapping, authorityKeys))
    }

    @Test
    fun `editor descriptive channel keys are exactly the registered set`() {
        assertEquals(editorDescriptiveChannelKeys, descriptiveKeys(editorMapping, editorAuthorityKeys))
    }

    private fun assertEachKeyAppearsOnce(mapping: VaultWriteMapping, authority: Set<String>) {
        val declared = mutableMapOf<String, EntryFieldRole>()
        mapping.declarations.forEach { (role, outcome) ->
            if (outcome !is FieldOutcome.Channel) return@forEach
            outcome.fieldKey.split(" + ").filter { it in authority }.forEach { segment ->
                assertTrue(
                    "权威键 $segment 同时出现在 ${declared[segment]?.name} 与 ${role.name} 通道中",
                    declared.put(segment, role) == null,
                )
            }
        }
        assertEquals("每个权威键都必须出现在恰好一个声明通道中（R12 一一对应）", authority, declared.keys)
    }

    private fun descriptiveKeys(mapping: VaultWriteMapping, authority: Set<String>): Set<String> =
        mapping.declarations.values.filterIsInstance<FieldOutcome.Channel>()
            .flatMap { it.fieldKey.split(" + ") }
            .filter { it !in authority }
            .toSet()
}
