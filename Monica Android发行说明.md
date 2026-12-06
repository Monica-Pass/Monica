# Monica Android 1.0.334 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **验证器类型**（[#199](https://github.com/Monica-Pass/Monica/issues/199)）：修复发行者、账号、关联应用或链接包含 `steam` 时，普通 TOTP 被误改为 Steam Guard，以及手动改回后再次回退的问题。仅依据明确类型或 Steam 格式标记识别；已受影响的项目可按原配置改回 TOTP 并保存。

- **身份填充增强（可选）**：新增默认关闭的设置开关，支持明确标注的单个姓名、邮编及地址字段，补充中文省市名称、简称和编码的保守下拉匹配；同一表单出现新字段后，再次选择 Monica 可优先显示刚才使用的身份。仍需用户点击，未知或多义选项不自动猜测。

- **Bitwarden 设置页**：重新梳理深浅主题的页面与卡片底色，采用 M3E 几何图形和紧凑连接操作。修复主界面展开动画被误关，标题、文案与操作随卡片平滑移动缩放，支持中途反向收合与减少动画。精简重复说明，添加入口恢复为右下角 FAB；保留宽屏双栏、大字号、RTL 和原有认证确认。

- **Bitwarden 数据库备注**：支持为账号设置仅本机使用的备注；新建、移动/复制、筛选、自动填充、输入法及其他数据库选择入口统一优先显示备注，其次用户名，再其次邮箱。同步不会覆盖备注，清空即可恢复默认显示。

