package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames
import takagi.ru.monica.keepass.KeePassFieldRegistry
import takagi.ru.monica.keepass.KeePassTotpCodec
import takagi.ru.monica.keepass.KeePassWriteMapping

/**
 * R12 覆盖对照（U3）：密码条目范围的权威拼写并集（`passwordEntryOverlayFields` ∪
 * 密码条目范围的兼容字段常量）↔ KeePass 写出映射声明一一对应——
 * 每个声明通道键可对权威拼写集合解析，每个权威拼写都有已声明的结局归属。
 *
 * 权威拼写范围口径：KDBX 读取侧的别名拼写（`monicaPasswordFields`/`standardFields` 中的
 * 非规范拼法）与安全条目/Passkey 条目专有拼写不属于密码条目写出范围，不在对照内。
 */
class KeePassRegistryCoverageTest {

    private val mapping = KeePassWriteMapping

    /** 非字段拼写的描述性通道键（与拼写守护测试同一登记口径）。 */
    private val descriptiveChannelKeys = setOf(
        "KeePassTotpCodec otp fields",
        "user custom fields",
        "KDBX binaries",
        "target-scoped category",
        "KeePassCrossDatabaseTransfer.stablePasswordMoveUuid",
        "source-bound declaration",
    )

    /** 密码条目范围的权威拼写并集（overlay 权威集合 ∪ 落在该范围的兼容常量）。 */
    private val authoritySpellings: Set<String> = run {
        val passwordScope = KeePassFieldRegistry.passwordEntryOverlayFields + KeePassTotpCodec.fieldNames
        KeePassFieldRegistry.passwordEntryOverlayFields + compatibilityConstants().filter { it in passwordScope }
    }

