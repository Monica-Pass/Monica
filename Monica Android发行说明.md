# Monica Android 1.0.332 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- 修复横屏应用返回较慢时无障碍填充提前失败：选择页沿用前一页面方向，等待目标应用恢复时不消耗输入框重试次数，转为无障碍填充时关闭旧系统候选菜单；保留超时、锁屏、请求替换及目标应用/网页域名校验。

- 优化自动填充保存页加载：候选查询只读取匹配所需字段，登录保存不再扫描无关卡片；独立保存页避免启动主列表维护，按需读取账号建议和关联项目。仍检查全部登录库，并保留读取不完整提示、重试与锁定校验。

- Bitwarden 锁定时也可新建登录项目，密码沿用 Monica 加密先保存在本机；解锁后按自动同步设置上传，关闭自动同步时等待手动同步。自动填充仅使用当前已认证请求，不解锁主应用或读取、修改锁库中的旧项目。

- 密码列表与密码库的路径状态栏统一显示数据库锁定状态，点击可验证解锁；覆盖 Bitwarden、KeePass 及跟随主应用锁定的 Monica/MDBX。取消、切库或切到后台会终止当前解锁请求。

- 修复 Monica 未在后台时，自动填充验证身份后保存到 Bitwarden 仍报失败的问题。保存沿用当前填充请求的有效授权，遵循 Bitwarden 锁定设置；不会解锁整个主应用，关闭页面、锁定或取消后授权失效。

- MDBX 普通新建和编辑在本地原生提交后返回，外部文件显示待同步或同步失败并支持继续；减少同副本重复合并，保留外部修订与附件校验。补齐排队写入授权、目录操作恢复、整树迁移目标核验、原生目录与包装字段转换导出，以及部分不可读自动填充候选提示。

- MDBX 完整备份等待文件选择器返回且恢复前台后执行，并重新核对原解锁请求与数据库来源；锁定或页面销毁后不继续旧请求。文件提供器拒绝授权时明确失败，不扩大读取权限。

- 自动填充保存时，候选数据库读取不完整会显示受影响来源并支持重试；保留已加载项目，不再直接按无匹配进入新建。锁定或切到后台会终止请求。

- MDBX 补齐完整加密备份与独立恢复入口，包含外部附件及快照引用；保存重试绑定原操作与来源，外部发布失败可继续恢复。附近同步按单次操作合并原生提交并保留精确 JSON；复制更新已知附件引用，保留未知扩展。自动填充保存候选直接读取原生项目，正确识别带特殊前缀的账号；保存及读回沿用当前填充请求授权，避免保存后误报失败。修复大附件读取重复分配导致的内存不足。

- 优化 MDBX 新建与编辑保存：复用仍有效的授权会话，减少重复开库和详情页等待列表刷新；明确未提交的失败不再阻塞后续合法写入，未知结果仍保留恢复材料。

- 生成历史面板直接提供「全部、自动填充」等分类，筛选无结果时可显示全部；明确生成记录不等于密码库已更新。自动填充日志按敏感字段名脱敏，异常只记录类型；旧版诊断文件保留在本地但不再混入新导出。

- 生成器展示的新密码自动保存到生成历史，无需先复制；自动填充的强密码建议和选择器生成密码也会记录，复制或填充不重复添加。历史面板采用更紧凑的 M3E 分组布局，保留显示、复制、筛选，并将保存与删除收进菜单；历史不可读时保留原内容。

- 修复 MDBX 原生 UUID 项目的本机归档自动填充排除，以及归档/回收恢复后投影重复或无法重开的问题；导入预算包含大标题，保留回收状态并支持中断后继续。

- MDBX 密码、安全项目、Passkey、API Token 和 Steam 编辑以原生对象与修订为依据，保留扩展字段；附件与批量操作使用可重试的原生事务。已完整准备但中断的导入可在数据库详情重试，保留已提交内容及后续编辑。未来类型或版本保持只读，无法无损跨库迁移的项目会保留并提示。

- MDBX 的 WebDAV 连接与备份设置分开保存。打开已有库时只输入一次主密码，也支持仅用密钥文件或密码加密钥文件；读取目录失败时可原地重试。
- 文件夹、WebDAV 和 OneDrive全量备份统一列表、设置布局、底部操作栏与恢复流程。文件夹恢复可选择合并或替换 Monica 本地库，默认仅与本地数据去重，也可主动开启跨数据源去重；保留各来源的连接、加密和备份规则。
- 自动锁定设为「立即」时，选择文件或目录后可在验证身份后回到原操作；取消选择也可返回原页。

- 新增「数据库与备份 → 备份 → 文件夹备份」：通过系统文件选择器选择手机目录、SD 卡或 RSAF 等文件提供器。使用独立备份密码和现有加密 ZIP 格式，支持手动备份、定期检查、改动后备份及保留份数设置；锁定或不在前台时等待解锁后执行。
- 附近设备同步与 Bitwarden 同步列在「同步」组，文件夹和云端备份列在「备份」组。
- 文件夹备份写入新文件并读回校验，仅清理本次安装记录的完整自动备份；手动备份永久保留。云盘目录额外保留最近 48 小时的文件及至少两份更早备份，上传进度由文件提供器负责。权限失效、备份不完整或写入校验失败时保留旧备份。备份范围为 Monica 本地数据，外部库和连接配置不包含在内。
- 修复 MDBX 数据库信息页在写入失败后仍显示「已同步」的问题，状态与错误统一使用当前数据库记录；继续保留文件提供器并发写锁与冲突保护。
- 修复生成器密码强度标签固定显示中文的问题，五档强度随当前语言显示，并纠正阿拉伯语、法语、印尼语、意大利语和土耳其语对「中等」强度的误译。

