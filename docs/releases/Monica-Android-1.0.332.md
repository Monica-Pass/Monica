# Monica Android 1.0.332 · Hanekawa Tsubasa

发布日期 / Released: 2026-11-29

## 中文

- 密码详情隐藏旧版内部标识与登录类型字段，包括其重复副本；只调整展示，保留原始数据、普通同名自定义字段及未知扩展。

- 优化 MDBX 密码详情：直接读取当前原生项目，账号、密码和字段一次加载；分组关系复用有效索引，缺失时先显示当前项目再解析成员。列表进入详情时，类型判断与页面共用同一次只读结果，复用有效原生连接，避免导航预检再次开库，并修复来源列表加载时序导致详情误退出的问题。移除详情和历史订阅触发的重复编辑器准备与投影回写，保留锁定、来源及修订校验。

- 修复 MDBX 保存后自动同步被旧重试延迟的问题：前台新建、编辑及时触发并合并后续同步，已有同步运行时保留本地修改的后续请求；外部文件无法打开时及时返回失败并保留重试。数据库信息页从当前记录读取状态与错误，写入失败不再误报「已同步」，保留文件提供器并发写锁与冲突保护；路径栏同步按钮固定在右侧，不再被状态文字挤动。

- 优化 MDBX 新建与编辑：复用有效授权会话，在本地原生提交后返回，减少重复开库、同副本合并和详情页等待列表刷新；外部同步待完成或失败时可继续重试，保留修订与附件校验。排队写入重新核验授权，重试绑定原操作与来源；确定未提交的失败不再阻塞后续写入，结果未知时保留恢复材料。自动填充保存及读回沿用当前请求授权，避免保存后误报失败。

- MDBX 密码、安全项目、Passkey、API Token 和 Steam 编辑以原生对象与修订为依据，保留扩展字段；附件与批量操作使用可重试的原生事务。未来类型或版本保持只读，无法无损跨库迁移的项目会保留并提示。

- 补齐 MDBX 目录操作恢复、整树迁移目标核验，以及原生目录与包装字段的转换导出。附近同步按单次操作合并原生提交并保留精确 JSON；复制更新已知附件引用并保留未知扩展，减少大附件读取的重复内存分配。

- 修复 MDBX 原生 UUID 项目的本机归档自动填充排除，以及归档/回收恢复后投影重复或无法重开的问题。导入预算包含大标题并保留回收状态；已完整准备但中断的导入可在数据库详情继续，保留已提交内容及后续编辑。

- MDBX 新增完整加密备份与独立恢复入口，包含外部附件及快照引用。备份等待文件选择器返回且恢复前台后执行，重新核对原解锁请求与数据库来源；锁定或页面销毁后不继续旧请求，文件提供器拒绝授权时明确失败，不扩大读取权限。

- MDBX 的 WebDAV 连接与备份设置分开保存。打开已有库时只输入一次主密码，也支持仅用密钥文件或密码加密钥文件；读取目录失败时可原地重试。

- 修复独立 Passkey 移入 MDBX，数据库管理、Passkey 页和密码聚合列表统一复制/移动流程，保留元数据和可保留的原生扩展；复制保留来源，同库换目录不重建凭据。冲突或未确认的写入不误删目标，跨库删源前持续核验目标；不可导出或受备份标志、签名历史限制的密钥保留并提示。删源后中断可凭加密操作记录与原生回执从数据库管理继续，重试不重复创建；来源或目标已被修改时保留恢复记录并提示。

- 优化自动填充保存页的多库检查：新增「保存时检查的数据库」，默认跟随列表范围，也可多选；读取前筛选来源，仅查询匹配所需字段，跳过无关卡片及空账号等不可能匹配的扫描，减少网址解析与原生修订摘要的重复开销。独立保存页不再启动主列表维护，账号建议和关联项目按需加载；MDBX 候选直接读取原生项目，正确识别带特殊前缀的账号。