- **Bitwarden 密文校验**（[PR #198](https://github.com/Monica-Pass/Monica/pull/198)）：拒绝缺少认证码、结构异常的密文及无效 UTF-8 文本，防止错误内容被静默接受；现有标准密文、数据库结构与加密写入格式保持兼容。

- **Bitwarden 异常字段兼容**（[PR #198](https://github.com/Monica-Pass/Monica/pull/198)）：普通登录项目存在无法解密的自定义字段时，继续同步通过校验的可读内容，保留原始密文和已有本地字段，并在同步问题中提示。此类可读内容已同步的提醒不计入同步队列失败数；诊断日志区分真实下载失败与字段异常提醒。异常字段恢复前暂停该项目的编辑上传，避免不完整数据覆盖远端；核心字段和密钥仍严格校验；已识别的 SSH、API、GPG、Steam 等特殊凭据遇到不可读字段时保留原有完整数据，不接受部分替换。保护范围补齐复合账号、通行密钥绑定与自定义 URL 规则；未知加密格式明确报告不支持，不再误报为部分同步成功。

- **URL 匹配规则**：兼容内容完全相同的旧重复规则，避免误判为不可读而无法编辑；保存时收敛重复副本并保留保护标记。冲突、损坏或未知格式继续保留原值并阻止覆盖，补充无敏感内容的失败分类诊断。

- **笔记模式切换**：编辑与预览共用平滑滑动的选中底色，统一内外胶囊圆角，普通页紧凑、全屏页适当放大；兼顾快速切换、RTL、大字号和减少动画设置，保留原编辑与保存逻辑。

- **扫码页面**：普通扫码、通行密钥与 Steam 扫码采用 M3E 取景框、轻量标题、色块操作与弹簧反馈；合并重复提示，支持横屏侧栏、大字号和 RTL，Steam 账号选择列表同步更新。

- **生成器弹层**：修复接近全屏时下拉反复回跳，保留内容滚动、弹簧动效和原有生成操作。

- **Bitwarden 同步保护**（[PR #198](https://github.com/Monica-Pass/Monica/pull/198)）：解密诊断定位到具体字段路径，不记录字段内容；更新前验证远端记录，遇到不可读字段时保留本地修改并停止上传，避免继续写回异常数据。

- **自动填充选择页**：筛选摘要去除重复信息，推荐与普通密码列表采用更紧凑的 M3E 色块、分组圆角和按压反馈；横屏下搜索、筛选和列表共同滚动，避免顶部控件挤占列表空间，并保留大字号和减少动画设置。

- **WebDAV 备份目录**（[PR #197](https://github.com/Monica-Pass/Monica/pull/197)）：支持关闭子目录、直接使用服务器地址，或自定义子目录名称；保留旧配置的默认目录。修正特殊字符转义、IPv6 地址和自定义目录大小写识别，避免备份写入错误位置。

- **备份页面体验**：WebDAV 和共用备份页面适配宽屏分栏与手机布局；使用 M3E 色块分组、形状与弹簧反馈，收紧输入区域和主操作按钮，并优化大字号与从右到左语言显示。

## English

- **Authenticator types** ([#199](https://github.com/Monica-Pass/Monica/issues/199)): Fix ordinary TOTP being changed to Steam Guard when issuer, account, app or link text contains `steam`, including reverting after a manual correction. Recognize Steam only from explicit types or format markers. Affected entries can be changed back to TOTP using their original settings and saved.

- **Optional identity autofill enhancements**: A default-off setting supports explicitly marked single name, postal and address fields, conservative Chinese province/city name and code matching, and prioritizes the previous identity when new fields appear in the same form and Monica is selected again. Filling still requires a user choice; unknown or ambiguous options are left untouched.

- **Bitwarden settings**: Coordinated light/dark surfaces, M3E shapes and connected account actions. Fix expansion being disabled in the main screen; titles, metadata and controls now glide and scale with the card, including reversal and reduced motion. Concise copy and a bottom-end Add FAB retain wide layouts, large text, RTL and existing authentication confirmations.

- **Bitwarden database remarks**: Add a local name for each account. Creation, move/copy, filters, autofill, the keyboard and other database selectors consistently prefer the remark, then the username, then email. Sync preserves remarks; clearing one restores the default name.

- **Bitwarden ciphertext validation** ([PR #198](https://github.com/Monica-Pass/Monica/pull/198)): Reject missing authentication codes, malformed ciphertext and invalid UTF-8 instead of silently accepting changed content. Standard existing ciphertext, database schema and encrypted write formats remain compatible.

- **Bitwarden unreadable custom fields** ([PR #198](https://github.com/Monica-Pass/Monica/pull/198)): Sync authenticated readable ordinary-login content while retaining the complete encrypted source and existing local fields. Partial-field download warnings remain visible without increasing the queue failure count; diagnostics distinguish real download failures from field warnings. Defer edits to affected records until their custom fields are readable, preventing incomplete projections from overwriting the server. Core fields and keys remain strictly authenticated. Recognized SSH, API, GPG and Steam credentials retain their complete prior data instead of accepting partial replacements. This also protects compound credentials, passkey bindings and custom URL rules; unsupported encryption formats remain explicit failures rather than successful partial downloads.

- **URL matching rules**: Accept identical legacy rule copies so editing is not incorrectly blocked; consolidate them on save while retaining protection flags. Conflicting, malformed or unknown metadata stays protected from overwrites, with value-free failure diagnostics.

- **Note mode switch**: A shared selection capsule slides smoothly between Edit and Preview, with matching pill contours, compact in normal editing and larger in fullscreen. Supports quick reversals, RTL, large text and reduced motion while preserving editing and saving behavior.

- **Scanner**: M3E viewfinder, compact header, tonal actions and spring feedback for regular, passkey and Steam scanning. Unified hints, a landscape side panel, large-text and RTL layouts, and refreshed Steam account selection.

- **Generator sheet**: Fix repeated snap-backs when dragging a nearly full-height sheet, preserving content scrolling, spring motion and generation controls.

- **Bitwarden sync protection** ([PR #198](https://github.com/Monica-Pass/Monica/pull/198)): Diagnostics identify the failing field path without recording its contents. Validate remote records before updating; retain local edits and stop uploads when a field cannot be authenticated.

- **Autofill picker**: Compact M3E filter summaries and grouped password rows remove repeated labels, with tonal surfaces and shape feedback. Search, filters and entries share one scrollable viewport in landscape, with support for larger text and reduced motion.

- **WebDAV backup directory** ([PR #197](https://github.com/Monica-Pass/Monica/pull/197)): Save directly at the server URL or choose a custom subfolder. Existing configurations retain the default directory. Preserve encoded path segments and IPv6 addresses, and distinguish custom folder names by case to avoid writing to the wrong location.
- **Backup page experience**: WebDAV and shared backup pages adapt to wide two-pane and phone layouts, with M3E tonal groups, expressive shapes and spring feedback, proportionate fields and primary actions, and improved large-text and right-to-left layouts.