## English

- Fix accessibility filling failing before a slow return to a landscape app. The picker follows the previous screen orientation; waiting for the target no longer consumes form retries, and switching to accessibility completes the old system dropdown. Timeouts, lock/replacement cancellation, and app/domain checks remain enforced.

- Speed up the autofill save page: read only matching fields, skip unrelated wallet payloads, and avoid starting main-list maintenance for a standalone save. Load optional account suggestions and references when used. All login vaults still participate; incomplete-read warnings, retries and lock checks remain.

- Create new Bitwarden logins while the vault is locked. Passwords retain Monica encryption locally; unlocking resumes uploads according to automatic sync settings, or leaves them for manual sync. Autofill uses only the authenticated request without unlocking the main app or opening existing locked items.

- Password and vault breadcrumb bars now show database lock status with an unlock action for Bitwarden, KeePass and Monica/MDBX app locks. Cancelling, switching vaults or backgrounding ends the current unlock request.

- Fixed Bitwarden saves failing after autofill authentication when Monica was not already running. Saving uses the current authenticated fill request and respects Bitwarden lock settings without unlocking the main app; closing, locking or cancelling revokes that authorization.

- MDBX ordinary create/edit returns after durable local native commit; external files show pending/failed sync with retry. Reduces redundant same-copy merges while retaining revision and attachment checks. Adds queued-write authorization, recoverable folder operations, full-tree transfer verification, native-folder/wrapped-field conversion exports, and partial autofill-candidate warnings.

- Complete MDBX backup waits for foreground restoration after the system picker and revalidates the original unlock request and database source. Locking or destroying the page cancels the old request; provider permission failures do not expand access.

- Autofill saving now reports incomplete candidate reads with affected sources and retry. Loaded entries remain selectable; incomplete scans no longer silently open a new entry. Locking or backgrounding the review ends the request.

- Added complete encrypted MDBX backup and independent restore, including external attachments and snapshot references. Save retries retain operation/source identity and resume failed publication. Nearby sync batches native commits and preserves exact JSON; copies remap known attachment references while retaining extensions. Autofill save candidates read native entries and match accounts with special prefixes correctly. Saving and reading back retain the current fill request authorization, preventing false failure messages after saving. Fixed duplicate buffering that could exhaust memory for large attachments.

- Improved MDBX create/edit saves by reusing valid authorized sessions and avoiding redundant vault unlocks and list refreshes ahead of details. Proven uncommitted failures no longer block later valid writes; uncertain results retain recovery material.

- History now offers visible category filters, including Autofill, with a Show all reset for empty results. Generation history does not imply a vault update. Autofill logs redact sensitive metadata and retain only exception types; older diagnostic files remain local and are excluded from new exports.

- Newly displayed generator passwords are saved to history automatically, including strong autofill suggestions and picker-generated passwords. Copying or filling does not add duplicate entries. The compact M3E history sheet keeps reveal, copy and filter actions, with save and delete in menus; unreadable history is preserved.

- Fixed local autofill exclusion for archived native MDBX UUIDs and duplicate or unreadable projections after archive/trash restoration. Import batches include title sizes, retain trash state and support explicit recovery after interruption.

- MDBX password, secure-item, Passkey, API Token and Steam editing now uses native objects and revisions while preserving extension fields. Attachments and bounded selections use retryable native transactions. Prepared imports interrupted before completion can be retried from database details without rewriting committed items or later edits. Future types and versions remain read-only; entries that cannot be transferred losslessly are retained with an error.

- MDBX WebDAV connections now keep backup settings separate. Existing vaults accept a password, a key file, or both, without asking to confirm the password. Failed directory listings can be retried in place.
- Folder, WebDAV and OneDrive full backups now share their history, settings layout, bottom actions and restore flow. Folder restore offers merge or replace for Monica local data, with local-only deduplication by default and optional cross-source deduplication. Provider-specific connections, encryption and backup rules remain available.
- With immediate locking, verifying your identity after choosing a file or folder resumes the original operation. Cancelling the picker also returns to the original screen after verification.

- Added Database & Backup → Backup → Folder backup. Select device storage, an SD card or a document provider such as RSAF through the system picker. Uses a separate backup password and the existing encrypted ZIP format, with manual backups, periodic checks, backups after changes and configurable retention. Locked or background sessions defer work until Monica is unlocked and visible.
- Nearby device sync and Bitwarden are grouped under Sync. Folder and cloud backups are grouped under Backup.
- Folder backups create new files and verify their bytes by reading them back. Cleanup only applies to complete automatic backups recorded by this installation; manual backups remain permanent. Cloud providers retain files from the last 48 hours and at least two older generations, and manage remote upload themselves. Lost permissions, incomplete data and failed write verification preserve existing backups. The scope is Monica local data; external vaults and connection settings are excluded.
- Fixed MDBX database information showing “In sync” after a write failure. Status and errors now come from the current database record, preserving provider write-lease and conflict protection.
- Fixed generator password-strength labels remaining in Chinese. All five levels now follow the selected language. Corrected the middle rating in Arabic, French, Indonesian, Italian and Turkish.
