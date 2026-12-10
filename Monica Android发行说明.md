# Monica Android 1.0.334 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **图片附件**：进入密码详情时，缩略图不再先闪出灰色图片图标。同一前台会话重开本地密码时，未变化的小图可直接显示；首次读取不增加等待动画。

- **触摸反馈**：点按详情里的复制、显示或隐藏、收藏、编辑、归档和删除，设置搜索的展开和关闭，以及各页的新建按钮，都会按应用的震动强度反馈。关闭触摸反馈后不震动。

- **多账号密码编辑**：在已读完整的本地或已解锁 Bitwarden 项目详情点编辑，首帧直接显示表单，验证码跟随所属账号。可立即修改字段；复核通过后才能保存，不会覆盖刚输入的内容。需要重新读库时，标题栏使用 Material 3 Expressive 变形指示器。详情与编辑往返时使用和列表进入详情相同的淡入淡出与轻微缩放。取消编辑返回时，账号和验证码从首帧就保持原位。

- **跨库批量操作**：移动到免费 Bitwarden 账号时，带附件的密码改为不含附件的副本，原件和附件留在源库；同批其他可转移项目继续处理。独立笔记若含图片或附件，列表会在写入前说明原因，避免只转出正文。笔记和验证码等待目标写入后才计数；复制验证码到 KeePass 会保留所选分组。尚未核验的 Bitwarden 项目需先同步；两个账号之间请先复制并核对同步，再删除原件。

- **绑定笔记与 Bitwarden 往返**：移动或复制本地密码时，可以在确认框中选择附带笔记的加密副本，或仅转移密码。原笔记留在本地；含图片、附件或超过字段容量的笔记不会被截断上传。移回本地时可恢复绑定。刚上传的条目在服务器完整确认后即可移回；尚未核验时会提示先同步，并保留来源。

- **跨库移动与复制**：本地密码条目的 emoji 图标现在随 Bitwarden 条目加密同步，在另一台设备上的 Monica 也可还原。上传图片等不支持的图标仍会提示。字段确认弹窗和展开的详情跟随应用的防截图设置。

- **支持作者**：从设置的「关于」或搜索进入，切换建议金额与自由打赏，轻点微信和支付宝收款码可放大并保存原图。也可选择四个线上渠道。此页只提供收款方式，Plus 激活保留在独立的 Monica Plus 入口。

- **文件夹备份与解锁**：Android 8 和 9 在所选目录中核实新建文件后再写入备份。本地主密码使用 PBKDF2-SHA256（60 万次）；旧版 10 万次凭据在成功解锁后升级，原数据密钥和记录密文保持不变。移除未发布的本地 Argon2id 格式；备份、KeePass 和 Bitwarden 的加密格式不变。

- **语言与智能复制**：切换语言后，设置、详情和操作反馈使用当前语言。Android 13 及以上未授予通知权限时，智能复制仍可复制第一项，不再排入无法通过通知访问的后续项目。

- **二维码编辑**：新建或编辑二维码时，从「添加内容」加入笔记／备注、证件和账单地址，已保存的内容仍直接显示。

- **设置与选库动效**：安全分析卡随下拉连续展开和收起；设置搜索结果切换时平滑过渡；多数据库存储卡片平滑调整到所选位置所需的高度。

- **关于**：「检查更新」在第二行显示最近一次检查结果，有更新时显示版本号。尚未检查或检查失败时单独提示。「自动检查更新」和「支持作者」各占一行，点按自动检查整行即可切换。

- **密码详情、设置和建库界面**：保留原版详情布局，长密码平滑展开，收起立即隐藏；密码和验证码共用触点菜单。二维码与条形码可在同一面板切换。设置搜索从右下角展开并跟随键盘，未激活 Plus 时保留激活卡。新建 KeePass 使用升幕过渡，数据库卡片、高级选项、解锁方式和 Tiga 档位随操作连续变化。

- **跨库移动和复制**：在写入前查看影响明细，分别选择保留或省略。独立的本地密码记录移入或复制到可写的内部 KeePass 时，可保留密码历史；Monica 读回核对后才处理移动来源。其他不支持的组合不会启用保留选项，复制始终保留来源。

