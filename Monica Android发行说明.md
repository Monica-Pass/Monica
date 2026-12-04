# Monica Android 1.0.333 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **筛选菜单定位**：密码库列表的筛选菜单与密码页统一从顶栏右侧弹出，修复误贴左侧的问题，保留原筛选与返回操作。

- **密码堆叠动效**：修复主页面误跳过堆叠动效、展开收起直接切换的问题；密码页与密码库概览统一使用展开动画设置。折叠外观统一为两层浅叠卡，底卡随主卡高度变化，不再因数量或有无网址出现厚度差异。数量图标、标题与按钮连续过渡，消除中间叠字；展开箭头旋转一圈、缩小移入右上角，收起可中途反向。展开和收起改用可中断的连续弹簧过渡，统一淡入淡出节奏，减少圆角、阴影的逐帧界面更新；自动与手动堆叠统一节奏，保留原有点击与选择，尊重减少动画设置。

- **笔记编辑界面**：新建与编辑笔记采用 M3E 色块分组、编辑/预览形变切换和弹簧按压反馈；标签、自定义字段与图片入口更清楚，格式工具栏与保存按钮统一放在底部并避让键盘。修复 Markdown 列表待办已勾选却仍显示未选中的问题；保留全屏编辑、草稿和原有保存逻辑，不变更数据库。

- **密码库概览与列表性能**：解锁后首次打开密码库时，将中文标题排序转写和冷列表整理交给后台，减少界面停顿；概览条目和数据库列表改为按可见行创建，短时加载使用轻量指示器。保留筛选、排序、返回和锁库行为，不变更数据库。

- **常用账号与新建生成器**：重做常用账号页、模板与地址编辑，以及新建页的全部凭据生成模式。使用 M3E 形状变化、按压反馈和弹簧动效；生成模式直接选择，字符选择与最少数量整合显示，卡片以色块区分。保留生成规则、保存与删除确认，不变更数据库或配置格式。

- **移动与选库**：批量移动/复制和编辑器选库采用 M3E 分组界面；顶部切换与搜索数据库，文件夹独立搜索和滚动，多选按已选库分组。长名称可换行，保留原有选择、解锁与写入检查，确认按钮固定在底部。

- **分类操作弹窗**：重命名、移动与复制改为连续分组条目，删除单独排列；保留原有操作与删除确认，支持界面缩放、大字号滚动及固定取消按钮。

- **筛选菜单性能**：减少重复布局测量和展开设置加载时的控件重建，改善展开、收起的流畅度；保留现有外观和操作，分类与快捷筛选尊重展开动画开关。

- **卡包**：长按进入多选时，卡叠保持收起，点箭头才展开。单卡和整叠可以混合拖动排序，拖过时相邻卡片会滑开，松手后记住顺序；管理卡叠时也能拖动调整成员顺序。修复了列表中有不完整的 MDBX 证件时拖动会闪退的问题。

- **界面大小与动效**：默认 100% 相当于旧版的 90%，已调过的界面保留原来的实际大小。现在可以在 90%–130% 之间按 1% 调节，拖动时实时预览，松手保存。缩放和卡叠展开、收起时会请求屏幕支持的高刷新率。 密码、卡包、验证器、笔记、通行密钥、Steam 与密码库右上角菜单统一为一个 M3E 菜单，密码菜单顶部横排扫码、归档和回收站，其他操作及少项菜单显示完整文字，随界面大小缩放；按当前数据库显示操作，手动 Wi-Fi 同步仅在 Monica 本地显示。