    /** 权威拼写 → 承载角色（语义归位表 KeePass 列的代码化台账）。 */
    private val coverageLedger: Map<String, EntryFieldRole> = buildMap {
        // 基础字段
        put("Title", EntryFieldRole.TITLE)
        put("UserName", EntryFieldRole.USERNAME)
        put("Password", EntryFieldRole.PASSWORD)
        put("URL", EntryFieldRole.URL)
        put("Notes", EntryFieldRole.NOTES)
        // 身份兼容镜像随确定性 UUID 策略归属条目标识角色
        put("MonicaLocalId", EntryFieldRole.ENTRY_UUID)
        // 收藏 / 排序 / 归档 / 图标 / Passkey 绑定（create 路径 C-Fix 补齐的 overlay 组）
        put("MonicaIsFavorite", EntryFieldRole.FAVORITE)
        put("MonicaIsArchived", EntryFieldRole.ARCHIVED)
        put("MonicaSortOrder", EntryFieldRole.SORT_ORDER)
        put("MonicaCustomIconType", EntryFieldRole.ICON)
        put("MonicaCustomIconValue", EntryFieldRole.ICON)
        put("MonicaPasskeyBindings", EntryFieldRole.PASSKEY_BINDING)
        // 目标域分组/投影元数据（分类归位表口径：目标投影，不入跨格式字段通道）
        put("MonicaCategoryId", EntryFieldRole.CATEGORY)
        put("MonicaPasswordGroupId", EntryFieldRole.CATEGORY)
        put("MonicaReplicaGroupId", EntryFieldRole.CATEGORY)
        put("MonicaIsGroupCover", EntryFieldRole.CATEGORY)
        // 链接引用
        put("MonicaSsoRefEntryId", EntryFieldRole.LINK_REFS)
        put("MonicaSsoRefEntryUuid", EntryFieldRole.LINK_REFS)
        put("MonicaBoundNoteId", EntryFieldRole.LINK_REFS)
        put("MonicaBoundNoteUuid", EntryFieldRole.LINK_REFS)
        // 内容扩展组（MonicaConflictCopy 为源库本地冲突标记，不随复制通道写出，归属伴随元数据）
        put("MonicaConflictCopy", EntryFieldRole.CONTENT_EXTENSIONS)
        put("App Package Name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("App Name", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Email", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Phone", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Address", EntryFieldRole.CONTENT_EXTENSIONS)
        put("City", EntryFieldRole.CONTENT_EXTENSIONS)
        put("State", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Postal Code", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Country", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Card Number", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Card Holder", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Card Expiry", EntryFieldRole.CONTENT_EXTENSIONS)
        put("Card CVV", EntryFieldRole.CONTENT_EXTENSIONS)
        // SSO / WIFI / SSH
        put("SSO Provider", EntryFieldRole.SSO_PROVIDER)
        put("MonicaLoginType", EntryFieldRole.SSO_PROVIDER)
        put("SSID", EntryFieldRole.WIFI_METADATA)
        put("MonicaWifiData", EntryFieldRole.WIFI_METADATA)
        put("MonicaSshAlgorithm", EntryFieldRole.SSH_KEY)
        put("MonicaSshKeySize", EntryFieldRole.SSH_KEY)
        put("MonicaSshPublicKey", EntryFieldRole.SSH_KEY)
        put("MonicaSshPrivateKey", EntryFieldRole.SSH_KEY)
        put("MonicaSshFingerprint", EntryFieldRole.SSH_KEY)
        put("MonicaSshComment", EntryFieldRole.SSH_KEY)
        put("MonicaSshFormat", EntryFieldRole.SSH_KEY)
    }

    @Test
    fun `every password-scope authority spelling is covered by a declared channel`() {
        assertEquals(
            "权威拼写集合与映射台账必须一一对应（R12）",
            authoritySpellings,
            coverageLedger.keys,
        )
        coverageLedger.forEach { (spelling, role) ->
            assertTrue(
                "拼写 $spelling 归属的 ${role.name} 必须是通道结局，实际 ${mapping.outcome(role)}",
                mapping.outcome(role) is FieldOutcome.Channel,
            )
        }
    }

    @Test
    fun `notice and declared-drop roles carry no authority spelling`() {
        listOf(FieldOutcome.Notice, FieldOutcome.DeclaredDrop).forEach { outcome ->
            val roles = mapping.declarations.filterValues { it == outcome }.keys
            roles.forEach { role ->
                assertTrue(
                    "结局 $outcome 的角色 ${role.name} 不得在台账中占用权威拼写",
                    role !in coverageLedger.values,
                )
            }
        }
        assertTrue(mapping.outcome(EntryFieldRole.PASSWORD_HISTORY) is FieldOutcome.Notice)
    }

    @Test
    fun `every declared channel key resolves against authority spellings or registered descriptors`() {
        mapping.declarations.values.filterIsInstance<FieldOutcome.Channel>().forEach { channel ->
            val segments = channel.fieldKey.split(" + ")
            val unresolvable = segments.filterNot {
                it in authoritySpellings || it in descriptiveChannelKeys
            }
            assertTrue(
                "通道键 ${channel.fieldKey} 存在无法解析的字段拼写段: $unresolvable",
                unresolvable.isEmpty(),
            )
        }
    }

    @Test
    fun `channel key spellings ledger to the declaring role only`() {
        mapping.declarations.forEach { (role, outcome) ->
            if (outcome !is FieldOutcome.Channel) return@forEach
            outcome.fieldKey.split(" + ").filter { it in authoritySpellings }.forEach { spelling ->
                assertEquals(
                    "拼写 $spelling 出现在 ${role.name} 通道键中，但台账归属 ${coverageLedger[spelling]}",
                    role,
                    coverageLedger[spelling],
                )
            }
        }
    }

    private fun compatibilityConstants(): Set<String> =
        KeePassCompatibilityFieldNames::class.java.declaredFields
            .filter { it.type == String::class.java }
            .onEach { it.isAccessible = true }
            .mapNotNull { it.get(null) as? String }
            .toSet()
}