- **Bitwarden 同步确认与部分失败**：上传请求与本地确认复用已验证的账号身份，覆盖登录、笔记、银行卡和身份条目；身份在上传前独立保存，单条不可读时仍下载其他可读条目；上传或下载未完成时保留上次成功时间。待创建的登录记录如回读不完整、匹配不唯一或仍有进行中的写入回执，会保留待办，不再发送创建请求。服务器返回不同账号时需要重新登录（[PR #202](https://github.com/Monica-Pass/Monica/pull/202)）。

- **Bitwarden 新格式兼容**：支持 Type 7 的 XChaCha20-Poly1305、XAES-256-GCM 及第 1 版整条加密记录的读取与保留原格式编辑（登录、笔记、银行卡、身份、SSH 密钥）；保留未知数据和原密文，旧 Type 2 路径继续使用。修复随机重新加密后密码历史的匹配与删除确认。尚不执行账号安全状态升级或自动转换密码库；新版整条记录的跨库复制、迁移在不能完整保留数据时会拒绝，来源保留，同账号文件夹移动继续可用。

- **KeePass WebDAV**：修改服务器地址、账号或密码后，立即清除旧连接、目录和待确认操作，重新连接从根目录开始；旧请求的迟到结果及旧按钮回调不能恢复旧状态，也不会把旧路径发到新连接。

- **物理安全密钥**：连接、PIN 与凭据管理改用更紧凑的 M3E 分组，展开时标题与内容平滑移动；页面与弹窗统一跟随应用界面缩放及防截图设置。修复部分 USB 密钥无法识别的问题；新增可信浏览器管理，按已安装的签名确认授权，撤销后立即生效，签名变化需重新确认（[PR #200](https://github.com/Monica-Pass/Monica/pull/200)）。

- **Bitwarden**：设置页改用 M3E 配色和分组，卡片展开时标题与内容平滑移动，添加按钮回到右下角。账号可设置仅本机使用的备注，各处选库入口统一显示。加强密文校验；普通登录项目有异常自定义字段时，可同步已验证的可读内容并提示，保留原密文与本地修改，暂停该项目上传，避免覆盖远端。特殊凭据保留完整数据，未知加密格式仍明确提示不支持（[PR #198](https://github.com/Monica-Pass/Monica/pull/198)）。

- **密码库管理**：重新设计 MDBX 与 KeePass 管理、可展开库卡片及创建/打开页面，统一 WebDAV 连接、目录和弹窗组件，以无描边填充层级呈现卡片和选中状态，整理来源筛选、操作与状态，展开时标题、内容和容器连贯过渡，操作按钮按可用宽度等高排列或分行，完整显示主操作名称，适配大字、横屏及减少动画。Tiga 档位切换更新呈现方式，保留原配色、变色效果与安全档位。

- **Monica Plus**：重新设计已激活和未激活入口卡片，采用 M3E 形状与主题色，适配深浅色、窄屏、大字号和从右到左布局。

- **导入**：移除导入页常驻说明卡片与文件选择框描边。

- **自动填充**：设置页重新整理系统入口、数据来源、填充与保存行为及屏蔽规则，支持平滑折叠和搜索定位；修正横屏保存范围弹层及拖拽把手反馈。选择页收紧筛选和密码列表，横屏时搜索、筛选与列表一起滚动。新增默认关闭的「身份填充增强」，支持明确标注的姓名、邮编与地址，以及中文省市下拉选项；同一表单新增字段后，再次选择 Monica 会优先推荐刚才的身份，模糊选项不自动猜测。排除只读、禁用及被父容器隐藏或明确排除的身份字段；补齐部分标注银行卡表单的配套字段，避免地址与注册区域干扰。内联候选优先显示账号与密码区分信息；通知回填缺少无障碍通道时，可返回表单切换到系统候选，并保留复制选项。

- **验证器**：修复名称含 `steam` 或 `yandex` 时普通 TOTP 被误改算法，以及手动改回后又回退的问题；算法按保存类型或明确 URI 标记判断。受影响项目可按原配置改回 TOTP 并保存（[#199](https://github.com/Monica-Pass/Monica/issues/199)）。

- **备份**：WebDAV 可直接使用服务器地址，或指定自己的子目录；修复特殊字符、IPv6 和目录大小写导致的路径问题，旧配置保留默认目录（[PR #197](https://github.com/Monica-Pass/Monica/pull/197)）。备份页面采用 M3E 分组与动效，适配手机、宽屏、大字号和从右到左的语言。

- **扫码**：普通、通行密钥与 Steam 扫码统一使用 M3E 取景框和操作区，精简重复提示；横屏可使用侧栏，Steam 账号选择同步更新。

- **笔记与生成器**：笔记编辑／预览切换更平滑，全屏编辑时控件适当放大；修复生成器弹层接近全屏时下拉反复回跳的问题。

- **网址匹配**：兼容完全相同的旧重复规则，修复因此无法编辑项目的问题；保存时合并重复项，冲突或损坏的规则仍保留并阻止覆盖。

- **跨库字段映射**（[PR #201](https://github.com/Monica-Pass/Monica/pull/201)）：统一字段映射声明，补齐批量复制实际写出口的自定义字段与可承载的密码历史；保留已保存的空值字段及保护位，修复兼容 KeePass 复制误写 Monica 密文的问题。KeePass 无法表示的重复、保留名或插件字段会在写入前拒绝，不静默丢弃；不支持的历史继续提示，原生 KeePass 历史不会被宣称已转换。MDBX 原生编辑与批量复制纳入注册中心；可移植迁移前递归解开本地多层密文，提交后投影刷新复用当前认证会话。
- **删源前确认**：移动时如有目标库无法承载的内容（例如密码历史或自定义图标），删除原条目前会先弹出确认对话框，按内容类型汇总并列出受影响的条目；取消会中止整批移动，尚未删除的原条目保留。移动前会先做只读预检，无法随迁的绑定验证器、通行密钥、笔记或 SSO 引用会直接中止并保留源；部分批次中止会分别显示已删源与保留源的数量。已归档的 MDBX 条目移到 Monica 分类时，会在确认后、传输前取消归档，失败或取消则恢复仍未移动条目的归档状态。原生移动提交后发生的发布或同步失败不会把已移动条目重新归档，投影刷新失败也不会改变原生移动结果。
- **复制汇总提示**：复制后如有内容未能迁移，会显示汇总提示。确认后会重新校验会话与条目；取消且绑定恢复完整、或删除原条目失败时，明确提示原条目已保留；若回滚无法恢复全部原始条目状态，会提示重新加载并检查条目。Bitwarden 不再因本地排序与分类每次提示；服务端附件降级会进入现有同步问题报告。
- **移动数据保护**（[PR #201](https://github.com/Monica-Pass/Monica/pull/201)）：确认只覆盖已显示的条目、内容类型和目标格式，新出现的降级需要另行确认；取消后中止后续删除。KeePass 跨库操作拒绝无法保留的原生引用，移动前检查字段、历史、自动输入及分组中的引用；复制后来源修订变化或锁定时保留原数据。标准 OTP 缺少 Monica 专用绑定 JSON 不再阻断无关条目移动；损坏的已有绑定信息仍阻止操作。

## English

- **Image attachments:** Opening password details no longer flashes a generic image icon. Reopening a local password in the same foreground session can show unchanged thumbnails immediately, without a loading animation.

- **Touch feedback:** Copying, showing or hiding a detail field, using the detail action bar, opening or closing settings search, and tapping a create button now follow your vibration strength setting. Turn touch feedback off to silence these actions.

- **Editing multi-account logins:** Open Edit from a fully loaded local or unlocked Bitwarden item to see the form immediately, with each code under its own account. You can type while the source is checked; Save becomes available afterward without replacing your edits. When a fresh read is needed, a Material 3 Expressive indicator appears in the toolbar. Opening and leaving Edit uses the same fade and slight zoom as opening an item from the list. On an unchanged return, accounts and codes are in place from the first frame.

- **Batch vault transfers:** When moving to a free Bitwarden account, passwords with attachments are copied without their files; the originals and files stay in the source vault. Other eligible items in the batch are processed. The list stops before writing if a standalone note’s files cannot travel with it, and explains why. Note and authenticator copies count only after the destination write. Authenticator copies to KeePass respect the selected group. Sync unverified Bitwarden items before moving them out. Between accounts, copy first and verify sync before deleting the original.

- **Linked notes and Bitwarden transfers:** When moving or copying a local login, choose whether to include an encrypted copy of its linked note. The original stays in Monica. Notes with images or attachments and oversized notes are never truncated to fit. Monica can restore the link on return. A complete create response now lets you move the login back immediately; otherwise Monica asks you to sync and keeps the source.

- **Vault moves and copies**: Monica now syncs a local password’s emoji icon in an encrypted Bitwarden field and restores it on another Monica device. Unsupported icons, including uploaded images, still trigger a warning. The field review dialog and its details follow the app’s screenshot setting.

- **Support the author**: Open the page from Settings → About or settings search. Switch between suggested and custom amounts, then tap the WeChat Pay and Alipay codes to enlarge or save the original image. Four online platforms are also available. Plus activation stays in the separate Monica Plus screen.

- **Folder backups and unlock:** Android 8 and 9 verify the new file in the selected folder before writing a backup. Local master passwords use PBKDF2-SHA256 (600,000 iterations). Older 100,000-iteration credentials upgrade after a successful unlock without changing the data key or record ciphertext. The unreleased local Argon2id format has been removed; backup, KeePass and Bitwarden formats are unchanged.

- **Language and Smart Copy:** Settings, details and action feedback follow the current language. On Android 13 and later, denying notification permission still allows the first copy without queuing items that cannot be reached through a notification.

- **QR editor:** Use Add content to add notes, documents or a billing address when creating or editing a QR entry. Saved content remains visible in the editor.

- **Settings and vault selection:** The Security Analysis card expands and collapses smoothly as you pull. Settings search results animate when they change, and the storage selector resizes smoothly to fit the selected location.

- **About:** Check for updates shows its last result on a second line, including the version number when an update is available. An unchecked or failed check has its own message. Support the author and Automatically check for updates each use one compact row; tap anywhere on the latter to toggle it.

- **Details, settings and vault creation:** Long passwords expand in the original detail layout and disappear immediately when hidden. Passwords and verification codes use a shared touch menu. Switch between QR and barcode in one sheet. Settings search opens from the bottom corner and follows the keyboard. KeePass creation rises into view; vault cards, advanced options, unlock methods and Tiga modes animate as you interact.

- **Cross-vault moves and copies:** Review affected data before writing, with separate choices to keep or omit it. Independent local password records can carry their history to a writable internal KeePass file. Monica reads it back before retiring a moved source. Unsupported destinations cannot offer preservation; copies always leave the original intact.

- **Bitwarden acknowledgment and partial failures**: Upload requests and local acknowledgments reuse a validated account identity for logins, notes, cards and identities. Identity is saved before uploads, independently of full-sync success. Readable items still sync when another item cannot be read. Failed uploads or incomplete downloads preserve the previous success time. Pending login creates with incomplete or ambiguous readback, or an explicit write still in progress, remain queued without another POST. A different account in the server profile requires signing in again ([PR #202](https://github.com/Monica-Pass/Monica/pull/202)).

- **Bitwarden modern formats**: Read Type 7 XChaCha20-Poly1305 and XAES-256-GCM and version-1 sealed login, note, card, identity and SSH records; edits preserve the original format, unknown data and retained ciphertext. Legacy Type 2 remains supported. Password history matching and deletion acknowledgments survive randomized re-encryption. Account security-state upgrades and automatic vault conversion are not enabled. Cross-vault copies/moves of sealed records are refused when complete preservation is unavailable; sources remain intact and same-account folder moves remain available.

- **KeePass WebDAV**: Changing the server URL, username or password clears the previous connection, directory and pending confirmations. Reconnecting starts at the root; late responses and stale actions cannot restore old state or send an old path through the new connection.

- **Physical security keys**: More compact M3E connection, PIN and credential groups with smooth card and title transitions. Pages and dialogs follow app display scaling and screenshot protection. Fixed detection of some USB keys. New browser trust controls confirm the installed signing certificate, apply revocation immediately and require renewed consent when the signature changes ([PR #200](https://github.com/Monica-Pass/Monica/pull/200)).

- **Bitwarden**: M3E colors and grouped settings, smoothly moving card titles and contents, and Add back in the bottom corner. Local account remarks appear consistently in database pickers. Stronger ciphertext validation lets ordinary logins sync verified readable content when a custom field is unreadable, with a warning. Original ciphertext and local edits are retained, and affected uploads are paused to protect server data. Special credentials keep their complete data; unknown encryption formats remain explicitly unsupported ([PR #198](https://github.com/Monica-Pass/Monica/pull/198)).

- **Database management**: Redesigned MDBX and KeePass management with expandable vault cards, source filters, create/open forms and matching WebDAV connection, directory and dialog controls, using filled surfaces instead of decorative outlines, with clearer actions and status, coordinated expansion, and adaptive equal-height or stacked actions with complete labels for large text, landscape and reduced motion. Refreshed Tiga mode transitions retain the original colors and security modes.

- **Monica Plus**: Redesigned active and inactive entry cards with M3E shapes and theme colors, adapting to light/dark themes, narrow layouts, large text and RTL.

- **Import**: Removed persistent explanatory notices and the file-picker outline.

- **Autofill**: Regrouped settings for system setup, data sources, filling, saving and exclusions, with smooth section expansion and search navigation; fixed landscape save-scope actions and sheet-handle feedback. More compact filters and password rows; search, filters and entries scroll together in landscape. Optional identity enhancements, off by default, support explicitly marked name, postal and address fields and Chinese province/city options. When a form adds fields, selecting Monica again prioritizes the previous identity without guessing ambiguous choices. Read-only, disabled and ancestor-hidden or explicitly excluded identity fields are rejected. Partially annotated card forms retain recognized companion fields without mixing address or registration fields. Inline suggestions prioritize account/password labels. When notification fill lacks an accessibility channel, return to the form to use system suggestions, or copy individual fields.

- **Authenticator**: Fixed ordinary TOTP being reinterpreted from `steam` or `yandex` in labels, including reverting after a manual correction. Saved types and explicit URI markers determine the algorithm. Affected entries can be changed back to TOTP with their original settings and saved ([#199](https://github.com/Monica-Pass/Monica/issues/199)).

- **Backup**: Use the WebDAV server URL directly or choose a custom subfolder. Fixed paths containing special characters, IPv6 addresses and case-sensitive folder names; existing configurations retain their default folder ([PR #197](https://github.com/Monica-Pass/Monica/pull/197)). M3E groups and motion adapt backup pages to phones, wide screens, large text and right-to-left languages.

- **Scanner**: Regular, passkey and Steam scanning share M3E viewfinders and actions, with fewer repeated hints, a landscape sidebar and refreshed Steam account selection.

- **Notes and generator**: Smoother Edit/Preview switching with larger controls in fullscreen notes. Fixed repeated snap-backs when dragging a nearly full-height generator sheet.

- **URL matching**: Identical legacy rule copies no longer prevent editing. Saving consolidates duplicates while keeping conflicting or damaged rules protected from overwrites.

- **Cross-vault field mapping** ([PR #201](https://github.com/Monica-Pass/Monica/pull/201)): Shared mapping declarations now reach the actual batch-copy writers for custom fields and supported password history. Saved empty fields and protection flags survive copying; compatibility KeePass copies write the password rather than Monica ciphertext. Duplicate, reserved or plugin fields that the KeePass writer cannot represent stop the write instead of being silently discarded. Unsupported history remains a reported limitation; native KeePass history is not claimed to be converted. Native MDBX editing and batch copying use the registry; portable transfers unwrap nested local ciphertext, and projection refresh reuses the authenticated session.
- **Confirmation before source deletion**: When a move includes content the target vault cannot store (such as password history or custom icons), a confirmation dialog summarises it by content type and lists the affected entries before any original is deleted. Cancelling stops the rest of the batch and keeps the originals that are still in place. A read-only preflight now rejects moves with linked authenticators, passkeys, notes or SSO references that cannot be carried over, before confirmation; partial batch aborts report how many sources were deleted and how many were retained. Archived MDBX entries moved to a Monica category are unarchived only after confirmation and before transfer; failure or cancellation restores the archive state of entries that were not moved. Publication or sync failures after a native move commits do not rearchive moved entries, and projection refresh failures do not change the native move outcome.
- **Copy summary**: Copies show a summary when some content could not be carried over. The session and entries are checked again after confirmation. A cancelled move with complete binding rollback, or a failed source deletion, reports that the originals were kept; an incomplete rollback instead asks you to reload and review the entries. Bitwarden no longer prompts for local sort order and category on every transfer, and server-side attachment degradation is recorded in the existing sync issue report.
- **Move protection** ([PR #201](https://github.com/Monica-Pass/Monica/pull/201)): Approval applies only to the entries, content types and target format already shown; new losses need another confirmation, and cancellation stops later deletions. KeePass transfers reject native references they cannot preserve and check fields, history, Auto-Type and groups before removal. Source revision changes or locking after copying retain the original data. Standard OTP without Monica-specific binding JSON no longer blocks unrelated moves; malformed existing binding data still blocks them.
