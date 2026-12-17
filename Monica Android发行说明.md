# Monica Android · 未发布 / Unreleased

## 中文

- 在「设置 → Dock 与 FAB」中可预览底部导航、长按拖动页面排序，并为每个页面配置主按钮侧边和上方的两个快捷入口。拖动时，展开的配置会平滑收起。通行密钥也可以单独放进 Dock。
- 有顶部搜索框的页面可添加「搜索」小 FAB。点放大镜展开顶部搜索，再点叉号清空关键词并收起搜索框。

## English

- Open Settings → Dock & FAB to preview the bottom bar, press and hold to reorder pages, and choose shortcuts beside and above each page’s main button. The editor collapses smoothly as you drag. You can also add Passkeys directly to the Dock.
- On pages with a search bar, add the Search shortcut. Tap the magnifying glass to open search at the top, then tap the X to clear your query and close the bar.

> [!IMPORTANT]
> **1.0.335（追加版本） · 装过首版或不确定下载了哪个版本，请从本页重新下载并覆盖安装。**
>
> 首版向 Bitwarden 报告的客户端版本过低，导致部分新注册账号登录时提示「未能完成账号操作」。追加版已修复这个问题。今后若服务器要求更高版本，Monica 会提示更新后重试。
>
> **请认准本页文件名以 `-02.APK` 结尾的安装包。** 首版和追加版在应用内及系统中都显示 `1.0.335-26121712-01`，检查更新也可能显示已是最新版。请选择对应架构直接覆盖安装，无需卸载。已经安装本页 `-02.APK` 的用户无需重复更新。
>
> **Additional build · If you installed the first 1.0.335 build or are unsure which one you have, download the APK again from this page and install it over your existing app.**
>
> The first build reported an outdated client version to Bitwarden, blocking sign-in for some newly registered accounts. This build fixes sign-in and prompts you to update if the server requires a newer client in the future.
>
> **Look for a filename ending in `-02.APK`.** Both builds display `1.0.335-26121712-01` in Monica and Android, and the update checker may say you’re up to date. Choose the APK for your device. If you already installed the `-02.APK` file from this page, you’re up to date.

# Monica Android 1.0.335 · Ononoki Yotsugi

发布日期 / Released: 2026-12-17

## 中文

### 账号与登录审批

- 新增「**账号与同步**」页面，可查看账号状态和手动同步。展开动态胶囊可查看概览，点按登录请求会收起概览，关闭请求后直接回到设置页。
- Monica 在前台时，Bitwarden 和 Steam 登录请求会在底部实时弹出。提醒优先使用实况通知，不可用时改用普通通知。关闭弹窗后仍可从「账号与同步」处理。
- Bitwarden 在前台会按自动同步和网络设置补查已解锁账号的请求。在「账号安全 → 登录请求」可核对单独显示的账号、设备、IP 和指纹短语。批准登录需输入「Monica 主密码」，也可直接拒绝。Steam 也会逐个账号检查，非默认账号的详情页能看到对应请求。
- 身份验证弹窗统一了密码输入、生物识别入口和错误提示。验证、登录审批、删除确认、Bitwarden 账号管理和 Send 接收弹窗均遵循全局防截屏设置。

### Bitwarden 同步与冲突处理

