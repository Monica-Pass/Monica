# Monica Android 1.0.334 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **Bitwarden 设置页**：账号信息与展开操作整合在同一张 M3E 卡片内，同步、锁定、备注和退出采用横排图标并保留无障碍名称；支持按压形状反馈、弹簧展开、宽屏双栏、大字号、RTL 和减少动画，去除重复邮箱。

- **Bitwarden 数据库备注**：支持为账号设置仅本机使用的备注；新建、移动/复制、筛选、自动填充、输入法及其他数据库选择入口统一优先显示备注，其次用户名，再其次邮箱。同步不会覆盖备注，清空即可恢复默认显示。

- **Bitwarden 密文校验**：拒绝缺少认证码、结构异常的密文及无效 UTF-8 文本，防止错误内容被静默接受；现有标准密文、数据库结构与加密写入格式保持兼容。

- **Bitwarden 异常字段兼容**：普通登录项目存在无法解密的自定义字段时，继续同步通过校验的可读内容，保留原始密文和已有本地字段，并在同步问题中提示。此类可读内容已同步的提醒不计入同步队列失败数；诊断日志区分真实下载失败与字段异常提醒。异常字段恢复前暂停该项目的编辑上传，避免不完整数据覆盖远端；核心字段和密钥仍严格校验；已识别的 SSH、API、GPG、Steam 等特殊凭据遇到不可读字段时保留原有完整数据，不接受部分替换。保护范围补齐复合账号、通行密钥绑定与自定义 URL 规则；未知加密格式明确报告不支持，不再误报为部分同步成功。

- **URL 匹配规则**：兼容内容完全相同的旧重复规则，避免误判为不可读而无法编辑；保存时收敛重复副本并保留保护标记。冲突、损坏或未知格式继续保留原值并阻止覆盖，补充无敏感内容的失败分类诊断。

- **笔记模式切换**：编辑与预览共用平滑滑动的选中底色，统一内外胶囊圆角，普通页紧凑、全屏页适当放大；兼顾快速切换、RTL、大字号和减少动画设置，保留原编辑与保存逻辑。

- **扫码页面**：普通扫码、通行密钥与 Steam 扫码采用 M3E 取景框、轻量标题、色块操作与弹簧反馈；合并重复提示，支持横屏侧栏、大字号和 RTL，Steam 账号选择列表同步更新。

- **生成器弹层**：修复接近全屏时下拉反复回跳，保留内容滚动、弹簧动效和原有生成操作。

- **Bitwarden 同步保护**：解密诊断定位到具体字段路径，不记录字段内容；更新前验证远端记录，遇到不可读字段时保留本地修改并停止上传，避免继续写回异常数据。

- **自动填充选择页**：筛选摘要去除重复信息，推荐与普通密码列表采用更紧凑的 M3E 色块、分组圆角和按压反馈；横屏下搜索、筛选和列表共同滚动，避免顶部控件挤占列表空间，并保留大字号和减少动画设置。

- **WebDAV 备份目录**：支持关闭子目录、直接使用服务器地址，或自定义子目录名称；保留旧配置的默认目录。修正特殊字符转义、IPv6 地址和自定义目录大小写识别，避免备份写入错误位置。

- **备份页面体验**：WebDAV 和共用备份页面适配宽屏分栏与手机布局；使用 M3E 色块分组、形状与弹簧反馈，收紧输入区域和主操作按钮，并优化大字号与从右到左语言显示。

- **跨库字段映射**：跨库复制与移动改用统一的字段映射：自定义字段、密码历史、Wi-Fi 设置和 SSO 提供方在目标库支持时会随条目一并写入，不再在批量复制到 KeePass、MDBX 或 Bitwarden 时静默丢失。MDBX 的原生编辑与批量复制通道也已纳入注册中心。可移植迁移前会递归解开本地多层密文，避免把安装绑定密文写入 MDBX；提交后的投影刷新复用当前认证会话，不再因新建未认证实例而失败。
- **删源前确认**：移动时如有目标库无法承载的内容（例如密码历史或自定义图标），删除原条目前会先弹出确认对话框，按内容类型汇总并列出受影响的条目；取消会中止整批移动，尚未删除的原条目保留。移动前会先做只读预检，无法随迁的绑定验证器、通行密钥、笔记或 SSO 引用会直接中止并保留源；部分批次中止会分别显示已删源与保留源的数量。已归档的 MDBX 条目移到 Monica 分类时，会在确认后、传输前取消归档，失败或取消则恢复仍未移动条目的归档状态。原生移动提交后发生的发布或同步失败不会把已移动条目重新归档，投影刷新失败也不会改变原生移动结果。
- **复制汇总提示**：复制后如有内容未能迁移，会显示汇总提示。确认后会重新校验会话与条目；取消且绑定恢复完整、或删除原条目失败时，明确提示原条目已保留；若回滚无法恢复全部原始条目状态，会提示重新加载并检查条目。Bitwarden 不再因本地排序与分类每次提示；服务端附件降级会进入现有同步问题报告。

