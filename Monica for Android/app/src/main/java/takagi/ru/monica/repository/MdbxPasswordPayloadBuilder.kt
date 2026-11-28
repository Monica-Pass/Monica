package takagi.ru.monica.repository

import org.json.JSONArray
import org.json.JSONObject
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.explicitPasswordGroupId

/**
 * MDBX 密码条目载荷的单一共享构建器（U4/KTD-3）：`MdbxVaultStore.passwordEntryMutation`（legacy）
 * 与 `Mdbx2Repository.passwordMutation`（rust）都委托它产出 payload JSON，消除两个载荷写入器的键集分歧。
 *
 * 键集契约：两写入器既有键的并集 + `sso_provider`（归位表 C-Fix：`sso_provider` 此前缺失于两个
 * 载荷写入器、仅 editor `encode`/`decode` 携带——本构建器按 editor 通道的写出口径补齐，空值不产出，
 * 读侧 decode 对缺失键回落 ""。MDBX 跨端契约 §4/§5 允许已知类型新增字段、未知键保留、拼写不归一化）。
 *
 * 契约键例外（KTD-3/R-A）：本构建器【永不】产出 `monica_password_encoding`。仅 Mdbx2 写入器在按其
 * 既有明文契约解析出 `password_plain` 之后自行追加 "plaintext-v1" 标记；legacy 写入器（解密失败回退
 * 路径）保持永不携带标记——标记与密文回退并存会永久关闭修复/同步/自动填充三层安全网。
 *
 * 敏感值出口（R11）：构建器只接收调用方已解析的值，自身不做任何解密——legacy 侧
 * `portableSensitiveValueForMdbx`（含解密失败回退）与 Mdbx2 侧明文契约（`decryptSensitiveValue`）
 * 保持在各自写入器内。mutation 形状差异（legacyEntryId vs folderId）同样留在各写入器。
 *
 * 键产出顺序沿用 Mdbx2 写入器的既有顺序（legacy 侧仅补齐 superset 键；两个引擎可能归一化键序，
 * 跨端契约关心字段而非顺序）。org.json 语义：`put(name, null)` 等价于移除该键——可空列
 * （category_id/password_group_id/mdbx_folder_id/bound_note_*）为 null 时与两个既有写入器一致地
 * 不产出该键；空白字符串键原样产出。
 */
internal object MdbxPasswordPayloadBuilder {

    /**
     * 载荷键拼写与产出顺序的单一权威清单（R12 覆盖对照的构建器侧权威集合；
     * 与 editor 通道重叠的拼写一致性由 [takagi.ru.monica.repository.MdbxPasswordEditorPayload]
     * 拼写守护测试钉住，editor 文件行为不动）。
     */
    internal val payloadKeys: List<String> = listOf(
        "kind", "monica_entry_id", "room_id", "password_group_id",
        "website", "username", "app_package_name", "app_name",
        "password_plain", "notes", "sort_order", "is_favorite", "created_at",
        "category_id", "mdbx_folder_id",
        "bound_note_room_id", "bound_note_entry_id",
        "login_type", "sso_provider", "ssh_key_data",
        "authenticator_key", "passkey_bindings", "custom_fields",
        "bitwarden_mode", "keepass_mode",
        "email", "wifi_metadata", "phone", "address_line", "city", "state", "zip_code", "country",
        "credit_card_number_plain", "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain",
    )

    /**
     * 构建密码条目载荷。调用方按各自既有机制传入已解析值：
     * [passwordPlain]/[authenticatorKeyPlain] 为解析后的出口值，[decryptSensitiveContent] 承载
     * 内容扩展组（卡号/CVV）的既有解密机制，[boundNoteEntryId] 为既有绑定笔记原生 id 的解析结果，
     * [customFieldRows] 为按条目 id 读出的自定义字段行。
     */
    fun build(
        entry: PasswordEntry,
        passwordPlain: String,
        authenticatorKeyPlain: String,
        decryptSensitiveContent: (String) -> String,
        boundNoteEntryId: String?,
        customFieldRows: List<CustomField>,
    ): JSONObject {
        val payload = JSONObject()
            .put("kind", "password")
            .put("monica_entry_id", mdbxPasswordObjectId(entry))
            .put("room_id", entry.id)
            .put("password_group_id", entry.explicitPasswordGroupId())
            .put("website", entry.website)
            .put("username", entry.username)
            .put("app_package_name", entry.appPackageName)
            .put("app_name", entry.appName)
            .put("password_plain", passwordPlain)
            .put("notes", entry.notes)
            .put("sort_order", entry.sortOrder)
            .put("is_favorite", entry.isFavorite)
            .put("created_at", entry.createdAt.time)
            .put("category_id", entry.categoryId)
            .put("mdbx_folder_id", entry.mdbxFolderId)
            .put("bound_note_room_id", entry.boundNoteId)
            .put("bound_note_entry_id", boundNoteEntryId)
            .put("login_type", entry.loginType)
        // Editor 通道口径：SSO 提供方仅在非空时产出（decode 对缺失键回落 ""）。
        if (entry.ssoProvider.isNotBlank()) payload.put("sso_provider", entry.ssoProvider)
        payload
            .put("ssh_key_data", entry.sshKeyData)
            .put("authenticator_key", authenticatorKeyPlain)
            .put("passkey_bindings", entry.passkeyBindings)
            .put("custom_fields", customFieldsPayload(customFieldRows))
            .put("bitwarden_mode", entry.bitwardenVaultId != null)
            .put("keepass_mode", entry.keepassDatabaseId != null)
        MdbxPasswordContentFields.writeTo(payload, entry, decryptSensitiveContent)
        return payload
    }

    /**
     * 自定义字段通道的共享形状（`title`/`value`/`is_protected`/`sort_order`）：沿用两个写入器
     * 的既有口径——空标题过滤、按 (sort_order, id) 排序、标题不归一化（跨端契约 §5）。
     */
    private fun customFieldsPayload(fields: List<CustomField>): JSONArray =
        JSONArray().also { array ->
            fields
                .filter { it.title.isNotBlank() }
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                .forEach { field ->
                    array.put(
                        JSONObject()
                            .put("title", field.title)
                            .put("value", field.value)
                            .put("is_protected", field.isProtected)
                            .put("sort_order", field.sortOrder)
                    )
                }
        }
}