- 自动填充保存页采用与附近同步一致的 M3E 变形加载指示器，适配深浅主题和大字号，候选按来源逐步显示。查找期间可主动选择新建；读取不完整时显示受影响来源并支持重试，保留已加载项目，不再直接按无匹配进入新建。锁定、取消或切到后台会终止当前请求。

- 修复 Monica 未在后台时，自动填充验证身份后保存到 Bitwarden 仍报失败的问题。Bitwarden 锁库时也可新建登录项目，沿用 Monica 加密先保存在本机，解锁后按自动同步设置上传，关闭自动同步则等待手动同步。自动填充只使用当前已认证请求并遵循 Bitwarden 锁定设置，不解锁主应用或读取、修改锁库中的旧项目；关闭页面、锁定或取消后授权失效。

- 密码列表与密码库的路径状态栏统一显示数据库锁定状态，点击可验证解锁；覆盖 Bitwarden、KeePass 及跟随主应用锁定的 Monica/MDBX。取消、切库或切到后台会终止当前解锁请求。

- 修复横屏应用返回较慢时无障碍填充提前失败：选择页沿用前一页面方向，等待目标应用恢复时不消耗输入框重试次数，转为无障碍填充时关闭旧系统候选菜单；保留超时、锁屏、请求替换及目标应用/网页域名校验。

- 生成器展示的新密码、自动填充强密码建议及选择器生成密码自动进入生成历史，无需先复制，复制或填充不重复添加。历史面板采用紧凑 M3E 分组布局，提供「全部、自动填充」等分类，筛选无结果时可显示全部；保留显示、复制操作，保存与删除收进菜单。生成记录不等于密码库已更新，历史不可读时保留原内容。

- 自动填充日志按敏感字段名脱敏，异常只记录类型；旧版诊断文件保留在本地，不再混入新导出。

- 新增「数据库与备份 → 备份 → 文件夹备份」：通过系统文件选择器选择手机目录、SD 卡或 RSAF 等文件提供器，使用独立备份密码和现有加密 ZIP 格式，支持手动备份、定期检查、改动后备份及保留份数设置；锁定或不在前台时等待解锁并回到前台后执行。设置中附近设备同步与 Bitwarden 列在「同步」组，文件夹和云端备份列在「备份」组。

- 文件夹、WebDAV 和 OneDrive 全量备份统一列表、设置布局、底部操作栏与恢复流程。文件夹恢复可选择合并或替换 Monica 本地库，默认仅与本地数据去重，也可主动开启跨数据源去重；保留各来源的连接、加密和备份规则。

- 文件夹备份写入新文件并读回校验，仅清理本次安装记录的完整自动备份；手动备份永久保留。云盘目录额外保留最近 48 小时的文件及至少两份更早备份，上传进度由文件提供器负责。权限失效、备份不完整或写入校验失败时保留旧备份。备份范围为 Monica 本地数据，外部库和连接配置不包含在内。

- 自动锁定设为「立即」时，选择文件或目录后可在验证身份后回到原操作；取消选择也可在验证后返回原页。

- 修复生成器密码强度标签固定显示中文的问题，五档强度随当前语言显示，并纠正阿拉伯语、法语、印尼语、意大利语和土耳其语对「中等」强度的误译。

## English

- Password details hide legacy internal ID and login-type fields, including repeated copies. Stored data, ordinary repeated custom fields and unknown extensions remain intact.

- MDBX password details read the selected native object once for account, password and fields. Valid group indexes are reused; missing relations load after selected content. List-to-detail routing shares the authorized result with the page and reuses the valid native connection instead of reopening for type checks, and source-list loading no longer spuriously closes the detail page. Detail and history subscriptions no longer prepare editors or rewrite projections, retaining lock, source and revision checks.

