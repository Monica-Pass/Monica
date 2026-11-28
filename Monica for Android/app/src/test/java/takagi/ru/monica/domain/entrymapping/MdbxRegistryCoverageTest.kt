package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.repository.MdbxPasswordPayloadBuilder
import takagi.ru.monica.repository.MdbxWriteMapping
import java.io.File

/**
 * R12 覆盖对照（U4）：`MdbxPasswordPayloadBuilder` 的载荷键集 ↔ MDBX 写出映射声明
 * 一一对应——每个构建器键有唯一角色归属（台账），每个通道键段可对构建器权威键或
 * 登记的描述性键解析，每个权威键出现在恰好一个声明通道中；Notice 角色不占用任何键。
 * 另以拼写守护钉住构建器与 editor 通道（`MdbxPasswordEditorPayload`，行为不动）的
 * 共享键拼写一致。
 */
class MdbxRegistryCoverageTest {

    private val mapping = MdbxWriteMapping

    /** 构建器权威键集（R12 对照的构建器侧权威）。 */
    private val authorityKeys = MdbxPasswordPayloadBuilder.payloadKeys.toSet()

    /** 非载荷键的描述性通道键（与 KeePass 覆盖对照同一登记口径）。 */
    private val descriptiveChannelKeys = setOf(
        "native object title",
        "local-attachment-clone",
        "source-bound relation",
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

    @Test
    fun `every builder payload key is covered by exactly one declared role`() {
        assertEquals(
            "构建器权威键集与映射台账必须一一对应（R12）",
            authorityKeys,
            coverageLedger.keys,
        )
    }

    @Test
    fun `every declared channel key segment resolves against the builder authority`() {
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
    fun `every builder key appears in exactly one declared channel`() {
        val declared = mutableMapOf<String, EntryFieldRole>()
        mapping.declarations.forEach { (role, outcome) ->
            if (outcome !is FieldOutcome.Channel) return@forEach
            outcome.fieldKey.split(" + ").filter { it in authorityKeys }.forEach { segment ->
                assertTrue(
                    "构建器键 $segment 同时出现在 ${declared[segment]?.name} 与 ${role.name} 通道中",
                    declared.put(segment, role) == null,
                )
            }
        }
        assertEquals(
            "每个构建器键都必须出现在恰好一个声明通道中（R12 一一对应）",
            authorityKeys,
            declared.keys,
        )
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
    fun `descriptive channel keys are exactly the registered set`() {
        val used = mapping.declarations.values.filterIsInstance<FieldOutcome.Channel>()
            .flatMap { it.fieldKey.split(" + ") }
            .filter { it !in authorityKeys }
            .toSet()
        assertEquals(descriptiveChannelKeys, used)
    }

    @Test
    fun `builder shared spellings stay identical to the editor channel`() {
        val editorSource = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditorPayload.kt"
        ).readText()
        // editor 通道不承载的构建器键：room_id（Room 镜像）与 category_id（Room 分类投影）
        // 仅载荷写入器产出；bitwarden_mode/keepass_mode 仅被 editor parse 用作外部归属拒绝检查。
        val builderOnlyKeys = setOf("room_id", "category_id", "bitwarden_mode", "keepass_mode")
        (authorityKeys - builderOnlyKeys).forEach { key ->
            assertTrue(
                "构建器键 $key 必须与 editor 通道拼写一致（editor 源码应含 \"$key\" 字面量）",
                editorSource.contains("\"$key\""),
            )
        }
    }

    private fun projectFile(relativePath: String): File {
        val candidates = mutableListOf<File>()
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            candidates += File(dir, relativePath)
            dir = dir.parentFile
        }
        return candidates.firstOrNull { it.isFile }
            ?: error("Unable to find project file: $relativePath from ${System.getProperty("user.dir")}")
    }
}
