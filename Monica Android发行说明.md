# Monica Android 1.0.334 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **Bitwarden 数据库备注**：支持为账号设置仅本机使用的备注；新建、移动/复制、筛选、自动填充、输入法及其他数据库选择入口统一优先显示备注，其次用户名，再其次邮箱。同步不会覆盖备注，清空即可恢复默认显示。

- **URL 匹配规则**：兼容内容完全相同的旧重复规则，避免误判为不可读而无法编辑；保存时收敛重复副本并保留保护标记。冲突、损坏或未知格式继续保留原值并阻止覆盖，补充无敏感内容的失败分类诊断。

- **笔记模式切换**：编辑与预览共用平滑滑动的选中底色，统一内外胶囊圆角，普通页紧凑、全屏页适当放大；兼顾快速切换、RTL、大字号和减少动画设置，保留原编辑与保存逻辑。

- **扫码页面**：普通扫码、通行密钥与 Steam 扫码采用 M3E 取景框、轻量标题、色块操作与弹簧反馈；合并重复提示，支持横屏侧栏、大字号和 RTL，Steam 账号选择列表同步更新。

- **生成器弹层**：修复接近全屏时下拉反复回跳，保留内容滚动、弹簧动效和原有生成操作。

- **Bitwarden 同步保护**：解密诊断定位到具体字段路径，不记录字段内容；更新前验证远端记录，遇到不可读字段时保留本地修改并停止上传，避免继续写回异常数据。

- **自动填充选择页**：筛选摘要去除重复信息，推荐与普通密码列表采用更紧凑的 M3E 色块、分组圆角和按压反馈；横屏下搜索、筛选和列表共同滚动，避免顶部控件挤占列表空间，并保留大字号和减少动画设置。

- **WebDAV 备份目录**：支持关闭子目录、直接使用服务器地址，或自定义子目录名称；保留旧配置的默认目录。修正特殊字符转义、IPv6 地址和自定义目录大小写识别，避免备份写入错误位置。

- **备份页面体验**：WebDAV 和共用备份页面适配宽屏分栏与手机布局；使用 M3E 色块分组、形状与弹簧反馈，收紧输入区域和主操作按钮，并优化大字号与从右到左语言显示。

## English

- **Bitwarden database remarks**: Add a local name for each account. Creation, move/copy, filters, autofill, the keyboard and other database selectors consistently prefer the remark, then the username, then email. Sync preserves remarks; clearing one restores the default name.

- **URL matching rules**: Accept identical legacy rule copies so editing is not incorrectly blocked; consolidate them on save while retaining protection flags. Conflicting, malformed or unknown metadata stays protected from overwrites, with value-free failure diagnostics.

- **Note mode switch**: A shared selection capsule slides smoothly between Edit and Preview, with matching pill contours, compact in normal editing and larger in fullscreen. Supports quick reversals, RTL, large text and reduced motion while preserving editing and saving behavior.

- **Scanner**: M3E viewfinder, compact header, tonal actions and spring feedback for regular, passkey and Steam scanning. Unified hints, a landscape side panel, large-text and RTL layouts, and refreshed Steam account selection.

- **Generator sheet**: Fix repeated snap-backs when dragging a nearly full-height sheet, preserving content scrolling, spring motion and generation controls.

- **Bitwarden sync protection**: Diagnostics identify the failing field path without recording its contents. Validate remote records before updating; retain local edits and stop uploads when a field cannot be authenticated.

- **Autofill picker**: Compact M3E filter summaries and grouped password rows remove repeated labels, with tonal surfaces and shape feedback. Search, filters and entries share one scrollable viewport in landscape, with support for larger text and reduced motion.

- **WebDAV backup directory**: Save directly at the server URL or choose a custom subfolder. Existing configurations retain the default directory. Preserve encoded path segments and IPv6 addresses, and distinguish custom folder names by case to avoid writing to the wrong location.
- **Backup page experience**: WebDAV and shared backup pages adapt to wide two-pane and phone layouts, with M3E tonal groups, expressive shapes and spring feedback, proportionate fields and primary actions, and improved large-text and right-to-left layouts.