- 在「**同步队列**」或「**同步问题**」中逐项比较冲突，可保留本机版本、使用服务器版本或稍后处理。点按问题卡片或比较页标题可打开对应项目，也可直接编辑。比较记录无法读取时，可在原处重新同步。
- 修复个人库中选择版本后仍反复冲突、同一项目删除一条凭据后仍报冲突的问题。比较时会识别自定义图标，队列只列出仍需处理的冲突。同步结果分别统计冲突、失败和已完成的更新。
- 支持登录和同步新版 Bitwarden 账号。Monica 用 ML-DSA-44 验证账号安全状态和公钥，为个人库每个新条目分配独立的 XAES-256-GCM 密钥。美区和欧区官方服务新注册账号使用 Argon2id，已有账号保留原设置。
- 新版个人账号可修改主密码和密钥派生设置（KDF），部分旧账号无法修改这两项设置的问题也已修复，输入校验规则现已统一。提交后可重新登录核对结果，断线时不会自动重复提交。
- 首次上传期间的编辑会保留。创建回执丢失时，登录条目会核对不同格式的验证码，SSH 密钥、笔记、卡证和通行密钥等会核对密文。无法唯一匹配时保留本机修改，暂缓重发。
- 合并或跳过的同步请求不会误报成功，离开页面取消等待也不会记作失败。全库下载中断后只重试一次下载，避免重复提交本轮修改。
- 能定位到单条异常时，其他项目继续下载，读不出的项目保留上次内容并列入失败详情。异常文件夹或 Send 也不会阻断正常登录条目上传。
- 服务器未返回文件夹列表时保留原文件夹，无法读全的删除记录也不会覆盖待上传修改。空库保护现已覆盖归档登录和安全笔记。
- 修复密码历史时间带 `+00:00` 等时区偏移时部分 Android 设备漏同步整条登录记录的问题。编辑后保留原历史，同一时刻的不同写法也不会阻止上传。 [#204](https://github.com/Monica-Pass/Monica/issues/204)
- 旧版 Android 同步上千条记录或文件夹时可完成清理。手动清理 Send 缓存只移除已同步且可读取的旧分享，即使有上千条不可读的分享也能完成。

### Steam 登录、令牌与市场

- 「**添加 Steam 账号**」分为本地导入（maFile、密钥）和在线登录（密码、二维码）两组，支持大字号和减少动画。点右上角红色问号可了解第三方登录风险，或直接选用本地验证码。风险说明、本地验证码和迁移确认都在登录卡片内打开，返回时保留输入。
- 二维码按需生成，点按已展开的二维码可取消登录。登录和验证码提交期间会拦截重复操作，失败后停止自动重试。添加或迁移验证器前，请核对 SteamID、旧令牌失效及交易限制提示，再确认继续。
- 独立验证器和登录条目均使用 Bitwarden 的 `steam://` 格式。若同步后 Steam Guard 验证码有误，请在更新后重新编辑并保存该条目，再同步一次。 [#214](https://github.com/Monica-Pass/Monica/issues/214)
- 市场页适配新版挂单和分页，修复旧接口返回 404 时在售物品无法加载的问题。会话失效或加载失败时会显示错误，缺少交易确认权限也不会再误报会话缺失。 [#215](https://github.com/Monica-Pass/Monica/issues/215)

### 通行密钥

- 新增对 [LibreCaBLE](https://github.com/GN998/LibreCaBLE) 的支持。没有 Google 移动服务（GMS）的手机也可以通过它扫描电脑上的二维码，用 Monica 保存的通行密钥登录。LibreCaBLE 是独立的第三方开源项目，与 MonicaPass 无隶属关系，也未获 MonicaPass 背书。该项目未经安全审计，请自行决定是否使用。
- 同一账号在同一文件夹中的多把通行密钥可分别查看和选择，即使备注相同或都为空。
- 创建通行密钥时，关闭主密码验证弹窗后可重试或取消。页面重建会取消已验证的保存请求，网站明确排除的已有密钥也不会重复创建。 [#206](https://github.com/Monica-Pass/Monica/issues/206)
- 按网站偏好和目标库支持情况选择算法，新增后量子 ML-DSA-44/65/87 和 P-384。Bitwarden 原生写入支持 P-256 和 P-384（ES384），不支持 ML-DSA。新凭据的签名计数保持为零，已有正数计数继续保留。
- 「设置 → 自动填充与通行密钥」可为新密钥开启 **WebAuthn PRF**，默认关闭。仅在网站请求且保存到本地、KeePass 或 MDBX 时生效，已有密钥不受影响。含 PRF 的密钥会标明无法迁入 Bitwarden，不能保留 PRF 时会阻止移动或复制。通过 Android 向其他密码管理器发送凭据时，会跳过未验证可保留 PRF 的通行密钥，并保留原件。

### 自动填充

- 已解锁 KeePass 库中的匹配账号会和本地账号一起出现在系统菜单中，锁定库保持隐藏。选择后按设置验证身份，读取中授权失效时会丢弃本次解码缓存。
- 开启自动填充的验证码自动复制后，原生 KeePass、MDBX 登录也可复制内置的动态验证码。自动复制使用敏感剪贴板，并遵循剪贴板清理设置。
- 网页可识别缺少标注的登录框，跳过容不下完整密码或标注冲突的栏位。Edge 会显示域名并推荐本站账号，无法识别时给出提示。兼容模式识别到注册或重置页面后，会留空新密码框。
- 支持分为六格的验证码、四格的卡号，以及从证件分开填写电话区号和号码。新密码框可查看强度、显示、重新生成、复制或使用推荐密码。
- 系统菜单统一留白并调整首尾圆角。开启「网站图标」后，绑定当前应用且未自定义图标的账号可显示应用图标，其余使用钥匙图标。Android 9 起，输入部分手机号或账号仍可打开「Monica 自动填充」，具体账号按原规则匹配。
- 修复横屏选账号时反复旋转屏幕、重复要求指纹验证的问题。应用进程重启后，通过自动填充验证并更新同一 Bitwarden 库的已有密码，也无需再次解锁。
- 设置页根据系统选择和应用内开关显示启用状态，移除了按品牌或输入法推测的提示。HyperOS 用户可在「系统设置」分组验证身份后直达兼容设置。

### 数据库与跨库操作

- 接入 **MDBX3** 分模块引擎，新库采用 MDBX-3 格式。升级已登记的旧版原生库前会保存本机恢复副本。恢复 MDBX2 完整备份时，先验证原始清单，再升级独立副本。Power 模式保存新密码前会检查写入权限。 [MDBX PR #6](https://github.com/Monica-Pass/Mdbx/pull/6)
- 两份 MDBX 副本分别编辑后，冲突和合并历史会随本机修改同步，另一份副本可打开后续记录并查看原冲突。登录条目嵌入笔记前会核对附件内容，添加附件也不会再误报编辑冲突。
- 导出或选择第二个比较库时，已在 Monica 解锁的 KeePass 库即使移出缓存也可直接使用，锁定后需重新验证。快捷文件夹按唯一标识打开，旧路径缺失或有重名时可回到库里重选，避免「密码」页反复闪退。
- 跨库移动或复制登录条目时，KeePass 可往返保留重名、保留名和隐藏的自定义字段。移动前会核对目标库，原生字段无法完整保存或来源已变更时保留原记录。新版 Bitwarden 加密条目也可跨库移动或复制，字段无法完整保留时停止。 [#201](https://github.com/Monica-Pass/Monica/pull/201)
- 跨库移动笔记、验证器和卡证时，先保存并核对目标，再将 Bitwarden 来源加入回收站队列。复制笔记保留自定义字段和隐藏状态，写入后才计入成功。笔记经 Bitwarden 往返可保留标签、Markdown 和独立备注。
- 修复 SSH 密钥从 KeePass 移回时类型未知、条码移库后变成密码的问题。银行卡经 KeePass 往返保留卡面和编辑区顺序。
- KeePass 往返保留验证码设置链接及 mOTP、Steam 附加参数。其他客户端更换 Steam 密钥后，Monica 不再沿用旧账号的撤销码等秘密。KeePassXC 也能正确识别 Monica 写入的 SHA-256 和 SHA-512 验证码，避免按 SHA-1 生成。

### 备份与局域网同步

- 新增 **Google 云端硬盘**，可加密备份和恢复 Monica 本地数据，也可在 KeePass 和 MDBX 管理页连接云端数据库。仅申请应用文件访问权限，切换账号时保留原账号授权。
- Google 云端硬盘按账号记住备份范围和加密格式。在本机保存该账号的备份密码后，可开启自动备份或变更后备份，联网且 Monica 在前台解锁时执行。
- 仅备份验证器到云端硬盘时会跳过其他条目的附件，全量备份为每个附件保留一份可跨设备恢复的副本，小文件上传减少网络请求。打包期间数据变化或读取短暂断线时重试一次，上传回执丢失时核对云端文件。
- MDBX 通过 WebDAV 同步时，慢速传输可超过 15 秒连接检查时限，已有目录免去逐层检查。短暂断线后会重试下载或在上传前复核目标。后台重试次数有限，并遵循服务器限流时间。
- 取消或中断 MDBX 下载会保留上次完整文件。测试 WebDAV 连接失败或取消时，原备份地址和凭据也会保留。
- 局域网同步读不到附件时，会尝试同库中校验通过的相同副本。若无可用副本，详情会列出文件名并延后自动重试，也可手动重试。 [#208](https://github.com/Monica-Pass/Monica/issues/208)
- Android 17 起，附近同步及连接局域网内的 WebDAV、Bitwarden 服务器时可按需授权。未授权时附近同步暂停，保留已配对设备和设置。可在「权限管理 → 局域网」重新授权。

### 导入与导出

- 支持导入和导出 **Google 验证器二维码**，每张最多 10 个账号。可分批扫描，收齐后勾选导入。导出兼容更多旧密钥，格式无效或单张装不下的记录计入跳过数量，其余照常导出。 [#212](https://github.com/Monica-Pass/Monica/issues/212)
- 验证身份后，可将所选库的 TOTP 密钥、账号、发行方、算法、位数和周期批量导出为**明文 CSV**。
- 支持导入 1Password 的未加密 **1PUX v3** 文件。各类项目以密码条目保存，保留分组自定义字段、隐藏状态、历史密码、文档和附件。缺少引用的附件时，导入会在写入前停止。
- Bitwarden JSON 导入现在会列出不兼容的条目和原因。确认后只导入完整、兼容的条目。文件损坏或文件夹归属不明确时不会写入。
- Bitwarden 明文和密码加密 JSON 导出会按标准格式省略页面加载自动填充和 HTTP 身份验证开关，避免整批导出失败。原库保留这两项设置。 [#213](https://github.com/Monica-Pass/Monica/issues/213)

### 密码、卡包与安全分析

- 同一条 **API Key** 凭据可以添加多把密钥，共用网站、接口地址和备注。每把密钥默认隐藏，可单独查看、复制、编辑或移除。
- 密码详情现在逐条列出网址，点哪一条就打开哪一条。兼容导入时用换行分隔的网址，并保留单个网址路径和查询参数中的逗号。
- 密码搜索复用当前范围的数据，修改自定义字段后自动刷新。`%` 和 `_` 按字面匹配，受保护字段只搜标题。MDBX 项目搜索和自动填充减少了无关读取。
- 新版「安全中心」在本机检查已保存的网址，标出域名中混用不同文字的易混字符。打开「**可疑网址**」，可对照已保存的域名、外观相似的写法和编码域名。
- 检查重复密码和重复网址时，同一登录凭据在本地库、Bitwarden 等库中可识别的副本只计一次。其他账号复用密码仍会提示。
- 银行卡和证件详情突出显示号码和有效期状态，保留顶部卡面和右下角操作栏。打开字段菜单时卡片位置和间距保持稳定。
- 「**安全分析 → 银行卡与证件有效期**」分别列出已到期和 30 天内到期的项目，点按可查看详情。银行卡有效至月末，未填、长期有效或无法识别的日期不会误报。
- 回收站多选永久删除、清空和过期清理更快，每批只刷新一次，失败项留在原处可重试。从卡包进入时，「新建」不再遮挡返回按钮，点按或使用系统返回均可回到卡包。

### 界面、设置与 Android 兼容性

- 快速初始化采用新分页和动效，可预览预设、调整底栏和笔记布局。新安装默认启用分层文件夹和密码快捷筛选，验证器和笔记使用磁贴，密码卡片显示绑定验证码。升级会保留原布局，包括从未调整过的选项。
- 在「**数据库与备份 → 数据库工具**」可为 ALL 视图固定新建位置。快速初始化导入后有多个库时也可选择，只有本地库时跳过。默认沿用上次新建的库和文件夹，在指定库内则使用当前库。
- 添加密码、移动或复制条目时，存储位置列表在原位平滑展开和收起，箭头同步旋转，搜索框和确认按钮保持原位。开启「减少动画」后直接切换。
- 重新设计附件预览窗口。短文本按内容调整高度，长文本自动换行，PDF 可用底部页码控件翻页。打开和保存按钮移至下方，为文件名留出空间。
- Monica Plus 与「**支持作者**」共用二维码、自由打赏和线上支持平台。仅从 Plus 进入时，页面底部显示激活按钮。
- 设置搜索可右滑收起输入框和结果。「密码列表自定义」精简了开关说明，路径和返回设置只显示标题。更新了删除确认弹窗和列表侧滑回弹动效。
- 适配 Android 17（targetSdk 37），最低支持 Android 8.0（minSdk 26）。

## English

### Accounts and login requests

- The new **Accounts & Sync** page shows account status and lets you sync manually. Expand the dynamic pill for an overview. Tapping a login request collapses the overview, and dismissing the request takes you back to Settings.
- Bitwarden and Steam requests open in a bottom sheet while Monica is in the foreground. Alerts use Live Updates when available and standard notifications otherwise. Dismissed requests remain in Accounts & Sync.
- In the foreground, Bitwarden checks unlocked accounts for missed requests according to sync and network settings. Under Account security → Login requests, check the account, device, IP address and fingerprint phrase. The account appears separately from the password field. Deny the request or enter your Monica master password to approve it. Steam checks each account so requests also appear in non-default accounts.
- Identity checks share a consistent password field, biometric option and error feedback. Verification, login approval, deletion, Bitwarden account management and Send access dialogs follow the global screenshot setting.

### Bitwarden sync and conflict resolution

- Compare conflicts in the **sync queue** or **sync issues**. Keep the local version, use the server version, or decide later. Tap the issue card or comparison title to open the matching item, or choose **Edit**. If the comparison cannot be read, you can sync again from the same screen.
- Fixed recurring conflicts after choosing a version in a personal vault or deleting one credential from a multi-credential item. Comparisons now recognize custom icons. The queue shows only conflicts that still need a decision. Sync results count conflicts, failures and completed updates separately.
- Sign in and sync with Bitwarden v2 accounts. Monica verifies account security status and public keys with ML-DSA-44 and assigns each new personal item its own XAES-256-GCM key. New US and EU cloud accounts use Argon2id. Existing accounts keep their settings.
- Change the master password or key derivation settings (KDF) on personal v2 accounts. This also works again on affected legacy accounts, with consistent input checks. Sign in again to verify the result. Monica never resubmits the change automatically after a disconnect.
- Edits made during the first upload are kept. If the creation response is lost, Monica checks equivalent code formats for logins and encrypted records for SSH keys, notes, cards, IDs and passkeys. If the match is ambiguous, it keeps local edits and defers resending.
- Merged or skipped requests no longer count as successful syncs, and leaving a page while waiting no longer counts as a failure. An interrupted vault download retries once without resubmitting changes.
- When Monica can isolate an unreadable item, it keeps the last copy, lists the failure and continues downloading other items. An isolated malformed folder or Send no longer blocks login uploads.
- Monica keeps existing folders if the server omits the folder list and preserves pending edits if a deletion is unreadable. Empty-vault protection now covers archived logins and secure notes.
- Password history timestamps with offsets such as `+00:00` no longer cause Android devices to skip logins. Editing preserves the history, and equivalent timestamps no longer block uploads. [#204](https://github.com/Monica-Pass/Monica/issues/204)
- Older Android devices can now finish sync cleanup for thousands of records or folders. Clearing the Send cache removes only readable, synced old shares, even when thousands of unreadable shares must be kept.

### Steam sign-in, Steam Guard and Market

- The **Add Steam account** screen groups local imports (maFile or key) and online sign-in (password or QR code). It supports large text and reduced motion. Tap the red question mark to review third-party sign-in risks or use local codes. Risk details, local codes and transfer confirmation open in the same card and preserve your sign-in entries.
- Generate a QR code on demand and tap it to cancel sign-in. Monica blocks duplicate sign-in and verification submissions and stops retrying after failure. Before adding or transferring an authenticator, review the SteamID, the effect on old codes and any trading restrictions, then confirm.
- Standalone authenticators and logins now use Bitwarden’s `steam://` format. If Steam Guard codes were incorrect after sync, edit and save the affected entry after updating Monica, then sync again. [#214](https://github.com/Monica-Pass/Monica/issues/214)
- Steam Market uses the new listings and pagination API after the old endpoint began returning 404. Expired sessions and loading failures show errors. Missing trade confirmation permissions no longer trigger a missing-session warning. [#215](https://github.com/Monica-Pass/Monica/issues/215)

### Passkeys

- Added support for [LibreCaBLE](https://github.com/GN998/LibreCaBLE). On phones without Google Mobile Services (GMS), you can use it to scan a QR code on your computer and sign in with a passkey stored in Monica. LibreCaBLE is an independent third-party open-source project. It is neither affiliated with nor endorsed by MonicaPass. The project has not undergone a security audit. You decide whether to use it.
- You can view and select each passkey for the same account in one folder, even when their notes match or are blank.
- Retry or cancel passkey creation after dismissing master password verification. Recreating the screen cancels a verified save request. Registration respects the site’s list of excluded credentials. [#206](https://github.com/Monica-Pass/Monica/issues/206)
- Algorithm selection follows site preferences and vault support, now including post-quantum ML-DSA-44/65/87 and P-384. Native Bitwarden writes support P-256 and P-384 (ES384). ML-DSA is unavailable for these writes. New credentials keep a zero signature counter and existing positive counters are preserved.
- Enable **WebAuthn PRF** for new passkeys under Settings → Autofill & passkeys. It is off by default and applies only when requested by a site for local, KeePass or MDBX storage. Existing passkeys are unaffected. PRF passkeys are marked as incompatible with Bitwarden. Moves and copies that would lose PRF are blocked. Android transfers to other password managers skip PRF passkeys if the receiver has no verified support, keeping the originals.

### Autofill

- Matching logins from unlocked KeePass vaults now appear alongside local accounts in the Android menu. Locked vaults stay hidden. Selection follows your verification settings, and Monica discards the decoded cache if access expires during a read.
- Optional OTP copying after autofill now supports time-based codes stored directly in native KeePass and MDBX logins. Copies use the sensitive clipboard and respect the clipboard clearing setting.
- Web autofill recognizes unlabeled logins and skips fields with conflicting roles or too little room for the password. In Edge, Monica shows the domain and matching logins or alerts you if the site is unknown. Compatibility mode leaves new password fields empty on recognized sign-up and reset pages.
- Fill six-part verification codes, four-part card numbers and separate phone prefixes and numbers from an identity. In new password fields, check the suggested password’s strength, reveal it, regenerate it, copy it or use it.
- The Android menu has even spacing and adjusted corners. With Icon Cards enabled, logins linked to the current app without a custom icon can show its icon. Others use a key. On Android 9 and later, typing part of a phone number or username keeps the Monica picker available with the usual account matching rules.
- Selecting a login in landscape no longer causes repeated rotation and fingerprint prompts. After an app process restart, an authenticated update to an existing password in the same Bitwarden vault no longer asks for another unlock.
- Autofill status reflects the Android selection and in-app switch. Monica removed warnings based on device brand or keyboard. HyperOS users can open compatibility settings from System settings after verification.

### Databases and transfers

- The modular **MDBX3** engine creates new vaults in MDBX-3 format. Monica saves a local recovery copy before upgrading a registered legacy native vault. Restoring a full MDBX2 backup verifies the original manifest before upgrading a separate copy. Power mode checks write access before saving a new password. [MDBX PR #6](https://github.com/Monica-Pass/Mdbx/pull/6)
- After edits to two MDBX copies, local conflict and merge history syncs so the other copy can open later edits and review the original conflict. Embedding a note in a login verifies attachment contents before linking. Adding attachments no longer causes a false conflict.
- An unlocked KeePass database remains available for export or as the second database in a comparison even after cache eviction. Locking ends access. Folder shortcuts use IDs. If an old path is missing or ambiguous, reopen the database and select a folder again without crashes or data resets.
- KeePass transfers preserve duplicate, reserved-name and hidden custom fields on logins. Moves check the destination and keep the source if native fields cannot be preserved or the source has changed. Moving or copying sealed Bitwarden items also stops if any field would be lost. [#201](https://github.com/Monica-Pass/Monica/pull/201)
- Moves of notes, authenticators, cards and IDs verify the saved destination before queuing the Bitwarden original for Trash. Note copies retain custom fields and hidden status and count as successful only after saving. Bitwarden round trips preserve tags, Markdown and separate notes.
- SSH keys moved back from KeePass and barcodes moved between vaults keep their types. KeePass round trips preserve card faces and editor section order.
- KeePass preserves OTP setup links and mOTP and Steam parameters. When another client changes a Steam secret, Monica stops reusing the previous account’s revocation code and secondary secrets. KeePassXC now uses SHA-256 or SHA-512 as saved by Monica instead of falling back to SHA-1.

### Backups and local network sync

- Use **Google Drive** for encrypted backup and restore of Monica local data or connect cloud databases from the KeePass and MDBX managers. Monica requests per-file access and keeps previous grants when you switch accounts.
- Google Drive remembers backup scope and encryption format per account. Save the account’s backup password on this device to enable automatic backups or backups after changes. They run while online with Monica unlocked in the foreground.
- Authenticator-only backups to Google Drive skip unrelated attachments. Full backups keep one portable copy per attachment, and small uploads need fewer requests. Monica retries once if data changes during capture or a read is interrupted, and checks the cloud file if the upload response is lost.
- MDBX transfers over WebDAV can run beyond the 15-second connection check and skip repeated parent folder checks. Brief disconnects trigger a download retry or a target check before upload. Background retries are bounded and respect server backoff.
- Cancelled or interrupted MDBX downloads keep the last complete file. Failed or cancelled WebDAV connection tests preserve the backup address and credentials.
- If LAN sync cannot read an attachment, it tries a verified identical copy in the same vault. If none is available, sync details show the filename and automatic retries slow down. You can still retry manually. [#208](https://github.com/Monica-Pass/Monica/issues/208)
- On Android 17 and later, grant local network access for nearby sync and local WebDAV or Bitwarden servers. Without access, nearby sync pauses and keeps paired devices and settings. Restore access under Permission Management → Local network.

### Import and export

- Import and export **Google Authenticator QR codes** with up to 10 accounts each. Scan all pages in batches before selecting accounts to import. Export supports more legacy secrets and counts invalid or oversized entries as skipped while exporting the rest. [#212](https://github.com/Monica-Pass/Monica/issues/212)
- After verification, export TOTP secrets, accounts, issuers, algorithms, digits and periods from the selected vault as **plaintext CSV**.
- Import unencrypted 1Password **1PUX v3** exports as password entries with section labels, protected custom fields, password history, documents and attachments. Missing attachment references stop the import before any entries are written.
- Bitwarden JSON import lists incompatible entries and their reasons. After review, you can import the complete compatible entries. An invalid file or an ambiguous folder definition prevents writes.
- Plain and password-protected Bitwarden JSON exports now omit autofill-on-page-load and HTTP authentication preferences to match the standard format and avoid batch failures. Both settings remain in the source vault. [#213](https://github.com/Monica-Pass/Monica/issues/213)

### Passwords, Wallet and security analysis

- Store multiple keys in one **API Key** entry with a shared website, endpoint and notes. Each key is hidden by default and can be revealed, copied, edited or removed individually.
- Password details now list each website separately and open only the one you tap. Imported lists with line breaks are supported, and commas inside URL paths and queries are preserved.
- Password searches reuse data within the current scope and refresh after custom field edits. `%` and `_` match literally. Protected fields are searched by title only. MDBX search and autofill read less unrelated data.
- The redesigned Security center checks saved URLs on your device and flags lookalike characters from different scripts in the same domain. Open **Suspicious websites** to compare the saved domain, its lookalike and its encoded form.
- Duplicate password and URL checks count recognized copies of a login across vaults only once. Password reuse by other accounts is still flagged.
- Card and ID details highlight the number and expiry status while keeping the card face at the top and actions at the bottom right. Opening a field menu no longer shifts the layout.
- Under **Security Analysis → Card and ID expiry**, tap an expired item or one due within 30 days to open it. Cards remain valid through the end of the month. Missing, perpetual or unrecognized dates do not trigger warnings.
- Bulk deletion, emptying Trash and expiry cleanup are faster. The list refreshes once per batch and failed items stay available for retry. From Wallet, Add no longer covers Back, and both the button and Android’s Back action return to Wallet.

### Interface, settings and Android compatibility

- Quick setup adds new pages and animations to preview presets and adjust the Dock and note layout. Fresh installs use hierarchical folders, password filters, tiles for authenticators and notes, and linked codes on password cards. Upgrades keep your layout, including settings you never changed.
- Choose a default database for new items in ALL under **Database & Backup → Database tools** or during quick setup if multiple databases are available after import. Setup skips this step with only Monica Local. By default, ALL remembers the last database and folder. Creating within a database uses that database.
- When adding a password, moving or copying items, the database list expands in place with a rotating arrow. Search and confirmation controls stay put. With Reduce animations enabled, the list changes instantly.
- Redesigned attachment previews. Short notes fit their contents, long text wraps, and PDFs have a page navigator. Open and Save now sit below the preview, leaving more room for the filename.
- Monica Plus now uses the same **Support the Author** page for QR codes, custom donations and online platforms. The activation button appears below the platforms only when you open the page from Plus.
- Swipe right to close Settings search and its results. Password List Customization uses shorter labels and descriptions, with titles only for path and back settings. The delete dialog and swipe return animation have been updated.
- Monica targets Android 17 (targetSdk 37) and supports Android 8.0 and later (minSdk 26).
