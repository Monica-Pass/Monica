package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.Protection
import takagi.ru.monica.domain.entrymapping.VaultWriteMapping
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget

/**
 * Bitwarden 云端库写出映射声明（U5）：逐角色登记写侧结局，口径与
 * `BitwardenSyncService.passwordEntryToCipherRequest` / `passwordEntryToCipherUpdateRequest`
 * / `buildPasswordSystemFields`（同包顶层纯函数）及 `BitwardenSshKeyMapper` 的既有行为
 * 一致（语义归位表 Bitwarden 列）。声明是目标级的，逐条目分支（如 SSH 早返回）留在写入器。
 *
 * - 保护位口径：密钥/敏感材料通道（PASSWORD/TOTP/ATTACHMENT/SSH_KEY/WIFI_METADATA/
 *   PASSKEY_BINDING/PASSWORD_HISTORY）出口即密文或 TYPE_HIDDEN 受保护形态（ENCRYPTED）；
 *   显示级文本通道与目标级布尔/标识元数据按原样承载登记（PLAINTEXT，与 KeePass 列的
 *   基础字段口径一致）；自定义字段按逐字段保护位随行（PROTECTED）。
 * - fido2 声明（DD）：密码条目写出的 `login.fido2Credentials = emptyList()` 是注册级
 *   显式声明的既定语义——条目上的 Passkey 绑定已由 `monica_passkey_bindings` 加密字段
 *   携带。这仅保留绑定元数据，不代表复制了原生 Passkey 私钥或可用凭据；有绑定的
 *   跨库移动仍必须通过引用预检，不能靠该声明授权删源。以本 KDoc 与
 *   `BitwardenWriteMappingTest` / `BitwardenCipherProtocolTest` 的源码守护与请求断言承载。
 * - SORT_ORDER / CATEGORY 声明（DD）：Bitwarden 不承载 Monica 的本地排序与分类语义；
 *   分类仅由调用方显式选择目标 folderId，不是源分类字段的映射通道。两项均为零用户
 *   可见损失，不进降级报告、不触发删源前确认门。ICON / LINK_REFS 仍为 Notice。
 * - 绑定关系反向引用（BOUND_RELATIONS）的删源结局与重绑声明由 U6 核实后统一口径，
 *   本轮按现状态登记为通道（见归位表 Bitwarden 列"绑定 SecureItem / Passkey 反向引用"行）。
 */
object BitwardenWriteMapping : VaultWriteMapping {

    private const val FIELD_KEY_SEPARATOR = " + "

    /** 内容扩展家族：monica_* 系统键 + legacy 别名镜像键。 */
    private val contentExtensionFieldKeys = listOf(
        "monica_app_package", "appPackageName",
        "monica_app_name", "appName",
        "monica_email", "email",
        "monica_phone", "phone",
        "monica_address_line", "monica_city", "monica_state", "monica_zip_code", "monica_country",
        "address",
    ).joinToString(FIELD_KEY_SEPARATOR)

    /** type-1 兼容分支的 SSH 家族（type-5 原生条目走 sshKey 通道，见 [BitwardenSshKeyMapper]）。 */
    private val sshKeyFieldKeys = listOf(
        "monica_ssh_algorithm", "monica_ssh_key_size", "monica_ssh_public_key",
        "monica_ssh_private_key", "monica_ssh_fingerprint", "monica_ssh_comment", "monica_ssh_format",
    ).joinToString(FIELD_KEY_SEPARATOR)

    private val ssoFieldKeys = listOf("monica_login_type", "monica_sso_provider")
        .joinToString(FIELD_KEY_SEPARATOR)

    override val target: VaultWriteTarget = BitwardenTarget

    override fun outcome(role: EntryFieldRole, entry: takagi.ru.monica.data.PasswordEntry): FieldOutcome =
        if (role == EntryFieldRole.ICON && BitwardenEmojiIcon.fromEntry(entry) != null)
            Channel(BitwardenEmojiIcon.FIELD_PREFIX, Protection.ENCRYPTED)
        else outcome(role)

    override val declarations: Map<EntryFieldRole, FieldOutcome> = mapOf(
        EntryFieldRole.TITLE to Channel("cipher name", Protection.PLAINTEXT),
        EntryFieldRole.USERNAME to Channel("login.username", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD to Channel("login.password", Protection.ENCRYPTED),
        EntryFieldRole.URL to Channel("login.uris", Protection.PLAINTEXT),
        EntryFieldRole.NOTES to Channel("cipher notes", Protection.PLAINTEXT),
        EntryFieldRole.TOTP to Channel("login.totp", Protection.ENCRYPTED),
        EntryFieldRole.CUSTOM_FIELD to Channel("cipher fields", Protection.PROTECTED),
        EntryFieldRole.CONTENT_EXTENSIONS to Channel(contentExtensionFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.ATTACHMENT to Channel("premium-gated cipher attachment upload", Protection.ENCRYPTED),
        EntryFieldRole.PASSWORD_HISTORY to Channel("cipher passwordHistory", Protection.ENCRYPTED),
        EntryFieldRole.SSH_KEY to Channel(sshKeyFieldKeys, Protection.ENCRYPTED),
        EntryFieldRole.WIFI_METADATA to Channel("monica_wifi_data", Protection.ENCRYPTED),
        EntryFieldRole.SSO_PROVIDER to Channel(ssoFieldKeys, Protection.PLAINTEXT),
        EntryFieldRole.PASSKEY_BINDING to Channel("monica_passkey_bindings", Protection.ENCRYPTED),
        EntryFieldRole.ICON to FieldOutcome.Notice,
        EntryFieldRole.FAVORITE to Channel("favorite flag", Protection.PLAINTEXT),
        EntryFieldRole.SORT_ORDER to FieldOutcome.DeclaredDrop,
        EntryFieldRole.ARCHIVED to Channel("archivedDate", Protection.PLAINTEXT),
        // cipher 无本地分类的文件夹通道（folderId 是目标投影，不入字段映射通道）。
        EntryFieldRole.CATEGORY to FieldOutcome.DeclaredDrop,
        EntryFieldRole.ENTRY_UUID to Channel("server-assigned cipher uuid", Protection.PLAINTEXT),
        // 无绑定笔记通道（绑定笔记链接声明提示丢弃，归位表 Bitwarden 列）。
        EntryFieldRole.LINK_REFS to FieldOutcome.Notice,
        // U6 待核实：source-bound relation（SecureItem/Passkey boundPasswordId）删源结局核实后统一口径。
        EntryFieldRole.BOUND_RELATIONS to Channel("source-bound relation", Protection.PLAINTEXT),
    )

    private fun Channel(fieldKey: String, protection: Protection) =
        FieldOutcome.Channel(fieldKey, protection)
}
