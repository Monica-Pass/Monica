# Monica Android 1.0.335 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- 修复了 KeePass 账号出现在 Monica 的推荐列表、却没有出现在 Android 系统自动填充菜单的问题。现在，已解锁 KDBX 库中的匹配账号可以和本地账号一起选择。已锁定的库不显示；选择账号后仍按自动填充设置验证身份。
- 在 Android 9 及以上版本，登录时先输入部分手机号或账号，系统不再因这些文字而筛掉「Monica 自动填充」入口。具体账号仍按原规则匹配。
- 当网站请求 WebAuthn PRF 时，新建到本地、KeePass 或 MDBX 库的通行密钥可在注册和登录时为该网站派生加密密钥。保存到 Bitwarden 时仍可正常注册，网站会收到不支持 PRF 的结果。

## English

- Fixed an issue where KeePass logins appeared in Monica’s suggestions but were missing from the Android autofill menu. Matching logins from open KDBX vaults now appear alongside local accounts. Locked vaults stay hidden, and selecting a login still follows your autofill verification setting.
- On Android 9 and later, typing part of a phone number or username no longer filters the Monica autofill picker out of the suggestions. Individual logins still follow the usual matching rules.
- Sites that request WebAuthn PRF can now derive encryption keys at registration and sign-in with new passkeys saved to local, KeePass or MDBX vaults. Passkeys saved to Bitwarden still register normally and report that PRF is unavailable.
