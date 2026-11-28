package takagi.ru.monica.domain.entrymapping

/**
 * Monica 本地（Room）写出映射声明。该目标无格式专有拼写——通道键引用公共模型列名
 * 与本地侧表，因此驻 domain 包（KTD-1）。
 *
 * 声明口径与 `PasswordViewModel.copyPasswordToMonicaLocal` / `buildMonicaLocalCopy`
 * 的既有行为一致：内容列随行复制、自定义字段行复制（空标题/空值过滤为复制管道语义，
 * 通道声明为 PROTECTED——值按 `is_protected` 显示语义随行）、历史行复制（U6 物化）。
 * 新建条目标识为复制固有语义（DD，见归位表）。
 */
object MonicaLocalWriteMapping : VaultWriteMapping {

    override val target: VaultWriteTarget = MonicaLocalTarget

    override val declarations: Map<EntryFieldRole, FieldOutcome> = mapOf(
        EntryFieldRole.TITLE to Channel("PasswordEntry.title", Protection.PLAINTEXT),
        EntryFieldRole.USERNAME to Channel("PasswordEntry.username", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD to Channel("PasswordEntry.password", Protection.ENCRYPTED),
        EntryFieldRole.URL to Channel("PasswordEntry.website", Protection.PLAINTEXT),
        EntryFieldRole.NOTES to Channel("PasswordEntry.notes", Protection.PLAINTEXT),
        EntryFieldRole.TOTP to Channel("PasswordEntry.authenticatorKey", Protection.ENCRYPTED),
        EntryFieldRole.CUSTOM_FIELD to Channel("room:custom_fields", Protection.PROTECTED),
        EntryFieldRole.CONTENT_EXTENSIONS to Channel("PasswordEntry content columns", Protection.PLAINTEXT),
        EntryFieldRole.ATTACHMENT to Channel("attachment-clone", Protection.PLAINTEXT),
        EntryFieldRole.PASSWORD_HISTORY to Channel("room:password_history", Protection.ENCRYPTED),
        EntryFieldRole.SSH_KEY to Channel("PasswordEntry.sshKeyData", Protection.ENCRYPTED),
        EntryFieldRole.WIFI_METADATA to Channel("PasswordEntry.wifiMetadata", Protection.PLAINTEXT),
        EntryFieldRole.SSO_PROVIDER to Channel("PasswordEntry.ssoProvider", Protection.PLAINTEXT),
        EntryFieldRole.PASSKEY_BINDING to Channel("PasswordEntry.passkeyBindings", Protection.PLAINTEXT),
        EntryFieldRole.ICON to Channel("PasswordEntry.customIcon columns", Protection.PLAINTEXT),
        EntryFieldRole.FAVORITE to Channel("PasswordEntry.isFavorite", Protection.PLAINTEXT),
        EntryFieldRole.SORT_ORDER to Channel("PasswordEntry.sortOrder", Protection.PLAINTEXT),
        EntryFieldRole.ARCHIVED to Channel("PasswordEntry.isArchived", Protection.PLAINTEXT),
        EntryFieldRole.CATEGORY to Channel("target-scoped category", Protection.PLAINTEXT),
        EntryFieldRole.ENTRY_UUID to FieldOutcome.DeclaredDrop,
        EntryFieldRole.LINK_REFS to Channel("PasswordEntry.ssoRefEntryId/boundNoteId", Protection.PLAINTEXT),
        EntryFieldRole.BOUND_RELATIONS to Channel("source-entry bound relation", Protection.PLAINTEXT),
    )

    private fun Channel(fieldKey: String, protection: Protection) =
        FieldOutcome.Channel(fieldKey, protection)
}
