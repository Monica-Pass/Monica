# Monica Android 1.0.335 · Ononoki Yotsugi

状态 / Status: 未发布 / Unreleased

## 中文

- [#204](https://github.com/Monica-Pass/Monica/issues/204)：修复部分 Android 设备同步 Bitwarden 时，因密码历史时间带有 `+00:00` 等时区偏移而漏掉整条登录记录的问题。编辑后仍保留原有密码历史。
- 从 Edge 网页表单打开自动填充时，Monica 现在会显示当前域名并推荐本站账号；无法确认网站时会提示。兼容模式下识别出注册或重置页面时，不会把已保存的密码填入新密码框。
- 修复了 KeePass 账号出现在 Monica 的推荐列表、却没有出现在 Android 系统自动填充菜单的问题。现在，已解锁 KDBX 库中的匹配账号可以和本地账号一起选择。已锁定的库不显示；选择账号后仍按自动填充设置验证身份。
- 在 Android 9 及以上版本，登录时先输入部分手机号或账号，系统不再因这些文字而筛掉「Monica 自动填充」入口。具体账号仍按原规则匹配。
- 设置 → 自动填充与通行密钥中可为新通行密钥启用 WebAuthn PRF，默认关闭。仅在网站请求且保存到本地、KeePass 或 MDBX 时生效；已有密钥不变。含 PRF 的密钥标明不能迁入 Bitwarden，无法保留 PRF 的移动和复制会被阻止。通过 Android 向其他密码管理器发送凭据时，会跳过未验证可保留 PRF 的通行密钥，并保留原件。

## English

- [#204](https://github.com/Monica-Pass/Monica/issues/204): Fixed a Bitwarden sync failure on older Android versions when a password history timestamp used a numeric offset such as `+00:00`. The login now syncs and editing it preserves the original history.
- Opening autofill from an Edge web form now shows the current domain and suggests matching logins, or tells you when the website address is unavailable. In compatibility mode, recognized registration and reset forms leave new passwords unfilled when selecting a saved login.
- Fixed an issue where KeePass logins appeared in Monica’s suggestions but were missing from the Android autofill menu. Matching logins from open KDBX vaults now appear alongside local accounts. Locked vaults stay hidden, and selecting a login still follows your autofill verification setting.
- On Android 9 and later, typing part of a phone number or username no longer filters the Monica autofill picker out of the suggestions. Individual logins still follow the usual matching rules.
- WebAuthn PRF for new passkeys is off by default. Enable it in Autofill & passkey settings for sites that request PRF with local, KeePass or MDBX vaults. Existing passkeys are unchanged. PRF passkeys are marked as incompatible with Bitwarden; moves and copies that cannot preserve PRF are blocked. Android transfers to other password managers skip PRF passkeys if the receiver has no verified support, keeping the originals.