## English

- **Bitwarden settings**: Account details and expanded actions share one M3E card. Sync, lock, remark and logout use a horizontal icon row with accessible names. Includes shape feedback, spring expansion, wide two-pane layouts, large text, RTL and reduced motion, without duplicate email labels.

- **Bitwarden database remarks**: Add a local name for each account. Creation, move/copy, filters, autofill, the keyboard and other database selectors consistently prefer the remark, then the username, then email. Sync preserves remarks; clearing one restores the default name.

- **Bitwarden ciphertext validation**: Reject missing authentication codes, malformed ciphertext and invalid UTF-8 instead of silently accepting changed content. Standard existing ciphertext, database schema and encrypted write formats remain compatible.

- **Bitwarden unreadable custom fields**: Sync authenticated readable ordinary-login content while retaining the complete encrypted source and existing local fields. Partial-field download warnings remain visible without increasing the queue failure count; diagnostics distinguish real download failures from field warnings. Defer edits to affected records until their custom fields are readable, preventing incomplete projections from overwriting the server. Core fields and keys remain strictly authenticated. Recognized SSH, API, GPG and Steam credentials retain their complete prior data instead of accepting partial replacements. This also protects compound credentials, passkey bindings and custom URL rules; unsupported encryption formats remain explicit failures rather than successful partial downloads.

- **URL matching rules**: Accept identical legacy rule copies so editing is not incorrectly blocked; consolidate them on save while retaining protection flags. Conflicting, malformed or unknown metadata stays protected from overwrites, with value-free failure diagnostics.

- **Note mode switch**: A shared selection capsule slides smoothly between Edit and Preview, with matching pill contours, compact in normal editing and larger in fullscreen. Supports quick reversals, RTL, large text and reduced motion while preserving editing and saving behavior.

- **Scanner**: M3E viewfinder, compact header, tonal actions and spring feedback for regular, passkey and Steam scanning. Unified hints, a landscape side panel, large-text and RTL layouts, and refreshed Steam account selection.

- **Generator sheet**: Fix repeated snap-backs when dragging a nearly full-height sheet, preserving content scrolling, spring motion and generation controls.

- **Bitwarden sync protection**: Diagnostics identify the failing field path without recording its contents. Validate remote records before updating; retain local edits and stop uploads when a field cannot be authenticated.

- **Autofill picker**: Compact M3E filter summaries and grouped password rows remove repeated labels, with tonal surfaces and shape feedback. Search, filters and entries share one scrollable viewport in landscape, with support for larger text and reduced motion.

- **WebDAV backup directory**: Save directly at the server URL or choose a custom subfolder. Existing configurations retain the default directory. Preserve encoded path segments and IPv6 addresses, and distinguish custom folder names by case to avoid writing to the wrong location.
- **Backup page experience**: WebDAV and shared backup pages adapt to wide two-pane and phone layouts, with M3E tonal groups, expressive shapes and spring feedback, proportionate fields and primary actions, and improved large-text and right-to-left layouts.

- **Cross-vault field mapping**: Cross-vault copy and move now go through a shared field mapping. Custom fields, password history, Wi-Fi settings and SSO providers are written with the entry when the target vault supports them, instead of being silently dropped by batch copies to KeePass, MDBX or Bitwarden. The native MDBX editor and batch-copy route is registered in the same mapping centre. Portable transfers recursively unwrap nested local ciphertext before writing to MDBX, and post-commit projection refresh reuses the authenticated session instead of creating an unauthenticated security manager.
- **Confirmation before source deletion**: When a move includes content the target vault cannot store (such as password history or custom icons), a confirmation dialog summarises it by content type and lists the affected entries before any original is deleted. Cancelling stops the rest of the batch and keeps the originals that are still in place. A read-only preflight now rejects moves with linked authenticators, passkeys, notes or SSO references that cannot be carried over, before confirmation; partial batch aborts report how many sources were deleted and how many were retained. Archived MDBX entries moved to a Monica category are unarchived only after confirmation and before transfer; failure or cancellation restores the archive state of entries that were not moved. Publication or sync failures after a native move commits do not rearchive moved entries, and projection refresh failures do not change the native move outcome.
- **Copy summary**: Copies show a summary when some content could not be carried over. The session and entries are checked again after confirmation. A cancelled move with complete binding rollback, or a failed source deletion, reports that the originals were kept; an incomplete rollback instead asks you to reload and review the entries. Bitwarden no longer prompts for local sort order and category on every transfer, and server-side attachment degradation is recorded in the existing sync issue report.
