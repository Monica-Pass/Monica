# Monica Android · 未发布 / Unreleased

## 中文

- 在 Monica 中已解锁 KeePass 库时，匹配的登录账号可以直接出现在 Android 系统自动填充下拉中，与本地账号一起选择。锁着的库不显示；点选后仍按自动填充设置验证身份。

## English

- Matching logins from a KeePass vault already open in Monica now appear alongside local accounts in the Android autofill menu. Locked vaults stay hidden, and selecting a login still follows your autofill verification setting.

# Monica Android 1.0.334 · Hanekawa Tsubasa

发布日期 / Released: 2026-12-10

## 中文

### 跨库移动与复制

- **确认哪些内容能带走**：目标库不能完整保存内容时，可在写入前按条目查看并选择；后来发现的损失需要重新确认。确认弹窗遵循防截图设置。复制始终保留原件；移动时若源库已锁定、条目已变或绑定无法保留，不会删除受影响的原件。中途取消会停止后续删除，结果分别列出已删和保留的数量；恢复不完整时会提示重新检查（[PR #201](https://github.com/Monica-Pass/Monica/pull/201)）。
- **本地密码与 Bitwarden 往返**：emoji 图标可加密同步，在另一台设备的 Monica 中还原；上传的图片图标仍会提示不兼容。绑定笔记可选带一份加密副本，原笔记留在本地。移回时可恢复绑定，不覆盖后来修改的笔记。带图片、附件或过大的笔记不会作为残缺的副本上传。服务器已完整确认的密码可以直接移回，否则会提示先同步。
- **批量操作与附件**：移入免费 Bitwarden 账号时，带附件的密码只复制条目，原件和文件留在源库，同批其他可转移条目照常处理。如果选中了带图片或附件的独立笔记，转往 Bitwarden 会先说明原因，整批不写入。笔记和验证码只在目标写入成功后计数；复制验证码到 KeePass 会保留所选分组。两个 Bitwarden 账号之间请先复制，确认目标已同步后再删原件。
- **KeePass 与 MDBX**：批量复制保留目标能存储的自定义字段、空值和保护标记。独立本地密码可连同历史移入可写的内部 KeePass 库，读回核对后才删除原件。原生 KeePass 历史不在转换范围内；无法保留的重复字段、保留名称、插件字段或原生引用会阻止相应操作。MDBX 跨库复制可处理多层本地密文；将已归档条目移到 Monica 分类时，失败或取消会恢复未移走条目的归档状态。

### Bitwarden、备份与解锁

- **同步与重试**：普通登录条目有自定义字段不可读时，会提示并同步已验证的部分，保留原密文与本地修改，暂停该条目上传（[PR #198](https://github.com/Monica-Pass/Monica/pull/198)）。单条失败不再阻断其他可读条目，也不会更新上次成功时间。上传和确认使用同一已验证账号；新建登录的回执未齐或匹配不唯一时不会重复创建，服务器账号不符时需重新登录（[PR #202](https://github.com/Monica-Pass/Monica/pull/202)）。
- **加密格式**：支持 Type 7（XChaCha20-Poly1305、XAES-256-GCM）和第 1 版整条加密的登录、笔记、卡片、身份及 SSH 密钥。编辑保留原格式和未知数据；旧 Type 2 继续可用，重新加密后也能匹配密码历史和删除回执。不会自动转换密码库或升级账号安全状态。无法完整保留的整条记录不能复制或跨库移动，但仍可移到同一账号的其他文件夹。
- **WebDAV 与文件夹备份**：可直接备份到所填的 WebDAV 地址，也可指定子目录。修复了特殊字符、IPv6 地址和目录大小写问题；旧配置保留默认目录（[PR #197](https://github.com/Monica-Pass/Monica/pull/197)）。备份页适配宽屏、大字号和从右到左的布局。修改 KeePass WebDAV 地址或凭据后，下次连接从根目录开始，旧目录和待确认操作会清除。Android 8、9 会先确认已在所选目录新建文件，再写入备份内容。
- **本地主密码**：继续使用 PBKDF2-SHA256（60 万次）。旧版 10 万次凭据在成功解锁后升级，原数据密钥和记录密文不变。移除了未发布的本地 Argon2id 格式；备份、KeePass 和 Bitwarden 的加密格式不受影响。

### 密码详情与编辑

- **多账号条目**：本地或已解锁的 Bitwarden 条目详情完整载入后，点编辑即可输入，验证码从第一帧就显示在所属账号下。可在来源核对通过后保存，核对不会覆盖刚输入的内容。详情与编辑往返沿用列表进入详情的淡入淡出和轻微缩放；取消返回时账号和验证码保持原位。需要重新读取时，标题栏会显示进度。
- **密码与图片附件**：长密码平滑展开，点隐藏立即收起；密码和验证码共用点按菜单。图片附件解码完成就显示，不再先闪出灰色图标，也没有额外的等待动画。同一前台会话再次打开本地密码时，可直接显示未变的缩略图。
- **二维码与扫码**：详情里可在同一面板切换二维码和条形码。编辑二维码时可从「添加内容」加入笔记、证件和账单地址，已保存的内容仍直接显示。普通、通行密钥和 Steam 扫码共用取景框和操作区，横屏可用侧栏选择操作。
- **笔记、生成器与导入**：笔记编辑和预览切换更平滑，全屏控件更易点按。修复密码生成器弹层接近全屏时下拉反复回跳；导入页移除了常驻提示卡和文件选择框描边。

### 自动填充与验证

- **身份与银行卡填充**：「身份填充增强」默认关闭。开启后可填写明确标注的姓名、邮编、地址和中文省市选项；表单增加字段后会优先推荐上次选择的身份，不猜测模糊选项。只读、禁用、隐藏或明确排除的字段会跳过；银行卡填充也能识别部分标注表单的配套字段，避免混入地址或注册资料。
- **选择、复制与网址匹配**：横屏下搜索、筛选和密码列表一起滚动，内联候选更容易区分账号和密码。通知回填缺少无障碍服务时，可返回表单使用系统候选或逐项复制。Android 13 及以上未授予通知权限时，智能复制只复制第一项。相同的旧网址规则保存时会合并，不再阻止编辑；冲突或损坏的规则仍会阻止覆盖。
- **验证器**：名称含 `steam` 或 `yandex` 不再改变普通 TOTP 的算法，算法以已保存的类型或 URI 中的明确标记为准。受影响的条目可按原配置改回 TOTP 并保存。（[#199](https://github.com/Monica-Pass/Monica/issues/199)）
- **物理安全密钥**：修复部分 USB 密钥无法识别的问题。可信浏览器按已安装应用的签名授权，撤销立即生效，换签名后需重新确认。连接、PIN 和凭据管理按操作分组，页面与弹窗跟随界面缩放和防截图设置。（[PR #200](https://github.com/Monica-Pass/Monica/pull/200)）

### 设置与密码库管理

- **搜索与触摸反馈**：设置搜索从右下角展开并跟随键盘，搜索结果平滑切换，自动填充分组可搜索定位。安全分析卡随下拉展开。设置搜索的展开和关闭、各页新建按钮，以及详情中的复制、显示或隐藏、收藏、编辑、归档和删除，均遵循震动开关与强度。设置、详情和操作提示随应用语言切换。
- **关于与 Monica Plus**：「检查更新」第二行显示「发现新版本」和版本号，或「当前为最新版本」；尚未检查和检查失败也有各自的提示。「自动检查更新」可点按整行切换，「支持作者」只占一行。Plus 的已激活和未激活卡片适配深浅色、大字号和从右到左的布局。
- **密码库管理**：MDBX 与 KeePass 的库卡片、创建／打开页面和 WebDAV 控件统一分组，操作适配大字、横屏与减少动画。选库卡片随内容调整高度；KeePass 建库、解锁选项和 Tiga 档位切换更连贯，原配色与安全档位不变。Bitwarden 设置重新分组，添加按钮回到右下角；仅本机保存的账号备注也显示在选库入口。

## English

### Moving and copying between vaults

- **Review what each entry can carry.** If a destination cannot store everything, review the affected fields before writing. A newly detected loss needs fresh approval. The dialog respects screenshot protection. Copies keep the source. A locked vault, a changed entry or a link that cannot be preserved prevents removal of the affected original. Cancelling stops further deletions. The result counts originals removed and retained and flags any incomplete recovery ([PR #201](https://github.com/Monica-Pass/Monica/pull/201)).
- **Local logins and Bitwarden.** Emoji icons sync in an encrypted field and can be restored in Monica on another device; uploaded image icons still trigger a warning. You can include an encrypted copy of a linked note. The original stays local, and restoring the link on return does not overwrite a note edited since the transfer. Notes with images or files, or too large to fit, are never uploaded as partial copies. You can move the login back once the server confirms the full record; otherwise Monica asks you to sync first.
- **Batches and attachments.** Moving a login with attachments to a free Bitwarden account copies the login without files and leaves the original and files in place. Other eligible items continue. Selecting a separate note with images or files for transfer to Bitwarden stops the batch with an explanation before writing. Notes and authenticators count only after the destination write; KeePass authenticator copies use the selected group. Between Bitwarden accounts, copy first and verify sync before deleting the original.
- **KeePass and MDBX.** Batch copies keep custom fields the destination can store, including empty values and protection flags. A standalone local login can carry its history into a writable internal KeePass file; Monica reads it back before removing the source. This does not convert native KeePass history. KeePass operations stop if they cannot preserve duplicate, reserved or plugin fields or native references. Portable MDBX copies handle nested local encryption. When moving archived entries to a Monica category, cancellation or failure restores the archive state of entries not moved.

### Bitwarden, backups and unlocking

- **Sync and retries.** If a custom field in an ordinary login is unreadable, Monica warns, syncs the verified fields, retains the original ciphertext and local edits, and pauses uploads for that entry ([PR #198](https://github.com/Monica-Pass/Monica/pull/198)). Other readable entries can still sync; a partial run keeps the previous success time. Uploads and acknowledgments use the same verified account. An incomplete or ambiguous response does not trigger a second create for a pending login; a server account mismatch requires signing in again ([PR #202](https://github.com/Monica-Pass/Monica/pull/202)).
- **Encryption formats.** Type 7 (XChaCha20-Poly1305 and XAES-256-GCM) and version 1 sealed logins, notes, cards, identities and SSH keys are supported. Edits retain the original format and unknown data. Type 2 still works, and re-encryption no longer breaks history matching or deletion acknowledgments. Monica does not convert vaults or upgrade account security state automatically. Sealed records cannot be copied or moved across vaults when their contents cannot be fully preserved; moving them between folders in the same account still works.
- **WebDAV and folder backups.** Back up directly to the WebDAV URL you enter or choose a subfolder. Paths with special characters, IPv6 addresses and case-sensitive names now work; existing configurations keep their default folder ([PR #197](https://github.com/Monica-Pass/Monica/pull/197)). Backup screens adapt to wide displays, large text and right-to-left layouts. Changing the address or credentials for KeePass WebDAV clears the old folder and pending actions; the new connection starts at its root. On Android 8 and 9, Monica verifies that the new file exists in the selected folder before writing the backup.
- **Local master password.** Monica continues to use PBKDF2-SHA256 with 600,000 iterations. Older 100,000-iteration credentials upgrade after a successful unlock without changing the data key or record ciphertext. The unreleased local Argon2id format was removed; encryption for backups, KeePass and Bitwarden is unchanged.

### Password details and editing

- **Multi-account logins.** Open Edit on a fully loaded local or unlocked Bitwarden item and start typing immediately, with each code under its own account. Save becomes available after the source check without replacing your edits. Opening and leaving Edit uses the same fade and slight zoom as opening a detail from the list. Cancelling keeps accounts and codes in place; a fresh read is indicated in the toolbar.
- **Passwords and image attachments.** Long passwords expand smoothly and hide immediately. Passwords and codes share a tap menu. Image thumbnails appear as soon as they decode, without a generic icon flashing first or an extra loading animation. Reopening a local login in the same foreground session can show its unchanged thumbnail immediately.
- **QR entries and scanning.** Switch between QR and barcode in one detail panel. Use Add content to add notes, documents or billing addresses to a QR entry; saved content stays visible. Regular, passkey and Steam scans share a viewfinder and actions, with a sidebar in landscape.
- **Notes, generator and import.** Notes switch more smoothly between editing and preview, with larger controls in fullscreen mode. Dragging down a nearly full-height password generator no longer makes it snap back repeatedly. The import page drops its permanent notice card and file-picker outline.

### Autofill and authentication

- **Identity and card forms.** Optional identity enhancements are off by default. They support explicitly labeled names, postal codes, addresses and Chinese province/city selectors. If a form adds fields, Monica suggests the last identity without guessing ambiguous options. Read-only, disabled, hidden or excluded fields are skipped. Card fill recognizes companion fields on partially labeled forms without treating address or registration details as card fields.
- **Choosing, copying and matching.** In landscape, search, filters and logins scroll together. Inline suggestions make accounts and passwords easier to distinguish. If notification fill lacks an accessibility service, return to the form for system suggestions or copy individual values. On Android 13 or later, Smart Copy copies only the first value when notification permission is denied. Saving merges identical legacy URL rules; conflicting or damaged rules are still protected from overwrite.
- **Authenticator.** Labels containing `steam` or `yandex` no longer change an ordinary TOTP algorithm. The saved type or an explicit URI marker determines it. Affected entries can be changed back to TOTP with their original settings and saved. ([#199](https://github.com/Monica-Pass/Monica/issues/199))
- **Physical security keys.** Fixed detection of some USB keys. Browser trust uses the installed app’s signing certificate: revocation is immediate and a changed signature requires fresh approval. Connection, PIN and credential controls are grouped by task, and pages and dialogs respect display scaling and screenshot protection. ([PR #200](https://github.com/Monica-Pass/Monica/pull/200))

### Settings and vault management

- **Search and touch feedback.** Settings search opens from the bottom corner, follows the keyboard and transitions between results, including autofill settings. The Security Analysis card expands as you pull. Opening or closing search, tapping a create button and using detail actions (copy, show or hide, favorite, edit, archive and delete) follow your vibration setting and strength. Settings, details and action messages use the selected app language.
- **About and Monica Plus.** Check for updates shows the available version or “up to date” on a second line; an unchecked or failed check has its own message. Tap anywhere on the automatic check row to toggle it. Support the author uses one compact row. Both Plus cards, active and inactive, adapt to dark or light themes, large text and right-to-left layouts.
- **Vault management.** MDBX and KeePass vault cards, create/open screens and WebDAV controls share a grouped layout suited to large text, landscape and reduced motion. The vault selector resizes to its contents. KeePass creation, unlock options and Tiga mode changes have smoother transitions; Tiga keeps its colors and security levels. Bitwarden settings regroup the controls, return Add to the bottom corner and show local account remarks in vault pickers.
