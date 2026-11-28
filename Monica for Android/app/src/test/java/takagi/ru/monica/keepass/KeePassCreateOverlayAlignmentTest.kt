package takagi.ru.monica.keepass

import android.app.Application
import app.keemobile.kotpass.constants.PredefinedIcon
import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IS_ARCHIVED
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_IS_FAVORITE
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_LOCAL_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_PASSKEY_BINDINGS
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SORT_ORDER
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_ID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_MONICA_SSO_REF_ENTRY_UUID
import takagi.ru.monica.keepass.KeePassCompatibilityFieldNames.FIELD_SSO_PROVIDER
import java.time.Instant
import java.util.UUID

/**
 * U3 create/update 口径一致（R6/R7）：同一条目（含 Passkey 绑定、收藏、排序、分组封面、
 * 分类、分组/副本组、图标、SSO 引用）分别走 create 与 update 构建，overlay 字段集合一致；
 * 空默认剔除语义（optional()）两条路径一致；`MonicaLocalId` 既有处理保持不变（R11/R13 底线）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = Application::class)
class KeePassCreateOverlayAlignmentTest {
    private val nativeMutation = KeePassNativeMutation { Instant.parse("2026-11-10T00:00:00Z") }
    private val writer = KeePassPasswordEntryWriter(nativeMutation) {
        throw AssertionError("Blank authenticator data must not invoke the decoder")
    }

    @Test
    fun createPathEmitsTheSameOverlayFieldSetAsTheUpdatePath() {
        val row = populatedRow()
        val created = writer.buildEntry(row, plainPassword = "plain-password")
        val updated = writer.buildMonicaPasswordFields(
            original = baseRecord(),
            row = row,
            previousCustomFieldNames = emptySet(),
            customFields = emptyList(),
        )

        assertEquals(
            "create 与 update 的 overlay 字段集合必须一致",
            overlaySubset(created.fields.keys),
            overlaySubset(updated.map { it.name }.toSet()),
        )
        assertEquals(EXPECTED_POPULATED_OVERLAY, overlaySubset(created.fields.keys))

        // 需要目标库原生 UUID 解析的两个 overlay 字段不由 create 路径产出（保存层负责补写）。
        assertFalse(created.fields.containsKey(FIELD_MONICA_SSO_REF_ENTRY_UUID))
        assertFalse(created.fields.containsKey(KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_UUID))
        assertFalse(updated.any { it.name == FIELD_MONICA_SSO_REF_ENTRY_UUID })

        // 非 overlay 通道抽查：SSO 兼容字段两条路径一致。
        assertEquals("3", created.fields.getValue(FIELD_MONICA_SSO_REF_ENTRY_ID).content)
        assertEquals("3", updated.single { it.name == FIELD_MONICA_SSO_REF_ENTRY_ID }.value)
        assertEquals("CORP", created.fields.getValue(FIELD_SSO_PROVIDER).content)
        assertEquals("CORP", updated.single { it.name == FIELD_SSO_PROVIDER }.value)
    }

    @Test
    fun createAndUpdatePathsShareTheEmptyDefaultRemovalSemantics() {
        val row = plainRow()

        val created = writer.buildEntry(row, plainPassword = "plain-password")
        OVERLAY_FIELD_NAMES.forEach { name ->
            assertFalse("默认值 $name 不得在 create 路径落盘", created.fields.containsKey(name))
        }

        // update 路径：原文携带陈旧 overlay 值时，空默认行必须全部剔除（optional() 语义）。
        val staleOriginal = recordOf(
            entry = Entry(
                uuid = UUID.fromString("00000000-0000-0000-0000-000000000002"),
                fields = EntryFields.of(
                    "Title" to EntryValue.Plain("Stale overlay login"),
                    "UserName" to EntryValue.Plain("bob"),
                    "Password" to EntryValue.Plain("ciphertext"),
                    "URL" to EntryValue.Plain("https://example.test"),
                    "Notes" to EntryValue.Plain(""),
                    FIELD_MONICA_LOCAL_ID to EntryValue.Plain("999"),
                    FIELD_MONICA_IS_FAVORITE to EntryValue.Plain("true"),
                    FIELD_MONICA_SORT_ORDER to EntryValue.Plain("5"),
                    FIELD_MONICA_PASSKEY_BINDINGS to EntryValue.Plain("stale-json"),
                ),
            ),
        )
        val updated = writer.buildMonicaPasswordFields(
            original = staleOriginal,
            row = row,
            previousCustomFieldNames = emptySet(),
            customFields = emptyList(),
        )
        OVERLAY_FIELD_NAMES.forEach { name ->
            assertFalse("默认值 $name 必须在 update 路径剔除", updated.any { it.name == name })
        }
    }

    @Test
    fun monicaLocalIdHandlingStaysUntouchedByTheOverlayAlignment() {
        // create：row id 镜像落盘（既有行为）。
        val created = writer.buildEntry(populatedRow(), plainPassword = "plain-password")
        assertEquals("42", created.fields.getValue(FIELD_MONICA_LOCAL_ID).content)

        // 保存层 create 分支（original == null）：条目 id 归零，MonicaLocalId 必须移除。
        val storeCreate = writer.buildMonicaPasswordFields(
            original = null,
            row = populatedRow(),
            previousCustomFieldNames = emptySet(),
            customFields = emptyList(),
        )
        assertFalse(storeCreate.any { it.name == FIELD_MONICA_LOCAL_ID })

        // 保存层 update 分支：文件内的兼容 ID 保留，行 id 不得覆盖（既有行为）。
        val storeUpdate = writer.buildMonicaPasswordFields(
            original = baseRecord(),
            row = populatedRow(),
            previousCustomFieldNames = emptySet(),
            customFields = emptyList(),
        )
        assertEquals("999", storeUpdate.single { it.name == FIELD_MONICA_LOCAL_ID }.value)
    }

    @Test
    fun createdOverlayFieldsCarryPlainRowValues() {
        val created = writer.buildEntry(populatedRow(), plainPassword = "plain-password")
        assertEquals("true", created.fields.getValue(FIELD_MONICA_IS_FAVORITE).content)
        assertEquals("true", created.fields.getValue(FIELD_MONICA_IS_ARCHIVED).content)
        assertEquals("5", created.fields.getValue(FIELD_MONICA_SORT_ORDER).content)
        assertEquals("""{"bindings":[{"id":"AQIDBA"}]}""",
            created.fields.getValue(FIELD_MONICA_PASSKEY_BINDINGS).content)
        // overlay 全部为明文承载（保护语义与 update 路径的 optional() 一致）。
        OVERLAY_FIELD_NAMES.forEach { name ->
            created.fields[name]?.let { value ->
                assertTrue("overlay $name 应为明文 EntryValue", value is EntryValue.Plain)
            }
        }
    }

    /** 密码条目 overlay 全集：optional() 层的 13 个字段 + SSO 引用兼容字段。 */
    private val OVERLAY_FIELD_NAMES = setOf(
        FIELD_MONICA_IS_FAVORITE,
        FIELD_MONICA_IS_ARCHIVED,
        KeePassCompatibilityFieldNames.FIELD_MONICA_IS_GROUP_COVER,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CATEGORY_ID,
        FIELD_MONICA_SSO_REF_ENTRY_UUID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_UUID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_ID,
        FIELD_MONICA_PASSKEY_BINDINGS,
        KeePassCompatibilityFieldNames.FIELD_MONICA_PASSWORD_GROUP_ID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_REPLICA_GROUP_ID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_TYPE,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_VALUE,
        FIELD_MONICA_SORT_ORDER,
        FIELD_MONICA_SSO_REF_ENTRY_ID,
    )

    private val EXPECTED_POPULATED_OVERLAY = setOf(
        FIELD_MONICA_IS_FAVORITE,
        FIELD_MONICA_IS_ARCHIVED,
        KeePassCompatibilityFieldNames.FIELD_MONICA_IS_GROUP_COVER,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CATEGORY_ID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_BOUND_NOTE_ID,
        FIELD_MONICA_PASSKEY_BINDINGS,
        KeePassCompatibilityFieldNames.FIELD_MONICA_PASSWORD_GROUP_ID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_REPLICA_GROUP_ID,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_TYPE,
        KeePassCompatibilityFieldNames.FIELD_MONICA_CUSTOM_ICON_VALUE,
        FIELD_MONICA_SORT_ORDER,
        FIELD_MONICA_SSO_REF_ENTRY_ID,
    )

    private fun overlaySubset(names: Set<String>): Set<String> = names.intersect(OVERLAY_FIELD_NAMES)

    private fun populatedRow() = PasswordEntry(
        id = 42L,
        title = "Synced login",
        website = "https://example.test",
        username = "alice",
        password = "ciphertext",
        isFavorite = true,
        isArchived = true,
        sortOrder = 5,
        isGroupCover = true,
        categoryId = 9L,
        boundNoteId = 7L,
        passkeyBindings = """{"bindings":[{"id":"AQIDBA"}]}""",
        passwordGroupId = "pg-1",
        replicaGroupId = "rg-1",
        customIconType = "SIMPLE_ICON",
        customIconValue = "star",
        loginType = "SSO",
        ssoProvider = "CORP",
        ssoRefEntryId = 3L,
    )

    private fun plainRow() = PasswordEntry(
        title = "Plain login",
        website = "https://example.test",
        username = "bob",
        password = "ciphertext",
    )

    private fun baseRecord(): KeePassNativeEntryRecord = recordOf(
        entry = Entry(
            uuid = UUID.fromString("00000000-0000-0000-0000-000000000001"),
            fields = EntryFields.of(
                "Title" to EntryValue.Plain("Original login"),
                "UserName" to EntryValue.Plain("alice"),
                "Password" to EntryValue.Plain("ciphertext"),
                "URL" to EntryValue.Plain("https://example.test"),
                "Notes" to EntryValue.Plain(""),
                FIELD_MONICA_LOCAL_ID to EntryValue.Plain("999"),
            ),
        ),
    )

    private fun recordOf(entry: Entry): KeePassNativeEntryRecord = KeePassNativeEntryRecord(
        identity = KeePassNativeEntryIdentity(databaseId = 1L, entryUuid = entry.uuid),
        occurrenceIndex = 0,
        parentGroup = KeePassNativeGroupIdentity(databaseId = 1L, groupUuid = UUID.randomUUID()),
        legacyGroupPath = null,
        isInRecycleBin = false,
        kind = KeePassNativeEntryKind.PASSWORD,
        title = "Original login",
        fields = entry.fields.entries.map { (name, value) ->
            KeePassNativeFieldRecord(
                name = name,
                rawValue = value.content,
                displayValue = value.content,
                isProtected = value is EntryValue.Encrypted,
                role = KeePassFieldRegistry.roleOf(name),
                nativeValue = value,
            )
        },
        attachments = emptyList(),
        history = emptyList(),
        tags = emptyList(),
        customData = emptyMap(),
        autoType = null,
        icon = PredefinedIcon.Key,
        customIconUuid = null,
        customIcon = null,
        foregroundColor = null,
        backgroundColor = null,
        overrideUrl = "",
        times = null,
        previousParentGroup = null,
        qualityCheck = false,
        nativeEntry = entry,
    )
}
