package takagi.ru.monica.repository

import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.MdbxTarget
import takagi.ru.monica.domain.entrymapping.Protection
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteMapping

/**
 * MDBX 默认可移植构建器通道的写出映射声明（U4）：逐角色登记写侧结局，口径与
 * `MdbxVaultStore.passwordEntryMutation` / `Mdbx2Repository.passwordMutation` 经
 * `MdbxPasswordPayloadBuilder` 收敛后的载荷键集一致（语义归位表 MDBX 列）。本文件驻
 * repository/，通道键直接引用 MDBX 载荷键拼写；权威集合是
 * `MdbxPasswordPayloadBuilder.payloadKeys`，一一对应由 `MdbxRegistryCoverageTest` 钉住。
 *
 * 本映射沿用 [takagi.ru.monica.domain.entrymapping.DefaultWriteRoute]，服务导入批次与
 * 数据库管理器的可移植传输（跨库移入 MDBX）。原生编辑保存与批量复制使用
 * [MdbxPasswordEditorWriteMapping] 的独立路由；两条通道的键集与语义分别登记，不相互冒充。
 *
 * 保护位口径：
 * - `password_plain`/`authenticator_key` 及卡号/CVV 内容键为 ENCRYPTED——调用方把本地密文
 *   解出为可搬运明文后写入引擎整体加密的载荷（传输出口为受保护形态）；
 * - `wifi_metadata`（可能携带 WiFi 凭据材料）与 `ssh_key_data`（私钥材料，随 `login_type`
 *   分发）同为 ENCRYPTED；
 * - `custom_fields` 为 PROTECTED——逐字段 `is_protected` 显示保护位随行；
 * - 其余文本/标识通道原样承载（PLAINTEXT）。
 *
 * 降级声明：本构建器通道的密码历史、图标与归档均不写载荷键（Notice，进降级报告）。
 * 绑定关系（SecureItem/Passkey 的 boundPasswordId 反向引用）按归位表"核实后声明"登记为
 * 通道占位，由 U6 核实后定型。
 */
object MdbxWriteMapping : VaultWriteMapping {

    private const val FIELD_KEY_SEPARATOR = " + "

    /** 内容扩展组通道键（`wifi_metadata` 归 WIFI_METADATA 角色，不在本组）。 */
    private val contentExtensionFieldKeys = listOf(
        "app_package_name", "app_name", "email", "phone",
        "address_line", "city", "state", "zip_code", "country",
        "credit_card_number_plain", "credit_card_holder", "credit_card_expiry", "credit_card_cvv_plain",
    ).joinToString(FIELD_KEY_SEPARATOR)

    /**
     * 目标域投影元数据通道（分类归位表口径：不入跨格式字段通道）——分类/原生文件夹、
     * 载荷类型判别、编辑器组合身份、创建时间戳、外部库归属标志。
     */
    private val categoryProjectionFieldKeys = listOf(
        "category_id", "mdbx_folder_id", "kind", "password_group_id",
        "created_at", "bitwarden_mode", "keepass_mode",
    ).joinToString(FIELD_KEY_SEPARATOR)

    override val target: VaultWriteTarget = MdbxTarget

    override val declarations: Map<EntryFieldRole, FieldOutcome> = mapOf(
        // 标题不入载荷 JSON，随 mutation 的原生 title 字段写出（两写入器一致）。
        EntryFieldRole.TITLE to Channel("native object title", Protection.PLAINTEXT),
        EntryFieldRole.USERNAME to Channel("username", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD to Channel("password_plain", Protection.ENCRYPTED),
        EntryFieldRole.URL to Channel("website", Protection.PLAINTEXT),
        EntryFieldRole.NOTES to Channel("notes", Protection.PLAINTEXT),
        EntryFieldRole.TOTP to Channel("authenticator_key", Protection.ENCRYPTED),
        EntryFieldRole.CUSTOM_FIELD to Channel("custom_fields", Protection.PROTECTED),
        EntryFieldRole.CONTENT_EXTENSIONS to Channel(contentExtensionFieldKeys, Protection.ENCRYPTED),
        // 附件为 Monica 侧本地克隆 + 完整性校验 + 回滚（非载荷键）。
        EntryFieldRole.ATTACHMENT to Channel("local-attachment-clone", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD_HISTORY to FieldOutcome.Notice,
        EntryFieldRole.SSH_KEY to Channel("login_type + ssh_key_data", Protection.ENCRYPTED),
        EntryFieldRole.WIFI_METADATA to Channel("wifi_metadata", Protection.ENCRYPTED),
        EntryFieldRole.SSO_PROVIDER to Channel("sso_provider", Protection.PLAINTEXT),
        EntryFieldRole.PASSKEY_BINDING to Channel("passkey_bindings", Protection.PLAINTEXT),
        EntryFieldRole.ICON to FieldOutcome.Notice,
        EntryFieldRole.FAVORITE to Channel("is_favorite", Protection.PLAINTEXT),
        EntryFieldRole.SORT_ORDER to Channel("sort_order", Protection.PLAINTEXT),
        EntryFieldRole.ARCHIVED to FieldOutcome.Notice,
        EntryFieldRole.CATEGORY to Channel(categoryProjectionFieldKeys, Protection.PLAINTEXT),
        // 原生条目标识：mutation projectId/entryId 承载，载荷内以 monica_entry_id/room_id 镜像。
        EntryFieldRole.ENTRY_UUID to Channel("monica_entry_id + room_id", Protection.PLAINTEXT),
        // 绑定笔记链接（归位表 MDBX 列现状：bound_note_* 载荷键）。
        EntryFieldRole.LINK_REFS to Channel("bound_note_room_id + bound_note_entry_id", Protection.PLAINTEXT),
        // 绑定关系反向引用：U6 核实删源结局后定型（归位表"核实后声明"占位）。
        EntryFieldRole.BOUND_RELATIONS to Channel("source-bound relation", Protection.PLAINTEXT),
    )

    private fun Channel(fieldKey: String, protection: Protection) =
        FieldOutcome.Channel(fieldKey, protection)
}