- **主题与配色**：Amoled 模式保留纯黑背景，密码库、验证器和卡片用深灰色区分层次（[#193](https://github.com/Monica-Pass/Monica/issues/193)）。六款莫奈配色支持逐套微调，改色时可实时预览整页效果，也可直接粘贴色值。键盘和自动填充窗口跟随 Amoled 设置。

- **截图保护**：关闭截图保护时，设置里的盾牌和状态文字会变红，方便一眼确认当前状态（[#192](https://github.com/Monica-Pass/Monica/issues/192)）。

- **密码库**：把已有密码移到锁定的 Bitwarden 库时，现在可以直接解锁并继续保存；输错密码或取消都保留编辑内容（[#189](https://github.com/Monica-Pass/Monica/issues/189)）。搜索可匹配账号、账单地址和笔记的备注；「最近」和「常用」列表收紧卡片留白，省略与标题重复的账号和网站，保留使用次数、时间及大字号换行。「显示与分组」可先查看当前设置；批量堆叠时可先选择模式，再确认应用。 密码页不再单独聚合卡包、笔记等独立项目，原项目仍可在密码库查看。 密码列表为空或搜索无结果时显示明确提示。

- **自动填充**：两个通知开关合并为一个「实况通知填充」，原来任意一项已开启都会保留。启用系统自动填充并允许通知后，可点通知选择项目、复制账号或密码；仅选择「无障碍填充」时才检查服务并提示开启，取消后仍可继续选择或复制。支持的系统可显示实况通知。修复 Alook 浏览器登录页因字段信息不完整而不显示填充建议的问题（[#195](https://github.com/Monica-Pass/Monica/issues/195)）。

- **导入与导出**：采用 Material 3 Expressive 分组、格式图形形变和波浪进度；统一文件选择、内容范围与确认弹窗，密码输入改为圆角填充样式，改进大字号布局和格式切换。

- **生成器**：统一各模式设置分组与结果操作菜单，收紧类型选择菜单的分组间距，保留原有滑块和振动反馈。历史卡片固定预览高度，点按即可复制、完整查看、保存或删除；按“仅生成 / 已复制 / 已使用”筛选，复制和成功保存更新原记录。仅生成与其他历史分别保留最近 50 条，兼容旧历史，数据库版本不变。

- **Monica 键盘**：首排字母上滑即可输入对应数字。工具栏可粘贴最近两分钟复制的文本，不保存剪贴板历史，敏感文本和密码框不显示预览。密码、验证码和证件列表按组显示，展开后可直接填充。

- **通行密钥**：修复无备注的通行密钥无法同步到 Bitwarden 的问题，失败记录可直接重试。通过系统凭据交换导入到本地、KeePass 或 MDBX 库时，可保留 PRF、credBlob 和 largeBlob，再导出时数据不变。选用 Bitwarden 时仅跳过它无法保存的凭据，预览会说明原因。登录时会显示验证进度，取消主密码验证后可以重试。

- **版本与链接**：新增可离线搜索和阅读的开源许可证。Android 12 及以上的版本与更新弹窗支持背景模糊。

## English

- **Filter menu placement**: Vault list filters now open from the trailing top-bar anchor, matching Passwords instead of falling back to the left edge. Filter actions and Back behavior are retained.

- **Password stack motion**: Fix stacks appearing and disappearing instantly on the main screen by honoring the local expansion setting in Passwords and Vault overview. Collapsed stacks use two shallow rear cards sized to the front card, keeping depth consistent across counts and subtitle heights. Count icon, title and toggle move continuously without overlapping labels; the arrow turns once and shrinks into the corner, with reversible collapse. interruptible spring transitions make expansion and collapse continuous, with coordinated fades and draw-phase decoration updates. Automatic and manual stacks share the motion while retaining click/selection behavior and reduced-motion support.

- **Note editor**: M3E tonal groups, a morphing Edit/Preview switch and spring press feedback. Tags, custom fields and image actions are clearer; the formatting toolbar and Save share a bottom dock above the keyboard. Checked Markdown list tasks now render as checked. Fullscreen editing, drafts and existing persistence are retained; no database changes.

- **Vault overview and list performance**: prepare title transliteration and cold lists off the UI thread after unlock to reduce pauses. Overview entries and database rows are composed as needed, with a lightweight short-load indicator. Filters, sorting, back navigation and vault locks are preserved; no database changes.

- **Common accounts and entry generators**: Redesign account templates, address editing and every entry generator mode with M3E shapes, press feedback and spring motion. Select modes directly; compact character groups combine selection and minimum counts, using tonal fills instead of decorative outlines. Generation rules, save/delete confirmation and database/preference formats are retained.

- **Move and storage pickers**: M3E sheets keep a compact database switcher above searchable folders. Search databases separately, group multiple selections by database and keep confirmation reachable. Wrapping names retain existing Move/Copy, selection, unlock and write checks.

- **Folder actions**: Group Rename, Move and Copy into connected rows, with Delete separate. Preserve existing actions and confirmation; retain interface/font scaling, scroll long content and keep Cancel reachable.

- **Filter menu performance**: Reduce repeated layout measurement and chip recreation when expansion preferences load. Keep the existing appearance and interactions; folder and quick-filter sections respect the expansion animation setting.

- **Wallet**: Long-press to select without opening a stack; tap its arrow to expand it. Drag cards and stacks into one saved order; neighbouring cards slide aside as you drag. You can also reorder cards within a stack. Fixed a crash when reordering a wallet that contained an incomplete MDBX document.

- **Interface size and motion**: The new 100% matches the old 90%; existing custom sizes keep their appearance. Adjust from 90% to 130% in 1% steps, preview as you drag and release to save. Scaling and stack transitions request a high refresh rate on supported displays. Passwords, Wallet, Authenticator, Notes, Passkeys, Steam and Vault now share one M3E menu that follows interface scaling, with Scan, Archive and Recycle Bin at the top of the password menu and labeled rows for other actions and short menus. Actions match the selected database; manual Wi-Fi sync appears only in Monica local views.

- **Themes and colors**: Amoled mode keeps the background black and uses dark gray to distinguish vault rows and authenticator cards ([#193](https://github.com/Monica-Pass/Monica/issues/193)). Fine-tune each of the six Monet palettes, preview changes across the page or paste a hex color. The keyboard and autofill picker also follow Amoled mode.

- **Screenshot protection**: When protection is off, the shield and status text in Settings turn red so you can see at a glance that screenshots are allowed ([#192](https://github.com/Monica-Pass/Monica/issues/192)).

- **Vault**: Moving an existing password to a locked Bitwarden vault now prompts you to unlock and resumes the save. Canceling or entering the wrong password keeps your edits ([#189](https://github.com/Monica-Pass/Monica/issues/189)). Search now finds account, billing address and note remarks. Recent and Frequent cards use less padding and omit account/site text already shown in the title, retaining usage counts, timestamps and large-text wrapping. Review display and grouping settings at a glance, or choose a stack mode for selected items before applying it. The password tab no longer has a separate aggregation switch; standalone items remain in the vault. Empty password lists and searches now show a clear message.

- **Autofill**: The two notification switches are now one live notification setting, preserving either previous opt-in. Enable Android autofill and notifications to pick entries or copy credentials from the notification. Accessibility is requested only when choosing Accessibility fill; cancelling keeps the picker open. Supported systems can display a Live Update. Login suggestions now survive incomplete form metadata in Alook ([#195](https://github.com/Monica-Pass/Monica/issues/195)).

- **Import & export**: Material 3 Expressive groups, morphing format icons and wavy progress unify file selection, content scope and confirmations, with rounded filled password fields, improved large-text layouts and format switching.

- **Generator**: Grouped settings and result action menus across generator modes retain the existing sliders and haptic feedback; the type menu uses tighter group spacing. History cards keep stable preview heights with Copy, View, Save and Delete menus. Filter Generated only, Copied or Used; copying and successful saves update the same record. Keep 50 unused results separately from 50 retained entries, preserving older history without a database upgrade.

- **Monica keyboard**: Swipe up on a top-row letter to type its number. The toolbar offers text copied in the last two minutes without keeping a clipboard history; sensitive clips and password fields hide the preview. Passwords, codes and wallet cards appear in grouped lists with a quick fill action.

- **Passkeys**: Fixed Bitwarden sync for passkeys with empty notes; failed entries can be retried directly. Android credential exchange preserves supported PRF, credBlob and largeBlob data when importing to Local, KeePass or MDBX and exporting again. When importing to Bitwarden, the preview explains which credentials it cannot store; other eligible credentials still import. Sign-in shows verification progress and lets you retry after canceling the master password prompt.

- **Version & Links**: Search and read open-source licenses offline. On Android 12 and later, the version and update dialogs can blur the page behind them.
