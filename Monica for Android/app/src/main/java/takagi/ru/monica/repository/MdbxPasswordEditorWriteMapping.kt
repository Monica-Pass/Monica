package takagi.ru.monica.repository

import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.MdbxTarget
import takagi.ru.monica.domain.entrymapping.Protection
import takagi.ru.monica.domain.entrymapping.VaultWriteMapping
import takagi.ru.monica.domain.entrymapping.VaultWriteRoute
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget

/** MDBX 原生密码编辑器写通道（保存与批量复制共用 `MdbxPasswordEditor`）。 */
data object MdbxNativeEditorRoute : VaultWriteRoute

/**
 * MDBX 原生编辑器写出映射声明。载荷键以 [MdbxPasswordEditorPayload.ownedPayloadKeys] 为准；
 * 编辑器只补丁式修改自有字段，原有未知键继续保留，因此最终 payload 不必是该集合的子集。
 *
 * 与 [MdbxWriteMapping] 的默认可移植构建器通道不同，本通道不产出 `monica_entry_id`、
 * `room_id`、`category_id`、`bitwarden_mode` 或 `keepass_mode`。条目标识与分类分别由
 * 原生 object id 和 Collection 承载，载荷内只保留编辑器实际使用的兼容提示。
 */
object MdbxPasswordEditorWriteMapping : VaultWriteMapping {

    private const val FIELD_KEY_SEPARATOR = " + "

    private val contentExtensionFieldKeys = listOf(
        "app_package_name", "app_name", "email", "phone",
        "address_line", "city", "state", "zip_code", "country",
        "credit_card_number_plain", "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain",
    ).joinToString(FIELD_KEY_SEPARATOR)

    private val categoryProjectionFieldKeys = listOf(
        "mdbx_folder_id", "kind", "password_group_id", "created_at",
    ).joinToString(FIELD_KEY_SEPARATOR)

    override val target: VaultWriteTarget = MdbxTarget
    override val route: VaultWriteRoute = MdbxNativeEditorRoute

    override val declarations: Map<EntryFieldRole, FieldOutcome> = mapOf(
        EntryFieldRole.TITLE to Channel("native object title", Protection.PLAINTEXT),
        EntryFieldRole.USERNAME to Channel("username", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD to Channel("password_plain + password + monica_password_encoding", Protection.ENCRYPTED),
        EntryFieldRole.URL to Channel("website", Protection.PLAINTEXT),
        EntryFieldRole.NOTES to Channel("notes", Protection.PLAINTEXT),
        EntryFieldRole.TOTP to Channel("authenticator_key", Protection.ENCRYPTED),
        EntryFieldRole.CUSTOM_FIELD to Channel("custom_fields + customFields", Protection.PROTECTED),
        EntryFieldRole.CONTENT_EXTENSIONS to Channel(contentExtensionFieldKeys, Protection.ENCRYPTED),
        // 编辑器不重建附件；原生附件随既有对象保留。
        EntryFieldRole.ATTACHMENT to Channel("native-attachment-retention", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD_HISTORY to FieldOutcome.Notice,
        EntryFieldRole.SSH_KEY to Channel("login_type + ssh_key_data", Protection.ENCRYPTED),
        EntryFieldRole.WIFI_METADATA to Channel("wifi_metadata", Protection.ENCRYPTED),
        EntryFieldRole.SSO_PROVIDER to Channel("sso_provider", Protection.PLAINTEXT),
        EntryFieldRole.PASSKEY_BINDING to Channel("passkey_bindings", Protection.PLAINTEXT),
        EntryFieldRole.ICON to FieldOutcome.Notice,
        EntryFieldRole.FAVORITE to Channel("is_favorite", Protection.PLAINTEXT),
        EntryFieldRole.SORT_ORDER to Channel("sort_order", Protection.PLAINTEXT),
        EntryFieldRole.ARCHIVED to Channel("is_archived", Protection.PLAINTEXT),
        EntryFieldRole.CATEGORY to Channel("native collection + $categoryProjectionFieldKeys", Protection.PLAINTEXT),
        EntryFieldRole.ENTRY_UUID to Channel("native object id", Protection.PLAINTEXT),
        EntryFieldRole.LINK_REFS to Channel("bound_note_entry_id + bound_note_room_id", Protection.PLAINTEXT),
        EntryFieldRole.BOUND_RELATIONS to Channel("source-bound relation", Protection.PLAINTEXT),
    )

    private fun Channel(fieldKey: String, protection: Protection) =
        FieldOutcome.Channel(fieldKey, protection)
}