- MDBX foreground saves promptly trigger coalesced sync without waiting behind an older retry; local changes made during an active sync retain a follow-up request. Unavailable external files fail promptly with retry retained. Database information uses the current record for status and errors instead of showing “In sync” after a failed write, preserving provider write leases and conflict checks. The breadcrumb sync button stays at the trailing edge as status text changes.

- MDBX create/edit reuses valid authorized sessions and returns after durable local native commit, reducing repeated vault opens, same-copy merges and detail-page waits for list refreshes. Pending or failed external sync remains retryable with revision and attachment checks. Queued writes revalidate authorization; retries retain operation/source identity. Proven uncommitted failures no longer block later writes, while uncertain results retain recovery material. Autofill saves and readback use the current request authorization to avoid false failure messages after saving.

- MDBX password, secure-item, Passkey, API Token and Steam editing uses native objects and revisions while preserving extension fields. Attachments and bounded selections use retryable native transactions. Future types and versions remain read-only; entries that cannot be transferred losslessly are retained with an error.

- Adds recoverable MDBX folder operations, full-tree transfer destination verification, and conversion exports for native folders and wrapped fields. Nearby sync batches native commits per operation and preserves exact JSON. Copies remap known attachment references while retaining unknown extensions; large-attachment reads avoid duplicate buffering that could exhaust memory.

- Fixes local autofill exclusion for archived native MDBX UUIDs and duplicate or unreadable projections after archive/trash restoration. Import batches account for title sizes and retain trash state. Fully prepared but interrupted imports can resume from database details without rewriting committed items or later edits.

- Adds complete encrypted MDBX backup and independent restore, including external attachments and snapshot references. Backup waits for foreground restoration after the system picker and revalidates the original unlock request and database source. Locking or destroying the page cancels the old request; provider permission failures are reported without expanding access.

- MDBX WebDAV connections keep backup settings separate. Existing vaults accept a password, a key file, or both, without asking to confirm the password. Failed directory listings can be retried in place.

- Fixes standalone Passkey transfers into MDBX across database management, the Passkey page and the aggregated password list. Copies retain their source; transfers preserve metadata and supported native extensions, and same-vault folder moves retain credential identity. Conflicting or unconfirmed writes do not delete existing targets; cross-vault moves retain destination checks and the lease through source deletion. Non-exportable keys or keys restricted by backup flags or signature history are retained with an explanation. Moves interrupted after source deletion resume from database management using encrypted operation records and native receipts, without duplicate credentials. Changed sources or targets retain recovery records for review.

- Speeds up multi-vault autofill save checks. “Databases to check when saving” follows the default list scope or a custom multi-vault selection. Sources are filtered before reads; queries load matching fields only, skip unrelated cards and impossible matches such as empty accounts, and reduce repeated URL parsing and native revision formatting. Standalone saves avoid main-list maintenance and load account suggestions and references on demand. MDBX candidates come directly from native entries and correctly match accounts with special prefixes.

- Autofill saving uses the same M3E morphing loading indicator as Nearby sync, with light/dark themes and large text. Candidates appear progressively; users can explicitly choose to create an entry while checking continues. Incomplete reads identify affected sources and offer retry while keeping loaded entries selectable, rather than silently treating an incomplete scan as no match. Locking, cancelling or backgrounding ends the current request.

- Fixes Bitwarden saves failing after autofill authentication when Monica was not already running. New logins can also be created while the Bitwarden vault is locked, encrypted locally by Monica and uploaded after unlocking according to automatic sync settings, or left for manual sync. Autofill uses only the current authenticated request and respects Bitwarden lock settings without unlocking the main app or reading or modifying existing locked items. Closing the page, locking or cancelling revokes that authorization.

- Password and vault breadcrumb bars show database lock status with an unlock action for Bitwarden, KeePass and Monica/MDBX app locks. Cancelling, switching vaults or backgrounding ends the current unlock request.

