package takagi.ru.monica.repository

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import java.util.Date

/**
 * U4：共享载荷构建器的键集契约——两写入器键集并集 + `sso_provider`，
 * 永不产出 `monica_password_encoding` 契约键（KTD-3/R-A）；
 * 可空投影缺失键与空白字符串键的口径与两个既有写入器一致；`custom_fields`
 * 共享形状（title/value/is_protected/sort_order，标题不归一化）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = android.app.Application::class)
class MdbxPasswordPayloadBuilderTest {

    private val entry = PasswordEntry(
        id = 42, title = "Full", website = "https://example.invalid", username = "alice",
        password = "monica:v1:stub", notes = "note line", createdAt = Date(1_700_000_000_000),
        isFavorite = true, sortOrder = 7, appPackageName = "com.example", appName = "Example",
        email = "a@example.invalid", phone = "+1 202 555 0140", addressLine = "12 Example Street",
        city = "City", state = "State", zipCode = "10000", country = "US",
        creditCardNumber = "local-card-ct", creditCardHolder = "ALICE",
        creditCardExpiry = "09/30", creditCardCVV = "local-cvv-ct",
        categoryId = 3L, mdbxFolderId = "folder-1", boundNoteId = 9L,
        replicaGroupId = "900da173-9cb6-45db-b077-8ec507b81799", passwordGroupId = "group-1",
        loginType = "SSO", ssoProvider = "GOOGLE",
        sshKeyData = "{}", authenticatorKey = "local-totp-ct", passkeyBindings = "[]",
    )

    private fun build(
        entry: PasswordEntry = this.entry,
        passwordPlain: String = "plain-pass",
        decryptSensitiveContent: (String) -> String = { it },
        customFieldRows: List<CustomField> = emptyList(),
    ): JSONObject = MdbxPasswordPayloadBuilder.build(
        entry = entry,
        passwordPlain = passwordPlain,
        authenticatorKeyPlain = "totp-plain",
        decryptSensitiveContent = decryptSensitiveContent,
        // 镜像既有 resolveBoundNoteEntryId 口径：未绑定笔记时解析结果为 null（键不产出）。
        boundNoteEntryId = entry.boundNoteId?.let { "note:native-$it" },
        customFieldRows = customFieldRows,
    )

    @Test fun payloadCarriesTheConvergedSupersetKeySetInContractOrder() {
        val payload = build()
        assertEquals(MdbxPasswordPayloadBuilder.payloadKeys, payload.keys().asSequence().toList())
        assertFalse(payload.has("monica_password_encoding"))
        assertEquals("password", payload.getString("kind"))
        assertEquals("900da173-9cb6-45db-b077-8ec507b81799", payload.getString("monica_entry_id"))
        assertEquals(42L, payload.getLong("room_id"))
        assertEquals("group-1", payload.getString("password_group_id"))
        assertEquals(1_700_000_000_000L, payload.getLong("created_at"))
        assertTrue(payload.getBoolean("is_favorite"))
        assertEquals("GOOGLE", payload.getString("sso_provider"))
        assertFalse(payload.getBoolean("bitwarden_mode"))
        assertFalse(payload.getBoolean("keepass_mode"))
    }

    @Test fun contractEncodingMarkerIsNeverEmittedEvenWhenPasswordStaysCiphertext() {
        // legacy 写入器的解密失败回退把密文原样传入——构建器不得因此产出契约键，也不得改写值。
        val ciphertext = "monica:v1:undecryptable"
        val payload = build(passwordPlain = ciphertext)
        assertFalse(payload.has("monica_password_encoding"))
        assertEquals(ciphertext, payload.getString("password_plain"))
    }

    @Test fun nullableProjectionsAndBlankSsoOmitTheirKeysLikeTheExistingWriters() {
        val sparse = entry.copy(
            categoryId = null, mdbxFolderId = null, passwordGroupId = null,
            boundNoteId = null, ssoProvider = "", website = "",
        )
        val payload = build(entry = sparse)
        assertFalse(payload.has("category_id"))
        assertFalse(payload.has("mdbx_folder_id"))
        // password_group_id 是显式计算投影（explicitPasswordGroupId），与既有 Mdbx2 写入器
        // 一致：无条件 put 计算值，不随列空缺省略。
        assertTrue(payload.has("password_group_id"))
        assertFalse(payload.has("bound_note_room_id"))
        assertFalse(payload.has("bound_note_entry_id"))
        assertFalse(payload.has("sso_provider"))
        // 空白文本键与既有写入器口径一致：原样产出，不省略。
        assertTrue(payload.has("website"))
        assertEquals("", payload.getString("website"))
        assertEquals(MdbxPasswordPayloadBuilder.payloadKeys.size - 5, payload.length())
    }

    @Test fun nativeEntryIdentityMirrorsTheObjectIdRules() {
        assertEquals(
            "password:42",
            build(entry = entry.copy(replicaGroupId = null)).getString("monica_entry_id"),
        )
        assertEquals(
            "password:77",
            build(entry = entry.copy(replicaGroupId = "password:77")).getString("monica_entry_id"),
        )
        assertTrue(build(entry = entry.copy(bitwardenVaultId = 5L)).getBoolean("bitwarden_mode"))
        assertTrue(build(entry = entry.copy(keepassDatabaseId = 6L)).getBoolean("keepass_mode"))
    }

    @Test fun customFieldsKeepSharedShapeWithoutNormalizingTitles() {
        val rows = listOf(
            CustomField(id = 2, entryId = 42, title = " pinned ", value = "v2", isProtected = true, sortOrder = 0),
            CustomField(id = 1, entryId = 42, title = "a", value = "v1", isProtected = false, sortOrder = 0),
            CustomField(id = 3, entryId = 42, title = "", value = "unnamed", isProtected = true, sortOrder = 1),
            CustomField(id = 4, entryId = 42, title = "  ", value = "spaces", isProtected = false, sortOrder = 2),
        )
        val fields = build(customFieldRows = rows).getJSONArray("custom_fields")
        // A saved field without a title can still contain a value. Preserve it and its protection flag.
        assertEquals(rows.size, fields.length())
        listOf(rows[1], rows[0], rows[2], rows[3]).forEachIndexed { index, expected ->
            val actual = fields.getJSONObject(index)
            assertEquals(setOf("title", "value", "is_protected", "sort_order"), actual.keys().asSequence().toSet())
            assertEquals(expected.title, actual.getString("title"))
            assertEquals(expected.value, actual.getString("value"))
            assertEquals(expected.isProtected, actual.getBoolean("is_protected"))
            assertEquals(expected.sortOrder, actual.getInt("sort_order"))
        }
    }

    @Test fun contentExtensionSecretsUseTheCallerSuppliedDecryption() {
        val payload = build(decryptSensitiveContent = { value -> "<plain:$value>" })
        assertEquals("<plain:local-card-ct>", payload.getString("credit_card_number_plain"))
        assertEquals("<plain:local-cvv-ct>", payload.getString("credit_card_cvv_plain"))
        assertEquals("ALICE", payload.getString("credit_card_holder"))
        assertEquals("a@example.invalid", payload.getString("email"))
    }
}
