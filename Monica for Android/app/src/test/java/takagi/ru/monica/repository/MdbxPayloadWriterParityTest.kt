package takagi.ru.monica.repository

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.data.PasswordEntry
import java.io.File
import java.util.Date

/**
 * U4 写入器 parity（R6）与契约键表征测试（R11/R-A）：
 * 两个 MDBX 载荷写入器收敛到 `MdbxPasswordPayloadBuilder` 后，同一 `PasswordEntry`
 * 产出的载荷键集一致，差异仅限写入器契约键 `monica_password_encoding`（仅 Mdbx2
 * 明文契约追加，legacy 永不携带）。写入器为 Android 重型类上的私有方法，parity 以
 * 共享构建器为界断言：legacy 侧载荷 == 构建器输出；Mdbx2 侧载荷 == 构建器输出 + 契约键。
 * 键集对照的历史基线为收敛前两个写入器源码中的字面键清单（表征断言，防漂移）。
 * 源码守护钉住两个写入器均委托共享构建器（U4 Verification 的可执行形态）。
 *
 * 定位说明：legacy 写入器当前无生产写入路径（`MdbxRepositoryRouter.repositoryFor` 对
 * MDBX1 库抛 `MdbxLegacyUnavailableException`、空 `mdbxDatabaseId` 条目直接 no-op），
 * 本测试为保留代码的表征守护与防重激活守护（KTD-3/R-A），非在线缺陷修复。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = android.app.Application::class)
class MdbxPayloadWriterParityTest {

    private val entry = PasswordEntry(
        id = 7, title = "Parity", website = "https://example.invalid", username = "bob",
        password = "monica:v1:stub", notes = "note", createdAt = Date(1_700_000_000_000),
        isFavorite = true, sortOrder = 2, appPackageName = "com.example", appName = "Example",
        email = "b@example.invalid", phone = "+1", addressLine = "12 Example Street",
        city = "City", state = "State", zipCode = "10000", country = "US",
        creditCardNumber = "card-plain", creditCardHolder = "BOB",
        creditCardExpiry = "09/30", creditCardCVV = "cvv-plain",
        categoryId = 3L, mdbxFolderId = "folder-1", boundNoteId = 9L,
        replicaGroupId = "900da173-9cb6-45db-b077-8ec507b81799", passwordGroupId = "group-1",
        loginType = "SSO", ssoProvider = "GOOGLE",
        sshKeyData = "{}", authenticatorKey = "totp-plain", passkeyBindings = "[]",
    )

    /** 收敛前 legacy 写入器（`MdbxVaultStore.passwordEntryMutation`）的键清单（按源码产出顺序）。 */
    private val legacyWriterKeysBeforeU4 = listOf(
        "kind", "room_id", "website", "username", "app_package_name", "app_name",
        "password_plain", "notes", "sort_order", "category_id", "mdbx_folder_id",
        "bound_note_room_id", "bound_note_entry_id", "login_type", "ssh_key_data",
        "authenticator_key", "passkey_bindings", "custom_fields", "bitwarden_mode", "keepass_mode",
        "email", "wifi_metadata", "phone", "address_line", "city", "state", "zip_code", "country",
        "credit_card_number_plain", "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain",
    )

    /** 收敛前 Mdbx2 写入器（`Mdbx2Repository.passwordMutation`）的键清单（按源码产出顺序）。 */
    private val mdbx2WriterKeysBeforeU4 = listOf(
        "kind", "monica_entry_id", "room_id", "password_group_id", "website", "username",
        "app_package_name", "app_name", "password_plain", "monica_password_encoding",
        "notes", "sort_order", "is_favorite", "created_at", "category_id", "mdbx_folder_id",
        "bound_note_room_id", "bound_note_entry_id", "login_type", "ssh_key_data",
        "authenticator_key", "passkey_bindings", "custom_fields", "bitwarden_mode", "keepass_mode",
        "email", "wifi_metadata", "phone", "address_line", "city", "state", "zip_code", "country",
        "credit_card_number_plain", "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain",
    )

    /** legacy 侧产物：构建器输出即载荷（解密失败回退等敏感值机制保持在调用方）。 */
    private fun legacySidePayload(
        passwordPlain: String = "plain-pass",
        entry: PasswordEntry = this.entry,
    ): JSONObject = MdbxPasswordPayloadBuilder.build(
        entry = entry,
        passwordPlain = passwordPlain,
        authenticatorKeyPlain = "totp-plain",
        decryptSensitiveContent = { it },
        boundNoteEntryId = "note:native-1",
        customFieldRows = emptyList(),
    )

    /** Mdbx2 侧产物：构建器输出 + 既有明文契约满足后追加的写入器契约键。 */
    private fun mdbx2SidePayload(entry: PasswordEntry = this.entry): JSONObject =
        legacySidePayload(entry = entry).put("monica_password_encoding", "plaintext-v1")

    @Test fun writersProduceIdenticalKeySetsExceptTheContractEncodingKey() {
        val legacyKeys = legacySidePayload().keys().asSequence().toSet()
        val mdbx2Keys = mdbx2SidePayload().keys().asSequence().toSet()
        assertEquals(emptySet<String>(), mdbx2Keys - legacyKeys - "monica_password_encoding")
        assertEquals(setOf("monica_password_encoding"), mdbx2Keys - legacyKeys)
    }

    @Test fun legacyPayloadEqualsItsPreConvergenceKeySetPlusTheDeclaredSupersetAdditions() {
        val keys = legacySidePayload().keys().asSequence().toSet()
        assertEquals(
            "legacy 写入器收敛后的键集 = 既有键集 + superset 补齐键，且永不携带契约键",
            (legacyWriterKeysBeforeU4 + listOf("monica_entry_id", "password_group_id", "is_favorite", "created_at", "sso_provider")).toSet(),
            keys,
        )
        assertFalse(keys.contains("monica_password_encoding"))
    }

    @Test fun mdbx2PayloadEqualsItsPreConvergenceKeySetPlusSsoProviderAndKeepsTheMarker() {
        val keys = mdbx2SidePayload().keys().asSequence().toSet()
        assertEquals(
            "Mdbx2 写入器收敛后的键集 = 既有键集 + sso_provider，契约键保留",
            (mdbx2WriterKeysBeforeU4 + listOf("sso_provider")).toSet(),
            keys,
        )
        assertEquals("plaintext-v1", mdbx2SidePayload().getString("monica_password_encoding"))
    }

    @Test fun contractMarkerStaysOutWhenTheLegacyFallbackHandsDownCiphertext() {
        // R-A 表征：解密失败回退把密文原样交给构建器时，产物不得携带契约键——
        // 标记 + 密文回退并存会永久关闭修复/同步/自动填充三层安全网。
        val payload = legacySidePayload(passwordPlain = "monica:v1:undecryptable")
        assertFalse(payload.has("monica_password_encoding"))
        assertEquals("monica:v1:undecryptable", payload.getString("password_plain"))
    }

    @Test fun bothWritersDelegateToTheSharedBuilderAndGuardTheContractKey() {
        val legacySource = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxVaultStore.kt"
        ).readText()
        val mdbx2Source = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt"
        ).readText()
        val legacyBlock = legacySource
            .substringAfter("private suspend fun passwordEntryMutation(")
            .substringBefore("private suspend fun secureItemEntryMutation(")
        val mdbx2Block = mdbx2Source
            .substringAfter("private suspend fun passwordMutation(")
            .substringBefore("private suspend fun secureItemMutation(")

        assertTrue(
            "Legacy MDBX writer must build its payload via the shared builder.",
            legacyBlock.contains("MdbxPasswordPayloadBuilder.build(")
        )
        assertFalse(
            "Legacy MDBX writer must not inline a parallel payload key set.",
            legacyBlock.contains(".put(\"custom_fields\"")
        )
        assertFalse(
            "The legacy writer must never emit the monica_password_encoding contract key (R-A).",
            legacySource.contains(".put(\"monica_password_encoding\"")
        )
        assertTrue(
            "Mdbx2 must build its payload via the shared builder.",
            mdbx2Block.contains("MdbxPasswordPayloadBuilder.build(")
        )
        assertTrue(
            "Mdbx2 must add the contract key itself after resolving plaintext, exactly as today.",
            mdbx2Block.contains("payload.put(\"monica_password_encoding\", \"plaintext-v1\")")
        )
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
