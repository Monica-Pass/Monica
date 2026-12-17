# Monica Android 1.0.335 · Ononoki Yotsugi

状态 / Status: 未发布 / Unreleased

## 中文

- 接入 MDBX3，使用 [MDBX PR #6](https://github.com/Monica-Pass/Mdbx/pull/6) 合并后的分模块引擎。新库使用 MDBX-3 格式，已登记的原生旧库在升级前保留本机恢复副本。恢复 MDBX2 完整备份时先验证原始清单，再升级独立副本。Power 模式会在保存新密码前检查写入权限。
- 「添加 Steam 账号」将 maFile 和密钥导入、密码和二维码登录分成两组，支持大字号和减少动画。登录页右上角新增红色问号，点开可查看第三方登录风险并直接选择本地验证码。登录、风险说明、本地验证码和迁移确认在同一张卡片内切换，返回登录页会保留已填内容。二维码需手动生成，点按已展开的二维码可取消本次登录。登录与验证码提交期间拦截重复操作，失败后停止自动重复提交。添加或迁移验证器前会显示 SteamID、旧令牌失效及交易限制提示，确认后才继续。
- [#215](https://github.com/Monica-Pass/Monica/issues/215) 修复 Steam 市场旧接口返回 404 导致在售物品无法加载的问题，适配新版挂单与分页。会话失效或加载失败时显示错误提示，避免误显示为空列表。市场页也修正了因缺少交易确认权限而误报会话缺失的问题。
- [#214](https://github.com/Monica-Pass/Monica/issues/214) 修复从 Monica 同步到 Bitwarden 后 Steam Guard 验证码显示错误的问题。独立验证器和登录条目都使用 Bitwarden 的 `steam://` 格式。已受影响的条目可在更新后重新编辑保存并同步。
- 修复应用进程重启后，通过自动填充验证并更新同一 Bitwarden 库的已有密码时，保存仍提示解锁数据库的问题。
- 新增对 [LibreCaBLE](https://github.com/GN998/LibreCaBLE) 的支持。没有 Google 移动服务（GMS）的手机也可以通过它扫描电脑上的二维码，用 Monica 保存的通行密钥登录。LibreCaBLE 是独立的第三方开源项目，与 MonicaPass 无隶属关系，也未获 MonicaPass 背书。该项目未经安全审计，请自行决定是否使用。
- [#213](https://github.com/Monica-Pass/Monica/issues/213) 修复从 Bitwarden 同步的登录条目带有页面加载自动填充或 HTTP 身份验证设置时，整批明文或密码加密 JSON 导出失败的问题。导出文件按 Bitwarden 标准格式省略这两个开关，原库保留设置。
- 修复安全分析把本地库和 Bitwarden 等不同库中的同一登录凭据算作多个账号的问题。检查重复密码和重复网址时，能识别的跨库副本只计一次，其他账号复用密码仍会提示。
- 同一条 API Key 凭据可以添加多把密钥，共用网站、接口地址和备注。每把密钥默认隐藏，可单独查看、复制、编辑或移除。
- Bitwarden 同步冲突现在可在同步队列或同步问题中逐项比较。确认后可保留本机版本或使用服务器版本，也可稍后处理。同步结果分别统计冲突、失败和已完成的更新。
- 选择 KeePass 数据库作为导出来源或参与比较的第二个库时，如果该库在 Monica 主应用中已解锁，即使它已移出内存缓存，也无需重复解锁。锁定后需重新解锁才能访问。
- 修复同一账号的多把通行密钥放在保险库的同一文件夹时可能只显示一条的问题。即使备注相同或都为空，也能分别查看和选择每把通行密钥。
- 统一身份验证弹窗的密码输入、生物识别入口和错误提示。身份验证、删除确认、Bitwarden 账号管理和 Send 接收弹窗现在跟随全局防截屏设置。批准 Bitwarden 新设备登录时，账号单独显示，输入框明确标注「Monica 主密码」。
- 加快回收站多选永久删除、清空和过期清理。列表一次刷新，删除失败的条目保留在回收站，可重试。
- 从 Monica Plus 进入「支持作者」时，二维码、自由打赏和线上支持平台与直接进入时一致。仅从 Plus 进入时，页面底部显示激活按钮。
- 重新设计附件预览窗口。短文本按内容调整高度，长文本自动换行，PDF 可用底部页码控件翻页。打开和保存按钮移至下方，为文件名留出空间。
- 移动或复制时，数据库列表和新建条目时一样平滑展开、收起，箭头同步旋转，搜索框和确认按钮保持原位。
- Bitwarden 和 Steam 登录批准弹窗跟随全局防截屏设置。Bitwarden 在前台按自动同步和网络设置补查已解锁账号的登录请求；Steam 分账号检查登录请求，修复非默认账号详情可能看不到请求的问题。关闭弹窗后仍可在「账号与同步」查看待处理请求。
- 修复 Bitwarden 同步请求合并或跳过后误报成功的问题。退出页面不再把取消等待记为同步失败；全库下载意外断开时，客户端会单独重试一次下载，不重复提交本轮修改。
- 密码搜索会复用当前范围的搜索数据。自定义字段修改后自动刷新，% 和 _ 按字面匹配，受保护字段只搜标题。减少 MDBX 项目搜索和自动填充读取的无关数据。
- [#212](https://github.com/Monica-Pass/Monica/issues/212)：验证身份后，可将所选库的 TOTP 密钥、账号、发行方、算法、位数和周期批量导出为明文 CSV。导入与导出类型均新增 Google 验证器二维码，每张最多 10 个账号，多张可分批扫描、收齐后勾选导入。修复部分旧密钥导致整批二维码导出失败的问题。格式无效或单张二维码容纳不下的记录会计入跳过数量，其余账号可继续导出。
- 通行密钥按网站偏好与目标库协商，新增后量子 ML-DSA-44/65/87 和传统 P-384。Bitwarden 原生写入支持 P-256、P-384（ES384），不接收 ML-DSA。新凭证签名计数保持为零，已有正数计数不再归零。
- 新版「安全中心」在本机检查已保存的网址，标出域名中混用不同文字的易混字符。打开「可疑网址」，可对照已保存的域名、外观相似的写法和编码域名。
- 新增「账号与同步」页，可集中查看账号状态、手动同步。展开动态胶囊可查看账号概览，收到登录请求时可点按胶囊核对。打开 Bitwarden 或 Steam 登录请求时，快捷概览会自动收起，关闭请求后直接回到设置页。
- 在设置搜索中向右滑动，即可直接收起搜索框和结果列表。
- 在 Monica 前台收到 Bitwarden 或 Steam 登录请求时，可在底部弹窗中核对登录信息。提醒优先使用实况通知，实况通知不可用时改用普通通知。
- 更新删除确认弹窗，调整列表项侧滑后回弹的动效。

- 支持导入 1Password 的未加密 1PUX v3 文件。各类项目以密码条目保存，保留分组自定义字段、隐藏状态、历史密码、文档和附件。缺少引用的附件时，导入会在写入前停止。

- 目标版本升级至 Android 17（targetSdk 37），最低支持版本仍为 Android 8.0（minSdk 26）。
- Android 14 及以上可在「设置 → 功能拓展」开启应用内预测性返回，默认关闭。在支持的页面上，滑动返回可预览上一页，取消手势即可留在当前页。首页仍需连续返回两次才会退出。
- Android 17 及以上使用附近同步或连接局域网内的 WebDAV、Bitwarden 服务器时，可按需授权访问局域网。未授权时，附近同步暂停，已配对设备和同步设置保留。可在「权限管理 → 局域网」重新授权。
- 测试 WebDAV 连接失败或取消时，保留原备份地址和凭据。
- 修复带验证码的 Bitwarden 登录条目在上传回执丢失后，可能因验证码格式不同而重复创建的问题。匹配到多条记录时保留本地修改，等待确认。
- 跨库移动笔记、验证器和卡证时，先保存并核对目标，再将 Bitwarden 来源加入回收站队列。笔记列表复制会保留自定义字段和隐藏属性，写入完成后才计入成功。
- Bitwarden 首次上传期间的编辑会保留。SSH 密钥、笔记、卡证和通行密钥等若丢失创建回执，会在同步时核对密文，无法唯一确认时保留本地记录并暂缓重发。
- 修复部分旧版 Bitwarden 账号无法管理主密码和 KDF 的问题，统一输入校验。可单独识别的异常文件夹或 Send 不再阻止正常登录条目上传。
- MDBX 通过 WebDAV 下载遇到短暂断线时可自动重试。后台同步会尊重服务器限流时间，并限制连续重试次数。
- 自动填充设置按系统选择和应用内开关显示启用状态，移除按品牌或输入法推测的兼容性提示。HyperOS 用户可从「系统设置」分组验证身份后直达「HyperOS 兼容设置」。
- 修复在横屏应用中点选自动填充账号时，验证页可能反复切换屏幕方向并重新要求指纹验证的问题。
- 自动填充读取 KeePass 数据库期间若授权失效，会丢弃本次读取产生的解码缓存。
- 支持登录和同步新版 Bitwarden 账号，使用 ML-DSA-44 验证账号安全状态和公钥。新版个人库新建条目使用独立的 XAES-256-GCM 密钥。通过官方美国区或欧洲区注册时采用 Argon2id，已有账号不会自动迁移。
- 新版 Bitwarden 个人账号可修改主密码和密钥派生设置（KDF）。修改后重新登录即可核对结果，断线时不会重复提交。新版加密条目可跨库移动或复制，遇到无法完整保留的字段会停止并保留来源。
- Bitwarden 账号安全页新增「登录请求」：核对设备、IP 和指纹短语后，可批准或拒绝新设备登录。前台实时连接收到请求时会提醒，批准前需验证 Monica 主密码。
- 开启自动填充的验证码自动复制后，原生 KeePass、MDBX 登录也可复制内置的动态验证码。自动复制使用敏感剪贴板，并遵循剪贴板清理设置。

- 普通 Android 版新增 Google 云端硬盘，可为 Monica 本地数据创建加密备份或恢复，在 KeePass 和 MDBX 管理页连接云端数据库。只申请应用文件访问权限，切换 Google 账号不会解除原账号的授权。
- Google 云端硬盘可按账号在本机预设备份密码。打包期间数据变化或读取时短暂断线会自动重试一次，上传回执丢失时会核对云端文件。
- Google 云端硬盘可按账号记住备份范围和加密格式。保存备份密码后，可开启自动备份和变更后备份，联网且 Monica 在前台解锁时执行。
- 加快 Google 云端硬盘备份。仅备份验证器时会跳过其他条目的附件，全量备份中的附件只保存一份可跨设备恢复的副本，小文件上传也减少了网络请求。

- 修复银行卡和证件详情展开字段菜单时，卡片位置和间距发生跳动的问题。
- 从卡包打开回收站时，「新建」不再遮住返回按钮。点击返回按钮或使用系统返回都能回到卡包。
- 快速初始化采用新的分页与图形动效，可预览预设、调整底栏和笔记布局。导入后有多个可用数据库时，可为 ALL 视图选择默认新建位置；只有本地库时会跳过这一步。
- 新安装默认使用分层文件夹、密码列表快捷筛选，验证器和笔记使用磁贴，密码卡片显示绑定的验证码。升级保留原有布局，包括从未手动调整的设置。
- 在「数据库与备份 → 数据库工具」可为 ALL 视图固定新建数据库。默认沿用上次新建的位置，包括文件夹；在指定库中新建仍跟随当前库。
- [#201](https://github.com/Monica-Pass/Monica/pull/201) 后续修复：跨库移动和复制登录时，KeePass 可往返保存重名、自定义保留名和隐藏字段。移动前会核对目标能否完整保存；遇到无法转换的原生字段或来源已被修改，会保留原记录。
- 修复 SSH 密钥从 KeePass 移回时被识别为未知条目，以及条码移库后变成普通密码的问题。笔记的标签、Markdown 格式和独立备注也可通过 Bitwarden 往返保留。
- Bitwarden JSON 导入现在会列出不兼容的条目和原因。确认后只导入完整、兼容的条目；文件损坏或文件夹归属不明确时不会写入。
- 将带附件的笔记嵌入 MDBX 登录条目时，保存会核对附件内容，再写入关联；附件本身引起的版本变化不会再导致误报冲突。
- KeePass 银行卡往返后保留卡面和编辑区顺序；验证码保留设置链接、mOTP 与 Steam 的附加参数。其他客户端更换 Steam 密钥后，Monica 不会沿用旧账号的撤销码等秘密。
- 修复 KeePassXC 从 Monica 写入的 KeePass 条目生成错误验证码：SHA-256、SHA-512 验证码不再被旧式字段误读为 SHA-1。

- 网页自动填充会跳过放不下完整密码的表单和标注冲突的栏位，仍可识别缺少标注的登录框。支持六格验证码、四格卡号，以及从证件填写分开的电话区号和号码。
- 精简「密码列表自定义」的开关标题和说明，路径与返回设置只显示标题。
- 系统自动填充列表四周留白一致，首尾圆角更贴合弹窗。开启「网站图标」后，绑定当前应用且未自定义图标的账号可显示应用图标；网页和其他账号使用统一的钥匙图标。新密码栏可查看、重新生成、复制或使用强密码。
- 从「添加密码」进入「选择存储位置」时，数据库列表现在会在原位平滑展开和收起；开启「减少动画」后直接切换。
- [#208](https://github.com/Monica-Pass/Monica/issues/208) 局域网同步遇到无法读取的附件时，会尝试同一库中校验通过的相同副本。没有可用副本时，详情会提示文件名，自动同步会延后重试，仍可手动重试。
- [#206](https://github.com/Monica-Pass/Monica/issues/206)：创建通行密钥时，关闭主密码验证后可以重试或取消。已验证的保存请求遇到页面重建会取消；网站明确排除已有密钥时，不会再创建一把。
- 修复「密码」页在上次选择的 KeePass 文件夹找不到或路径对应多个文件夹时反复闪退的问题。快捷文件夹按唯一标识打开；旧选择无法确定时，可返回该数据库重新选，无需清除数据。
- 密码详情现在逐条列出网址，点哪一条就打开哪一条。兼容导入时用换行分隔的网址，并保留单个网址路径和查询参数中的逗号。
- 银行卡和证件详情突出显示卡号或证件号，在有效期旁标明状态，并保留顶部卡面和右下角操作栏。在「安全分析 → 银行卡与证件有效期」可分别查看已到期和 30 天内到期的卡包项目，点按即可打开详情。银行卡有效至月末；未填、长期有效或无法识别的日期不会误报。
- MDBX 通过 WebDAV 同步时，慢速数据库和附件传输不再受 15 秒连接检查时限影响。已有目录无需逐层检查；上传前短暂断线会重新核对目标，取消或中断下载会保留上次完整文件。
- 修复 MDBX 在两份副本同时编辑后可能漏传本机冲突或合并历史的问题。此后新保存的记录能在另一份副本中重开，原冲突仍可查看。
- [#204](https://github.com/Monica-Pass/Monica/issues/204)：修复部分 Android 设备同步 Bitwarden 时，因密码历史时间带有 `+00:00` 等时区偏移而漏掉整条登录记录的问题。编辑后仍保留原有密码历史。
- 改进 Bitwarden 部分同步失败的处理：能识别是哪条记录时，正常项目会继续下载，读不出的项目保留上次内容并列入失败详情。服务器未返回文件夹列表不会清空文件夹；读不全的删除记录不会抹掉待上传的修改。空库保护也覆盖归档登录和安全笔记；相同时刻的不同写法不再阻止上传。
- 修复旧版 Android 在同步上千条记录或文件夹时可能无法完成清理的问题。手动清理 Send 缓存时，即使有上千条不可读的分享，也只清除已同步且可读取的旧分享。
- 从 Edge 网页表单打开自动填充时，Monica 现在会显示当前域名并推荐本站账号；无法确认网站时会提示。兼容模式下识别出注册或重置页面时，不会把已保存的密码填入新密码框。
- 修复了 KeePass 账号出现在 Monica 的推荐列表、却没有出现在 Android 系统自动填充菜单的问题。现在，已解锁 KDBX 库中的匹配账号可以和本地账号一起选择。已锁定的库不显示；选择账号后仍按自动填充设置验证身份。
- 在 Android 9 及以上版本，登录时先输入部分手机号或账号，系统不再因这些文字而筛掉「Monica 自动填充」入口。具体账号仍按原规则匹配。
- 设置 → 自动填充与通行密钥中可为新通行密钥启用 WebAuthn PRF，默认关闭。仅在网站请求且保存到本地、KeePass 或 MDBX 时生效；已有密钥不变。含 PRF 的密钥标明不能迁入 Bitwarden，无法保留 PRF 的移动和复制会被阻止。通过 Android 向其他密码管理器发送凭据时，会跳过未验证可保留 PRF 的通行密钥，并保留原件。

## English

- Integrated MDBX3 using the modular engine from [MDBX PR #6](https://github.com/Monica-Pass/Mdbx/pull/6). New vaults use MDBX-3. Monica saves a local recovery copy before upgrading a registered legacy native vault and verifies the original manifest before upgrading an independent copy of a complete MDBX2 backup. Power mode checks write access before saving a new password.
- The redesigned Steam account picker groups maFile and key imports separately from password and QR sign-in. It supports larger text and reduced motion. Tap the red question mark on Steam sign-in screens to review third-party login risks or switch to local codes. Sign-in, risk information, local codes and transfer confirmation share one dialog. Returning from the risk information keeps your entries. Generate a QR code on request and tap it to cancel that sign-in attempt. Monica blocks duplicate submissions and stops replaying failed sign-in and verification requests. Before adding or transferring an authenticator, Monica shows the SteamID and explains how a transfer affects old codes and trading, then asks for confirmation.
- [#215](https://github.com/Monica-Pass/Monica/issues/215) Updated Steam Market to load active listings and additional pages after Steam retired the old endpoint (HTTP 404). Expired sessions and failed requests now show an error instead of an empty list. The Market tab also stops showing a missing session when only trade confirmation is unavailable.
- [#214](https://github.com/Monica-Pass/Monica/issues/214) Fixed incorrect Steam Guard codes in Bitwarden after syncing from Monica. Standalone authenticators and logins now use Bitwarden’s `steam://` format. To update an affected entry, edit and save it in Monica, then sync again.
- Fixed a save error that asked you to unlock the vault again when updating an existing Bitwarden password through authenticated autofill after an app process restart.
- Added support for [LibreCaBLE](https://github.com/GN998/LibreCaBLE). On phones without Google Mobile Services (GMS), you can use it to scan a QR code on your computer and sign in with a passkey stored in Monica. LibreCaBLE is an independent third-party open-source project. It is neither affiliated with nor endorsed by MonicaPass. The project has not undergone a security audit. You decide whether to use it.
- [#213](https://github.com/Monica-Pass/Monica/issues/213) Fixed plain and password-protected Bitwarden JSON exports failing when synced logins included autofill-on-page-load or HTTP authentication settings. The export omits these preferences to match the Bitwarden JSON format. The source vault retains them.
- Security analysis now counts matching copies of a login across vaults once when checking for duplicate passwords and URLs. It still flags password reuse by other accounts.
- Store multiple keys in one API Key entry with a shared website, endpoint and notes. Each key is hidden by default and can be revealed, copied, edited or removed individually.
- Review Bitwarden conflicts in the sync queue or sync issues. Compare each item and choose to keep the local version, use the server version, or decide later. Sync results now count conflicts, failures and completed updates separately.
- You can now select a KeePass database already unlocked in the main Monica app as the export source or the second database for comparison without unlocking it again. This works even after the database leaves the memory cache. Locking it ends that access.
- Fixed a vault issue where only one passkey appeared when several belonged to the same account in the same folder. You can now open and select each passkey separately, even when their notes are identical or blank.
- Identity checks now share a consistent password field, biometric option and error feedback. Verification, deletion, Bitwarden account management and Send access dialogs now follow the global screenshot setting. Bitwarden login approvals show the account separately and label the field “Monica master password”.
- Sped up permanent deletion, emptying Trash and automatic cleanup. The list refreshes once per batch, and failed items stay in Trash for retry.
- Monica Plus now uses the same Support the Author page for QR codes, custom donations and online platforms. The activation button appears below the platforms only when you open the page from Plus.
- Redesigned attachment previews. Short notes fit their contents, long text wraps, and PDFs have a page navigator. Open and Save now sit below the preview, leaving more room for the filename.
- When moving or copying items, the database list now expands and collapses just as it does when creating an item. The arrow rotates with the list while the search field and confirmation button stay in place.
- Bitwarden and Steam login reviews now follow the global screenshot setting. In the foreground, Bitwarden checks unlocked accounts for missed requests according to sync and network preferences. Steam checks accounts separately so requests for non-default accounts appear in their details. Pending requests remain available in Accounts & Sync after dismissal.
- Fixed Bitwarden reporting success for merged or skipped sync requests. Leaving a page no longer counts a cancelled wait as a sync failure. An interrupted vault download is retried once without resubmitting changes from that sync.
- Password searches reuse data within the current scope. Custom field edits refresh results, % and _ match literally, and protected fields are searched by title only. MDBX project search and autofill read less unrelated data.
- [#212](https://github.com/Monica-Pass/Monica/issues/212): After verification, export TOTP secrets, accounts, issuers, algorithms, digits and periods from the selected vault as plaintext CSV. Google Authenticator QR codes are now available for import and export, with up to 10 accounts per code. Scan all pages before choosing accounts to import. Fixed a QR export failure with some legacy secrets. Invalid entries and entries too large for a single code now count as skipped, and the remaining accounts still export.
- Passkeys now negotiate post-quantum ML-DSA-44/65/87 and classical P-384 according to the site's preferences and vault support. Native Bitwarden writes support P-256 and P-384 (ES384), not ML-DSA. New credentials keep a zero signature counter; existing positive counters no longer reset.
- The redesigned Security center checks saved URLs on your device and flags lookalike characters from different scripts in the same domain. Open Suspicious websites to compare the saved domain, its lookalike and its encoded form.
- The new Accounts & sync page shows account status and lets you sync manually. Expand the dynamic pill for an overview or tap it to review an incoming login request. The overview collapses when a Bitwarden or Steam login request opens. Dismissing the request takes you straight back to Settings.
- Swipe right in Settings search to close the search field and results in one gesture.
- Review Bitwarden and Steam login requests in a bottom sheet while Monica is in the foreground. Alerts use Live Updates when available and fall back to standard notifications.
- Redesigned the delete confirmation dialog and adjusted how list items spring back after a swipe.

- Import unencrypted 1Password 1PUX v3 exports as password entries with section labels, protected custom fields, password history, documents and attachments. Missing attachment references stop the import before any entries are written.

- Monica now targets Android 17 (targetSdk 37) and still supports Android 8.0 and later (minSdk 26).
- On Android 14 and later, you can enable in-app predictive back under Settings → Extensions. It is off by default. On supported screens, swipe back to preview the previous page or cancel the gesture to stay where you are. Press Back twice to exit from the home screen as before.
- On Android 17 and later, you can grant local network access when syncing with nearby devices or connecting to WebDAV or Bitwarden servers on your network. Without permission, nearby sync pauses and keeps your paired devices and settings. You can grant access again under Permission Management → Local network.
- If a WebDAV connection test fails or is cancelled, Monica keeps your previous backup address and credentials.
- Bitwarden now recognizes both the original and uploaded one-time password formats when a login creation response is lost. Ambiguous matches keep pending edits without posting a duplicate.
- Notes, authenticators, cards and IDs now verify the destination before queuing the Bitwarden source for trash. Note list copies retain custom fields and their hidden status and count as successful only after saving.
- Bitwarden keeps edits made during the first upload. If a creation response goes missing for an SSH key, note, card, ID or passkey, sync checks the encrypted record and defers resending when it cannot identify a unique match.
- Restored password and KDF management for affected legacy Bitwarden accounts and aligned input validation. An isolated malformed folder or Send no longer blocks new login uploads.
- MDBX retries WebDAV downloads after brief disconnects. Background sync respects server backoff and limits consecutive retries.
- Autofill settings show whether Monica is selected in Android and enabled in the app. Device brands and keyboards no longer trigger compatibility warnings. On HyperOS, a shortcut under System settings opens the existing compatibility page after verification.
- Fixed an issue where selecting an autofill suggestion in a landscape app could rotate the screen repeatedly and prompt for fingerprint verification again.
- Autofill now discards the decoded KeePass cache if authorization expires while reading the database.
- Sign in and sync with Bitwarden v2 accounts. Monica verifies the account security state and public key with ML-DSA-44 and gives each new personal item its own XAES-256-GCM key. New registrations on the US and EU clouds use Argon2id. Existing accounts are not migrated automatically.
- Change the master password or key derivation settings (KDF) for personal Bitwarden v2 accounts. Sign in again to verify the result after a change or a lost connection. Monica never resubmits the change automatically. Move or copy sealed items between vaults when all fields can be preserved. Otherwise, the transfer stops and keeps the original.
- Review Bitwarden login requests in Account security. Check the device, IP address and fingerprint phrase, then approve or deny the login. An active foreground connection can alert you to new requests. Approval requires your Monica master password.
- Optional OTP copying after autofill now supports time-based codes stored directly in native KeePass and MDBX logins. Copies use the sensitive clipboard and respect the clipboard clearing setting.

- The regular Android app adds Google Drive for encrypted backup and restore of Monica local data, and for cloud databases in the KeePass and MDBX managers. Monica requests per-file access; switching Google accounts keeps the previous account’s grant intact.
- Google Drive can remember a backup password on this device for each account. Monica retries once if data changes during capture or a read is interrupted, and checks the uploaded file if the final response is lost.
- Google Drive remembers the selected content and encryption format per account. After saving a backup password, you can enable automatic backups and backups after changes. They run when Monica is unlocked in the foreground and the device is online.
- Faster Google Drive backups skip unrelated attachments when you select only authenticators, keep one portable copy of each attachment in full backups, and use fewer network requests for small uploads.

- Fixed card and ID detail tiles shifting when a field action menu opens.
- In Trash opened from Wallet, Add no longer covers the Back button. Both the button and Android's Back action return to Wallet.
- Quick setup now previews presets and lets you adjust the Dock and note tiles. After importing, choose where new items in ALL are saved if you have more than one database. With only Monica Local, setup skips this step.
- Fresh installs use a folder hierarchy, quick filters, and tiles for notes and authenticator codes. Password cards show linked codes. Upgrades keep the previous layout, including settings you never changed.
- In Database & Backup → Database tools, choose a default database for new items in ALL. By default, Monica remembers the database and folder from the last new item. Creating from a specific database still uses that database.
- Follow-up to [#201](https://github.com/Monica-Pass/Monica/pull/201): KeePass round trips now preserve repeated, reserved-name and hidden login fields. Cross-vault moves check the destination and retain the source when native fields cannot be represented or the source has changed.
- SSH keys can move back out of KeePass, and barcodes keep their type when moved between vaults. Bitwarden notes also retain tags, Markdown formatting and separate notes on a round trip.
- Bitwarden JSON import lists incompatible entries and their reasons. After review, you can import the complete compatible entries. An invalid file or an ambiguous folder definition prevents writes.
- Saving an embedded note with attachments to an MDBX login now checks the attachment contents before linking them. Adding those attachments no longer causes a false edit conflict.
- KeePass cards retain their card face and editor section order. OTP round trips preserve setup links and mOTP and Steam metadata. If another KeePass client changes a Steam secret, Monica no longer reuses the old account’s revocation code or secondary secrets.
- KeePassXC now generates the correct codes for SHA-256 and SHA-512 authenticators written by Monica. Legacy KeePass fields no longer override the selected algorithm with SHA-1.

- Web autofill skips logins that cannot fit and fields with conflicting roles. It still recognizes unlabeled logins and can fill six-part verification codes, four-part card numbers, and split phone numbers from an identity.
- Shortened the labels and descriptions in Password List Customization.
- The system autofill menu now has even spacing on all four sides and smaller corners at the top and bottom. With Icon Cards on, logins linked to the current app can show its icon. Websites and logins with custom icons use a consistent key icon. The strong password dialog shows strength and lets you reveal, regenerate, copy or use a password.
- When choosing a storage location from Add password, the database list now expands and collapses in place. It switches instantly when Reduce animations is on.
- [#208](https://github.com/Monica-Pass/Monica/issues/208) LAN sync now tries a verified identical copy in the same vault when an attachment cannot be read. If none is available, sync details show the file name and automatic retries slow down. You can still retry manually.
- [#206](https://github.com/Monica-Pass/Monica/issues/206): Passkey creation can be retried or cancelled after dismissing password verification. Recreating the screen during a verified save cancels that request. Registration now respects the site’s list of excluded credentials.
- Fixed a recurring crash on the Passwords page when a saved KeePass folder selection was missing or ambiguous. Folder shortcuts now keep the folder ID. If an old selection cannot be resolved, you can return to that database and select a folder again without clearing any data.
- Password details now list each website separately and open only the one you tap. Imported lists with line breaks are supported, and commas inside URL paths and queries are preserved.
- Card and document details highlight the card or ID number and show an expiry badge beside the date. The card face and bottom-right action bar keep their familiar layout. Security Analysis lists expired wallet items and those due within 30 days; tap a result to open its details. Cards remain valid through the last day of their expiry month. Missing, perpetual or unrecognized dates do not trigger a warning.
- MDBX WebDAV sync lets slow vault and attachment transfers finish beyond the 15-second connection-check deadline. Existing folders no longer need a check for every parent. A brief disconnect before upload rechecks the target; interrupted downloads keep the last complete file.
- Fixed missing MDBX edits after two copies diverged. Android now uploads the local history created during a conflict or merge so another copy can open later edits without discarding the original conflict.
- [#204](https://github.com/Monica-Pass/Monica/issues/204): Fixed a Bitwarden sync failure on older Android versions when a password history timestamp used a numeric offset such as `+00:00`. The login now syncs and editing it preserves the original history.
- Improved partial Bitwarden sync: when a record can be identified but not read, other items still download and Monica keeps the last copy and lists the failure. An omitted folder list no longer clears folders, and an unreadable deletion cannot erase pending edits. Empty-vault protection also covers archived logins and secure notes. Equivalent timestamps no longer block uploads.
- Fixed cleanup of large vaults on older Android versions. Sync can now keep or remove over a thousand records or folders, and clearing the Send cache can remove acknowledged entries even when over a thousand unreadable shares must be kept.
- Opening autofill from an Edge web form now shows the current domain and suggests matching logins, or tells you when the website address is unavailable. In compatibility mode, recognized registration and reset forms leave new passwords unfilled when selecting a saved login.
- Fixed an issue where KeePass logins appeared in Monica’s suggestions but were missing from the Android autofill menu. Matching logins from open KDBX vaults now appear alongside local accounts. Locked vaults stay hidden, and selecting a login still follows your autofill verification setting.
- On Android 9 and later, typing part of a phone number or username no longer filters the Monica autofill picker out of the suggestions. Individual logins still follow the usual matching rules.
- WebAuthn PRF for new passkeys is off by default. Enable it in Autofill & passkey settings for sites that request PRF with local, KeePass or MDBX vaults. Existing passkeys are unchanged. PRF passkeys are marked as incompatible with Bitwarden; moves and copies that cannot preserve PRF are blocked. Android transfers to other password managers skip PRF passkeys if the receiver has no verified support, keeping the originals.