- Fixes accessibility filling failing before a slow return to a landscape app. The picker follows the previous screen orientation; waiting for the target no longer consumes form retries, and switching to accessibility closes the old system dropdown. Timeouts, lock/replacement cancellation, and app/domain checks remain enforced.

- Newly displayed generator passwords, strong autofill suggestions and picker-generated passwords enter history automatically; copying or filling does not add duplicates. The compact M3E history sheet offers categories including All and Autofill, with Show all for empty results, reveal and copy actions, and save/delete in menus. Generation history does not imply a vault update, and unreadable history is preserved.

- Autofill logs redact values identified by sensitive field names and retain only exception types. Older diagnostic files remain local and are excluded from new exports.

- Adds Database & Backup → Backup → Folder backup. Select device storage, an SD card or a document provider such as RSAF through the system picker. Uses a separate backup password and the existing encrypted ZIP format, with manual backups, periodic checks, backups after changes and configurable retention. Work waits until Monica is unlocked and visible. Settings group Nearby device sync and Bitwarden under Sync, and folder/cloud backups under Backup.

- Folder, WebDAV and OneDrive full backups share their history, settings layout, bottom actions and restore flow. Folder restore offers merge or replace for Monica local data, with local-only deduplication by default and optional cross-source deduplication. Provider-specific connections, encryption and backup rules remain available.

- Folder backups create new files and verify their bytes by reading them back. Cleanup only applies to complete automatic backups recorded by this installation; manual backups remain permanent. Cloud providers retain files from the last 48 hours and at least two older generations, and manage remote uploads themselves. Lost permissions, incomplete data and failed write verification preserve existing backups. The scope is Monica local data; external vaults and connection settings are excluded.

- With immediate locking, verifying your identity after choosing a file or folder resumes the original operation. Cancelling the picker also returns to the original screen after verification.

- Fixes generator password-strength labels remaining in Chinese. All five levels follow the selected language, with corrections to the middle rating in Arabic, French, Indonesian, Italian and Turkish.

## 浏览器扩展用户的可选补丁 / Optional patch for browser extension users

在测试 Monica 浏览器扩展更新时，我们发现 Android 的 Wi-Fi 附近同步有一个问题：手机可能拒绝接收在浏览器扩展中创建的通行密钥（Passkey），导致本次同步失败。我们为普通版 **1.0.332** 追加了两份已修复的 APK，版本号保持不变。只有使用这项跨端同步功能的用户需要安装补丁；原版 1.0.332 的其他使用场景不受此次问题影响。给大家带来的不便，我们深表歉意。

While testing an update to the Monica browser extension, we found an Android Wi-Fi Nearby sync issue: the phone could reject a passkey created in the extension, causing the sync to fail. We’ve added two patched APKs to the standard **1.0.332** release without changing the version number. This update is optional and only needed if you use this sync feature; other uses of the original 1.0.332 release are unaffected by this issue. We’re sorry for the inconvenience.

**补丁下载 / Patched APKs:** [arm64-v8a](https://github.com/Monica-Pass/Monica/releases/download/V1.0.332/Monica-Android-arm64-v8a-1.0.332-26112912-01-passkey-patch.APK) · [armeabi-v7a](https://github.com/Monica-Pass/Monica/releases/download/V1.0.332/Monica-Android-armeabi-v7a-1.0.332-26112912-01-passkey-patch.APK)

请选择与设备架构匹配、文件名以 `-passkey-patch.APK` 结尾的附件，直接覆盖安装，无需卸载或清除数据。原 APK 仍保留，仅更新浏览器扩展不会修复手机端。

Download the asset for your device ending in `-passkey-patch.APK` and install it over your current app. There is no need to uninstall or clear your data. The original APKs remain available; updating the extension alone does not fix the phone.

[Android 源码修复 / Android source fix](https://github.com/Monica-Pass/Monica/commit/e75fcb9b6b1df0a895c59b7ff3f3cbbad1fbc971)
