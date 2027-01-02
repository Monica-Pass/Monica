# Monica Android 1.0.336 · Ononoki Yotsugi

状态 / Status: 未发布 / Unreleased

## 中文

- 修复设置搜索中 Google Drive 和文件夹备份的自动备份、变更备份选项共用标识的问题。
- WebRTC 同步可以选择全量备份、KeePass 或 MDBX 已保存的 HTTPS WebDAV 连接，也可以手动填写。选择现有连接时只保存引用，新建连接时读取当前登录信息。
- 自动填充、通行密钥和输入法解锁等页面统一采用透明系统栏。自动填充选择器会避开系统栏、屏幕缺口和软键盘。 [#245](https://github.com/Monica-Pass/Monica/pull/245)

- 导入后可展开查看密码、验证器、笔记、通行密钥、字段和附件等可用计数。区分写入、跳过、失败、警告及待同步状态；无法核实的数量不当作写入成功。
- 自动填充可在匹配账号的详情中指定首选，按当前应用或网站参考最近填写和使用频次排序。只调整符合现有匹配条件的候选。
- 安全中心新增通行密钥兼容性概览，可查看算法分布、PRF、各来源迁移限制及重新注册建议。
- 设置主密码后，单目标本地密码（含多账号和自定义字段）、单目标笔记及 MDBX 原生 API Token 支持本机加密文字草稿。24 小时内可重新验证后恢复，原记录变化时提示冲突；附件和验证码请另行核对。

### 备份与数据保护

- 构建 Android 原生库时将开发机绝对路径替换为通用路径，避免在安装包中包含开发者的本机用户名。

- **旧备份损坏时保留本机数据。** 旧版 ZIP 中的密码、安全笔记、验证器、银行卡或证件 CSV 有记录无法读取，或密码 JSON 与 CSV 内容不一致时，Monica 会在替换文件、设置和本地数据前停止。合并可恢复可读记录，并在报告中列出失败项。旧密码 CSV 也能正确读取引号外的空格，保留受保护的自定义字段和原有备注。
- **验证器和附件备份更完整。** 补齐验证器自定义图标和回收站图片，修正归档时间并减少重复恢复产生的副本。接收旧局域网同步包时，如果验证器字段无法解密，会保留原记录。已无法读取的旧记录需从原设备或有效备份恢复。
- WebDAV 支持部分 Seafile 服务器的目录尾斜杠重定向，鉴权失败时会显示 HTTP 状态码。缺少必需文件时停止上传。重试备份会重新检查通行密钥，新出现的失败项需要再次确认。 [#221](https://github.com/Monica-Pass/Monica/issues/221) · [#222](https://github.com/Monica-Pass/Monica/pull/222)
- Google Drive 和 OneDrive 手动备份可查看失败项。若仅部分通行密钥无法导出，可重试或确认生成加密的部分备份，保留旧备份。部分备份仅支持合并恢复。Google Drive 自动备份遇到不完整数据会提示重试，OneDrive 遇到图片或附件缺失时会停止上传和清理旧备份。

### 密码、通行密钥与自动填充

- 删除通行密钥前会说明是解除关联、移入回收站，还是影响远端或永久删除。若涉及 PRF 或无法核实，会额外提醒检查网站数据和备份。回收站到期时会保留这两类通行密钥，等待手动确认。
- 全新安装默认在 60 秒后尝试清除复制的敏感内容，包括密码、验证码、API 令牌和私钥。保留已有用户的设置。若系统限制读取，或已复制其他内容，Monica 不会直接清空剪贴板。
- 注册或登录时，Monica 会隐藏不兼容的物理密钥选项。若最终请求被拒绝，页面会提示原因和重试方式。需要输入 PIN 时，可按键盘上的“完成”提交。
- 修复生成器和密码详情弹出菜单按下首项或末项时，圆角边缘露出深色空隙的问题。
- 生成器的六种结果菜单都会在点按处展开并避开屏幕边缘。符号、单词、短语和 PIN 可复制或用于新建条目。SSH 和 GPG 按公钥、私钥分组显示操作，GPG 还支持导出和新建条目。
- 受信任应用按浏览器和自定义应用分组，通行密钥和物理密钥可分别授权。点按应用可查看版本和签名证书指纹。
- 修复生成器把密文当作常用密码分析的问题。关联强度现在控制新密码中按常用大小写、数字和符号排列生成的位置比例。字符重新随机生成，遵循所选长度、排除规则和最少字符数。
- 自动填充提示保存新条目时，可从右上角切换到 API 密钥、API 令牌等类型。切换时保留保存位置和已填内容，切回时可继续编辑各类型的草稿。
- 打开带标签的密码时，卡片在转场中保持原有布局。轻点密码、笔记、卡包等列表项目或手动生成密码时，会按触觉设置轻震一次。
- 修复为密码条目添加第二个网址后，密码库中的网站图标消失或显示成关联应用图标的问题。图标按第一个可打开的网址匹配。 [#241](https://github.com/Monica-Pass/Monica/issues/241)
- 新建条目切换到「API 令牌」时保留已选的数据库和文件夹，使用通用表单保存，修复自动选中其他 MDBX 数据库的问题。
- 通行密钥注册和登录统一核验调用应用、网站来源与服务域名，移除内置调试授权。USB/NFC 安全密钥操作前和返回结果前会复核网站委托授权。
- 密码筛选菜单中的文件夹改用小圆角磁贴，相邻的短名称并排显示，长名称独占一行，超出整行时显示省略号。
- 密码筛选菜单里的数据库单行和分页网格可平滑展开、收起，收起时下方分组跟随上移，避免中途留白。横向浏览数据库时，列表加载完成后会保留滑动位置。
- 从密码页移动或复制本地文件夹时，可以选择同级和其他层级的文件夹。源文件夹及其子文件夹不会出现在目标列表中。 [#235](https://github.com/Monica-Pass/Monica/issues/235) · [#236](https://github.com/Monica-Pass/Monica/pull/236)
- **浏览文件夹更方便。** 密码和保险库列表的路径栏更靠近标题。滚动密码列表时，首字母背景会随方向旋转变形。长路径自动折叠，点省略号可在圆角菜单里选择上级目录，数据库用主题色突出显示。远程 KeePass 和 MDBX 的同步状态与路径共用一行，轻点同步，长按查看收起的状态。
- 筛选菜单按数据库、文件夹、快捷筛选和标签分区，重新打开时会恢复上次展开的分组或全部收起的状态。中间分组展开时保留小圆角，按住标题时去掉白色高亮，点击仍有震动反馈。数据库默认显示一行，可横向滚动，展开后每页最多显示五行。数据库和快捷筛选卡片改用小圆角。编辑时，文件夹行距和快捷筛选卡片间距都更紧凑。快捷筛选采用双栏布局，图标和名称排在同一行。长按磁贴任意位置左右或跨行拖动时，其他磁贴会滑动让位。多个标签可组合使用。
- 删除本地通行密钥或仅删除 Steam 令牌的本地副本后，可从回收站恢复。回收站中的凭据不再用于登录。时间线新增笔记、验证器、卡包、密钥和 Steam 等条目的变更记录，支持按条目类型筛选并跳转到回收站。
- 密码页恢复「时间线」，支持列表、月历和周历，可按名称、数据库、变更类型及时间筛选。新版开始加密记录本地登录备注的变更，可比较并单独恢复备注。 [#217](https://github.com/Monica-Pass/Monica/issues/217)
- 新增「按账号堆叠」，可按相同邮箱或手机号合并显示不同网站或应用的密码，保留手动堆叠和「不堆叠」设置。密码卡片更紧凑，历史按版本分组。同一 KDBX 条目的密码、验证码和通行密钥集中在一张卡片。
- 密码编辑支持批量添加标签，列表可同时按多个标签、文件夹和快捷筛选查看。KDBX 支持原生标签的读写及搜索。新建通行密钥会添加 Passkey 标签，可在自动填充设置中调整标题后缀。 [#220](https://github.com/Monica-Pass/Monica/issues/220)
- 「受信任的浏览器与应用」可分别授权软件通行密钥与 USB/NFC 物理安全密钥。创建和登录时会显示调用应用和网站并复核授权，已有授权仅沿用物理密钥权限。[LibreCaBLE](https://github.com/GN998/LibreCaBLE) 仅默认信任新包名及其原发布证书，旧版用户请迁移至新版。 [#225](https://github.com/Monica-Pass/Monica/pull/225)
- 改善内嵌网页的自动填充，跳过可识别的 Turnstile 控件。无障碍填充会核对网站和当前表单，无法确认连接协议时暂停推荐和填充。修复不同高校之间误推荐账号，以及标记为「不自动填充」的字段仍弹出建议的问题。非填充字段、黑名单和不保存名单可分开管理。 [#223](https://github.com/Monica-Pass/Monica/issues/223)
- 修复浏览器 CSV 缺少名称列时可能将密码导入用户名的问题。导入按表头对齐字段，缺少名称时使用网址作标题。
- 修复账号模板和凭据字段字号偏小的问题，主密码、模板密钥等从左到右显示的字段同样沿用主题字号与行高。 [#231](https://github.com/Monica-Pass/Monica/issues/231) · [#232](https://github.com/Monica-Pass/Monica/pull/232) · [#233](https://github.com/Monica-Pass/Monica/pull/233)
- 密码、验证器、银行卡、证件、账单地址和 API 令牌编辑页统一使用带图标和文字的保存按钮。内容未就绪或正在保存时禁用按钮，保存进度同时提供无障碍提示。[#240](https://github.com/Monica-Pass/Monica/pull/240)

### 卡包、Steam 与验证器

- Steam 扫码或粘贴二维码读取登录请求时，若会话被拒，Monica 会尝试续期并重读一次。会话失效时会提示重新绑定账号，网络异常和限流也有对应提示。批准和拒绝操作只提交一次。
- 文言文和法语的令牌保存提示现在明确写出 Steam Guard。
- 卡包各分类在搜索无匹配结果时统一提示更换搜索词。全部、会员卡、积分卡和旅行票证分类为空时显示通用提示。[#238](https://github.com/Monica-Pass/Monica/pull/238)
- 验证器列表可按手动、名称、最新优先或最早优先排序，在列表菜单或验证器卡片调整中切换；名称相同时按账号排序，收藏仍排在前面，自动排序不会改动手动拖动顺序。 [#161](https://github.com/Monica-Pass/Monica/issues/161) · [#246](https://github.com/Monica-Pass/Monica/pull/246)
- 验证器搜索或筛选无匹配时显示“未找到结果”，仅在全部列表为空时提示添加。密码、卡包、通行密钥、笔记、回收站、API 令牌、Send 和保险库项目选择器也修正了类似提示。[#242](https://github.com/Monica-Pass/Monica/pull/242) · [#243](https://github.com/Monica-Pass/Monica/issues/243)
- **卡包新增层叠视图和六种卡面排版。** 层叠视图支持长按排序，快捷筛选会记住上次选择。可选内置图案或自选图片并调整样式。内置卡面可连续点选，手动点选会关闭自动匹配并立即更新预览。订阅图片加载时仍可返回。卡面编辑器的数值跟随当前语言格式。已有银行卡、证件和账单地址的卡面可单独保存。
- 精简自定义卡面的三个信息显示选项，减少小屏幕上的文字换行。
- 在密码、验证器和卡包等列表中，进入多选时，原按钮会像通行密钥页的箭头一样原地旋转成复选框。卡叠右上角的操作区会平滑展开和收起，反复取消多选后卡片仍留在原位。
- 修复数字海报卡面在卡叠中被裁切，以及账单地址在本地库与 MDBX 之间移动失败的问题。移动时会核对目标记录及卡面附件。
- 修复从 Bitwarden 或 Vaultwarden 同步后银行卡和证件卡面无法显示的问题。支持其他客户端设置的图片文件名，替换或清除卡面时保留普通附件。 [#219](https://github.com/Monica-Pass/Monica/pull/219)
- **Steam Guard 激活前先加密保存并回读令牌。** 在线新建或迁入令牌只保存到本地库，以免目标库写入失败；完成后可手动移到其他库。激活结果不明确时，可在本地库找到「待确认激活」的令牌。导入 maFile 会检查账号和令牌冲突，避免占位 SteamID 导致账号被覆盖。
- Steam 支持从令牌页或账号详情刷新登录状态，区分网络故障与登录过期。扫码和待批准登录共用核对界面，「记住此设备」默认关闭。确认请求支持预览、筛选和批量处理；库存可筛选可交易、可上架物品，并显示 Steam 提供的 CS2 磨损信息；市场分开显示买家支付和卖家实收。三个页面可切换账号、返回令牌页或添加账号。本地库配对后可手动发起 Wi-Fi 同步。 [#215](https://github.com/Monica-Pass/Monica/issues/215#issuecomment-7813324659) · [#224](https://github.com/Monica-Pass/Monica/issues/224)
- 调整验证器标准卡片与双列磁贴，统一进度条模式减少留白，大字号下也能看到账号和下一组验证码。 [#227](https://github.com/Monica-Pass/Monica/pull/227)
- 点击顶部菜单、搜索按钮或菜单项，展开或收起密码堆叠，以及展开卡叠时，都会按设置的强度震动一次。浏览文件夹、点击路径栏或同步按钮、修改分组属性和选择图标时也有触觉反馈。可在设置中关闭。
- 验证器恢复了最后 5 秒每秒两下短震的提醒。多个验证码同时到期或快速切回页面时会跳过重复提醒。

### 数据库同步与性能

- 修复了部分设备限制硬链接时，外部 MDBX 文件自动写回失败，新增或编辑后仍显示“未同步”、需要手动同步的问题。
- 适配 Vaultwarden 无邮件验证时的注册响应。识别到 Vaultwarden 1.38.0 及更新的稳定版时，新账号使用 Bitwarden V2 注册；旧账号无需转换。
- 修复外部 MDBX 文件保存密码后，页面刷新结束就提前显示“未同步 1 条”的问题。写回期间会继续显示“同步中”，前一次操作单独取消时也会继续处理之后排队的保存。
- 修复了两台设备同时编辑 MDBX，或一端查看详情、另一端编辑时，后续同步可能重复上传修改和读取审计记录的问题。附件下载中断后重试时，也会跳过已核实的远端修改。
- MDBX 通过 Google Drive 分层目录或 WebDAV 双向同步时，上传期间可提前下载一个远端分段，上传确认后再校验并应用。Google Drive 会复用本轮目录查询结果，并行核对多批附件，减少等待。
- **新增可选的 WebRTC 同步。** 两台 Android 设备可手动交换连接码，或通过自己的 WebDAV、自建 WebSocket 配对和重连。首次连接需双方核对六位数字，可自行配置 STUN 和 TURN。详见[使用与部署指南](Monica%20for%20Android/docs/webrtc-sync.md)。
- WebRTC 同步现在会显示启用、配对和连接状态。「添加设备」下直接列出二维码、扫码和配对链接。全屏设置支持粘贴整段自部署配置，WebDAV 检查间隔使用生成器同款滑块。
- WebRTC 同步会在核对设备身份的同时清理 WebDAV 临时连接文件，减少配对等待。传输记录和附件时合并小包，断点续传时减少重复读取，仍会校验完整文件。
- **KDBX 编辑与返回列表。** 保存后，密码列表、目录和详情从同一份已提交的数据库版本读取数据。复用未变更的独立条目，查看历史时再加载对应的版本详情。在始终展开的根列表中，严格和宽松两种网站匹配模式均可提前为新版本准备卡片顺序，减少返回时的等待。搜索、筛选或更改分组规则后按当前条件显示。
- **KDBX 列表加载。** 在同一前台会话中返回未变化的密码列表时，已验证的密码和笔记可以一起显示。首次读取时用筛选栏和卡片占位，锁库或切到后台时立即隐藏条目。
- **远程 KDBX 密码保存。** 新建或编辑密码后，Monica 先写入本机的加密 KDBX 文件并记录待上传的修改，随后返回列表，在后台同步。后台优先检查刚保存的库，再查找其他待上传的库。上传中可以继续编辑。连接中断后会保留待同步内容，重新解锁时会检查未完成的保存。打开列表时复用当前已解锁库的条目和堆叠信息。
- **Google Drive 同步。** KDBX 写入回执能确认文件、版本、大小和 SHA-256 时，省去整库回读。信息不足时继续核对元数据或下载验证。刷新已同步且内容相同的库时也可跳过下载。新建 KDBX 或打开已解锁的可写库的密码编辑器时，提前检查 Drive 能否拒绝过期写入。启用自动同步后，从密码列表或保险库页面回到前台时，都会检查当前已解锁的 Drive KDBX 库是否有更新。
- **打开 Google Drive 数据库。** 选择 KDBX 或 MDBX 后，默认提前读取加密文件。打开时重新核对文件身份、版本、大小和内容摘要，确认匹配后才复用，减少重复下载。
- **Google Drive 上的 MDBX。** 新建库和已有普通库继续使用原来的 `.sync` 分层目录，无需迁移。也可打开实验版创建的紧凑目录。如果同一库同时存在两种同步目录，Monica 会停止同步，避免写错位置。首次上传初始库时同步创建设备目录。后台同步会合并目录查询，分批并行读取较长的同步历史，并在下载分段后一起核对路径和版本。若 Drive 只更新了元数据，Monica 会再次确认新版本，并核对文件身份、位置、大小和内容摘要。
- 选择存储位置、移动或复制条目时，可以逐级展开文件夹，也可以用完整路径搜索折叠目录中的子文件夹。搜索结果显示上级路径，展开、收起和选择文件夹时提供触觉反馈。 [#237](https://github.com/Monica-Pass/Monica/pull/237)
- 新建分类或文件夹时，可先填写名称，再从底部面板选择数据库和上级目录。面板支持展开目录树、按完整路径搜索，切换数据库时会保留已填名称。深色模式下，存储位置和文件夹卡片的底色已调亮。
- **在路径栏查看云同步进度。** MDBX 和 KDBX 连接 Google Drive、OneDrive 和 WebDAV 时，单行状态栏显示当前操作。长按可查看详情，包括 MDBX 分段收发、附件恢复和 KDBX 版本比对、写入验证。手动解决 KDBX 冲突后，状态栏会显示最新同步结果。

- **KeePass 文件夹支持更换图标。** 长按文件夹打开属性，可选 69 个标准图标，也可复用库内图标，或从图片、Monica 图标库、订阅、已安装应用、图标包和表情符号中选择。图标随 KDBX 文件保存，列表和路径栏同步显示。
- 附近同步可继续传输正常条目。带 blob 扩展的通行密钥、归档时间异常或缺少图片、图标和附件的本地条目会保留，详情中可查看原因。修复后可重新同步。 [#234](https://github.com/Monica-Pass/Monica/issues/234)
- **KeePass（KDBX）。** 解锁 Monica 后可用保存的凭据重新打开已接入的库。主动锁定的库仍需验证，锁定前打开的编辑页也会失去写入权限。重新接入同一路径时核对密钥文件。同步冲突就在发起同步的页面处理；遇到远端版本变化会核对内容，保留双方的冲突修改。WebDAV 新建时防止覆盖同名文件，上传前核对远端内容，并遵守服务器指定的重试时间。403 会明确提示权限问题，与 401 认证失败区分。新建或打开 KeePass、MDBX 库时可复用全量备份的 WebDAV 登录信息，目录和主密码仍可独立设置。
- 在 Google Drive 新建 KDBX 后，核对文件 ID、版本、大小和 SHA-256，匹配时直接使用本机密文解码，缺少摘要时下载验证。OneDrive 新建后也会回读，写回须有远端版本，并按服务端返回的范围续传。
- **MDBX。** 加快首次打开、前台保存、历史目录同步和批量导入，减少重复刷新，网络中断后可继续同步。启用自动同步后，解锁、回到前台或重新进入远程库时会检查更新；也可在「全部」列表手动同步。导入前检查设备是否能读取目标库和文件夹，修复旧 UUID 导入卡住和无权读取的验证器仍写入的问题。已无法读取的 MDBX 条目请换用符合要求的设备，或将原始文件导入新的 Sky 或 Multi 库。附件更新中断时保留原文件和关联，多凭据条目核对后才允许整组编辑或删除。修复部分含特殊自定义字段或 SSH 密钥的导入条目无法打开，以及远端删除未知类型条目后本地仍有只读副本的问题。
- **Bitwarden 与 Vaultwarden。** 修复 TOTP 保存后产生本地副本、同步误报失败、Vaultwarden 新建验证器一直待确认等问题。能识别远端已有条目，发送前超时可重试，仍待确认的条目可从同步队列核对。接收 Bitwarden Send 时会话失效也能保留原内容。远端条目无法解密时，可能重复的密码会留在本地，确认不重复的条目可继续上传。绑定的验证码会打开所属登录项，列表也会随远端更新或清空验证码而刷新。登录页可打开注册和密码提示，同步问题可展开查看本地与云端版本。 [#230](https://github.com/Monica-Pass/Monica/issues/230)
- Bitwarden 设置的「安全」区可为当前账号开启「指纹解锁」。首次开启需验证该账号的主密码，并通过系统强生物识别。绑定仅保存在本机，不能与「永不锁定」同时开启。
- 批量移动或复制密码到 Bitwarden 时，逐条核对同步结果。其他条目同步出错时，已确认的密码仍计为成功。待确认、附件复制失败和删除源条目失败会分别提示。目标文件夹检测到匹配的登录项时会阻止整批重复写入。
- Bitwarden 账号密钥和令牌改用 AES-GCM 加密，升级后首次解锁会迁移。WebDAV 与自托管 Bitwarden 的明文 HTTP 和自签名证书分别受开发者设置控制，默认关闭，已在使用 HTTP 的用户升级后可继续连接。信任新证书时须核对指纹。Android 17 上域名解析到直连网段时，包括该网段的公网 IPv6 地址，应用也会提示授予局域网权限。 [#230](https://github.com/Monica-Pass/Monica/issues/230)
- 减少启动、解锁、Dock 切页及大库搜索时的重复查询。大列表先显示标题和账号等匹配结果，再补齐自定义字段。切库或锁定后丢弃过期搜索结果。

- 选择密码或绑定验证器时，可按来源、数据库和分组筛选。新建 KeePass 分组时，可在高级设置填写自动输入序列。新面板沿用应用配色和截屏保护设置。

### Dock 与 Android 兼容性

- 保留 WebRTC 跨网络同步功能，缩小安装包中的 Rust 原生库。与优化前的构建相比，arm64 版原生库减少约 4 MiB，armv7 版减少约 2.3 MiB。
- 从源码构建 Android 版时，JNI 和设备同步模块要求 Rust 1.87 或更新版本。旧版编译器会在构建开始时提示版本要求，避免编译 WebRTC 依赖时才报错。
- 使用 Android Gradle 插件 9.3.1 更新 Lint 基线，并修正 Steam 登录验证回归测试因变量改名导致的误报。[#244](https://github.com/Monica-Pass/Monica/pull/244)
- 在「设置 → Dock 与 FAB」预览和长按排序，为每页配置两个快捷入口，也可把通行密钥单独放入 Dock。搜索快捷键可展开搜索或清空并收起，键盘显示时会移到右上方。「账号与同步」概览可直接上滑或横滑展开。Dock 切页和快捷入口遵循触觉反馈设置。
- 修复 Android 15 及以上解锁和自动填充调出生物识别弹窗时可能闪退的问题，以及 Android 17 系统按钮和手势条遮挡 Monica 键盘底排的问题。 [#226](https://github.com/Monica-Pass/Monica/pull/226)

## English

- Settings search now distinguishes automatic and change-triggered backups for Google Drive and local folders.
- WebRTC sync can reuse an HTTPS WebDAV connection from full backups, KeePass or MDBX, or use manual settings. A saved connection is referenced locally and its current credentials are read when connecting.
- Autofill, passkey and keyboard unlock screens now use transparent system bars. The autofill picker keeps its controls clear of system bars, display cutouts and the keyboard. [#245](https://github.com/Monica-Pass/Monica/pull/245)

- Expand import results to review available counts for passwords, authenticators, notes, passkeys, fields and attachments. Writes, skips, failures, warnings and pending sync are distinguished; unverified counts are not reported as successful writes.
- Choose a preferred matching account in Autofill details. Recent fills and frequency help order existing matches for the current app or website.
- Security Center shows passkey algorithms, PRF, migration limits by source and guidance on registering a replacement.
- With a master password set, encrypted text drafts are available for local passwords (including multiple accounts and custom fields), single-destination notes and native MDBX API tokens. Verify again within 24 hours to restore. Changes to the original trigger a conflict prompt. Check attachments and verification codes separately.

### Backups and data protection

- Android native builds now replace local source paths with generic paths to keep developer account names out of packaged libraries.

- **Keep local data when a legacy backup is damaged.** If an older ZIP has unreadable CSV records for passwords, secure notes, authenticators, bank cards or IDs, or the password JSON and CSV disagree, Monica stops before replacing files, settings or local data. Merge restore can recover readable records and lists failures in the report. The legacy password reader also handles spaces outside quotes and preserves protected custom fields and original notes.
- **More complete backups for authenticators and attachments.** Backups now include custom authenticator icons and Trash images. Restore recognizes archived passwords correctly and creates fewer duplicate records. Incoming legacy Wi-Fi sync packages leave existing records in place if authenticator fields cannot be decrypted. Recover already unreadable records from the original device or a valid backup.
- WebDAV supports trailing-slash redirects from affected Seafile servers and shows HTTP status codes for authentication failures. Uploads stop when required files are missing. Backup retries recheck passkeys and ask for confirmation if new items fail. [#221](https://github.com/Monica-Pass/Monica/issues/221) · [#222](https://github.com/Monica-Pass/Monica/pull/222)
- Google Drive and OneDrive manual backups list failed items. If only some passkeys fail to export, retry or confirm an encrypted partial backup. Earlier backups are kept, and partial backups can only be restored by merging. Google Drive automatic backups prompt for a retry if data is incomplete. OneDrive stops uploads and keeps earlier backups if images or attachments are missing.

### Passwords, passkeys and autofill

- Passkey deletion now distinguishes unlinking, Trash, remote removal and permanent deletion. Passkeys with PRF or an unverified status prompt an extra backup check and stay in Trash until manually reviewed.
- Fresh installations now try to clear sensitive copies after 60 seconds, including passwords, verification codes, API tokens and private keys. Existing settings are preserved. Monica leaves the clipboard alone if access is restricted or a newer copy has replaced the original.
- Monica hides incompatible security key options during registration and sign-in. If the final request is rejected, Monica explains why and how to retry. When prompted for a PIN, press Done on the keyboard to submit it.
- Fixed a gap along the rounded edge when pressing the first or last menu item in the generator and password details.
- All six generator menus open near your tap and adjust to fit the screen. Copy symbols, words, passphrases or PINs, or use them to create an entry. SSH and GPG group public and private key actions separately. GPG also offers export and entry creation.
- The Trusted apps page now groups browsers and custom apps separately, with independent switches for software passkeys and physical keys. Tap an app to see its version and signing certificate fingerprint.
- Fixed a bug that made the generator analyze encrypted text. The similarity slider now controls how much of the new password follows common patterns of uppercase and lowercase letters, digits and symbols. Characters are generated afresh using your length, exclusions and minimum counts.
- When autofill offers to save a new entry, use the top-right menu to choose an API key, API token or another type. Switching keeps the save location and the fields you filled in, including separate drafts for each type.
- Tagged password cards keep their layout while opening details. Tapping a password, note, wallet card or other list item, or manually generating a password, gives a single tap of feedback according to your haptic settings.
- Fixed a vault icon disappearing or switching to a linked app’s icon after adding a second URL to a password entry. Icons now use the first web address that can be opened in a browser. [#241](https://github.com/Monica-Pass/Monica/issues/241)
- Switching a new entry to API Token keeps the selected databases and folders in the shared editor instead of automatically selecting an MDBX database.
- Passkey registration and sign-in now verify the caller, website origin and relying party consistently. Debug builds lose default trust. USB/NFC security keys recheck delegated access before an operation and before returning its result.
- Folder filters now use small rounded tiles. Short names sit side by side, while longer names get a full row and an ellipsis only if they still overflow.
- The password filter menu now transitions smoothly between the database row and paged grid. The sections below move up as the grid collapses without leaving a blank gap. The database row keeps its horizontal scroll position when the password list finishes loading.
- When moving or copying a local folder from the Passwords page, you can now choose a sibling or a folder at another level. The picker excludes the source folder and its descendants. [#235](https://github.com/Monica-Pass/Monica/issues/235) · [#236](https://github.com/Monica-Pass/Monica/pull/236)
- **Navigate folders more easily.** The path now sits closer to the title in the password and vault lists. The letter badge turns as you scroll. Tap the ellipsis in a long path to choose a parent folder from a rounded menu that highlights the database in your theme color. Remote KeePass and MDBX sync status shares the path row. Tap to sync or hold to reveal a collapsed status.
- The filter menu groups databases, folders, shortcuts and tags. It remembers the last open section or keeps all sections collapsed. Middle sections keep their small corners when expanded. Tapping a header still gives haptic feedback, and holding it no longer shows a white highlight. Databases appear in a horizontally scrollable row by default. Expand the section to browse up to five rows per page. You can combine multiple tags. Database and quick filter tiles have smaller corners. In edit mode, folder rows and quick filter tiles sit closer together. Quick filters appear in two columns with each icon and label on one line. Long-press anywhere on a tile and drag it across or between rows. The other tiles slide out of the way.
- Restore deleted local passkeys and local copies of Steam Guard tokens from Trash. Credentials in Trash cannot be used to sign in. The timeline now covers notes, authenticators, wallet items, keys and Steam, with filters by item type and a shortcut to the deleted item.
- **Timeline** returns to the password menu with list, month and week views. Filter by name, database, change type or time. Monica now encrypts the history of local login note changes, so you can compare versions and restore just the note. [#217](https://github.com/Monica-Pass/Monica/issues/217)
- **Stack by account** groups passwords across sites and apps by email address or phone number. Manual stacks and the option to keep entries unstacked still apply. Password cards are more compact and password history is grouped by version. One KDBX card shows the password, code and passkey from the same entry.
- Add tags in batches and combine tag, folder and quick filters. KDBX supports reading, editing and searching native tags. New passkeys receive a Passkey tag, and their title suffix can be changed in Autofill settings. [#220](https://github.com/Monica-Pass/Monica/issues/220)
- **Trusted browsers and apps** offers separate grants for software passkeys and USB/NFC security keys. Registration and sign-in show the calling app and site, then recheck access after confirmation. Existing grants apply to security keys. Default trust for [LibreCaBLE](https://github.com/GN998/LibreCaBLE) now requires its new package name and original release certificate. Users of the old package should migrate to the new one. [#225](https://github.com/Monica-Pass/Monica/pull/225)
- Improved autofill in embedded web pages and skipped recognized Turnstile controls. Accessibility autofill checks the site and active form, and pauses suggestions and filling when it cannot confirm the connection protocol. Fixed suggestions crossing university domains and reappearing in fields marked for exclusion. Field exclusions, blocked apps and save exceptions have separate pages. [#223](https://github.com/Monica-Pass/Monica/issues/223)
- Browser CSV import now matches fields by header and uses the URL as the title when the name column is missing, fixing cases where passwords landed in the username field.
- Fixed undersized text in account templates and credential fields. Left-to-right fields such as the master password and template secrets also use the theme's font size and line height. [#231](https://github.com/Monica-Pass/Monica/issues/231) · [#232](https://github.com/Monica-Pass/Monica/pull/232) · [#233](https://github.com/Monica-Pass/Monica/pull/233)
- Password, authenticator, bank card, document, billing address and API token editors now share a labeled Save button. It stays disabled until the form is ready and while saving, with progress exposed to screen readers. [#240](https://github.com/Monica-Pass/Monica/pull/240)

### Wallet, Steam and authenticators

- When Steam rejects a session while reading a scanned or pasted QR code, Monica tries to renew the session and read the request once more. It now distinguishes expired sessions, network errors and rate limits, and tells you when to relink your account. Approval and denial actions are submitted only once.
- The local storage notice now names Steam Guard in French and Classical Chinese.
- Wallet now suggests a different search term when no items match. Empty All, Membership, Rewards and Travel Pass views use a generic message. [#238](https://github.com/Monica-Pass/Monica/pull/238)
- The authenticator list can be ordered manually, by name, newest first or oldest first, from the list menu or authenticator card adjustment. Equal names fall back to account name, favorites stay first, and automatic ordering never rewrites the manual drag order. [#161](https://github.com/Monica-Pass/Monica/issues/161) · [#246](https://github.com/Monica-Pass/Monica/pull/246)
- The authenticator list shows “No results found” when a search or filter has no matches. The add prompt appears only when the full list is empty. Fixed similar messages in Passwords, Wallet, Passkeys, Notes, Trash, API tokens, Send and the vault item picker. [#242](https://github.com/Monica-Pass/Monica/pull/242) · [#243](https://github.com/Monica-Pass/Monica/issues/243)
- **Wallet adds a layered view and six card face layouts.** Long-press to reorder cards in the layered view. Wallet remembers your quick filter. Choose built-in artwork or a photo and adjust the style. You can tap through built-in designs without interruption. A manual choice turns off automatic matching and updates the preview immediately. You can leave the subscription picker while images load and save card face changes separately for existing bank cards, IDs and billing addresses. The card editor formats numbers in the current language.
- Shortened the three card information options to reduce wrapping on small screens.
- Action icons in Passwords, Authenticator, Wallet and other lists rotate into checkboxes just as they do in Passkeys. Wallet stack controls expand and shrink smoothly, and cards stay in place when you leave multi-select.
- Fixed clipped number poster artwork in card stacks and failed moves of billing addresses between the local vault and MDBX. Moves verify the destination record and card face attachment.
- Fixed missing bank card and ID artwork after Bitwarden or Vaultwarden sync. Monica accepts image filenames used by other clients and preserves regular attachments when replacing or clearing a card face. [#219](https://github.com/Monica-Pass/Monica/pull/219)
- **Steam Guard saves and verifies the encrypted authenticator before activation.** Online enrollment and transfers save to the local vault to avoid write failures in other vaults. You can move the authenticator afterward. If activation is uncertain, look for **Pending activation** in the local vault. maFile import checks for account and token conflicts so a placeholder SteamID cannot overwrite another account.
- Check Steam sign-in status from the authenticator or account details, with separate messages for network failures and expired sessions. QR and pending sign-ins share a review screen, with **Remember this device** off by default. Confirmations support previews, filters and batch actions. Inventory filters tradable and marketable items and shows CS2 wear when Steam provides it. Market lists show what buyers pay and sellers receive. All three pages can switch accounts, return to the authenticator or add an account. Paired devices can trigger manual Wi-Fi sync for the local vault. [#215](https://github.com/Monica-Pass/Monica/issues/215#issuecomment-7813324659) · [#224](https://github.com/Monica-Pass/Monica/issues/224)
- Standard authenticator cards and two-column tiles use space more efficiently, keeping the account and next code visible at larger font sizes. [#227](https://github.com/Monica-Pass/Monica/pull/227)
- Get one haptic tap at your chosen strength when you use top bar menus or search buttons, expand or collapse a password stack, or open a wallet stack. The same feedback applies when navigating folders and breadcrumbs, tapping sync, editing group properties or choosing icons. You can turn it off in Settings.
- The authenticator again vibrates twice in quick succession each second during the final five seconds. Codes expiring together and quick returns to the list share the same reminder.

### Database sync and performance

- Fixed automatic saves to external MDBX files on devices that restrict hard links. New and edited entries could stay marked as unsynced until a manual sync.
- Registration now handles Vaultwarden responses without email verification. New accounts on detected stable Vaultwarden releases from 1.38.0 use Bitwarden V2 registration. Existing accounts need no conversion.
- Fixed an early “1 unsynced” message after saving a password to an external MDBX file. The indicator now stays busy while the file is being written, and cancelling one attempt no longer drops a later queued save.
- Fixed duplicate MDBX uploads of edits and read audit records when two devices edited the vault or one viewed details while the other made an edit. Retrying an interrupted attachment download also skips verified changes already on the server.
- During two-way MDBX sync over Google Drive (standard folders) or WebDAV, Monica can download one incoming segment while uploading local changes. It verifies and applies the segment after the upload is confirmed. Google Drive reuses the current folder scan and checks independent batches of attachments in parallel.
- **Optional WebRTC sync for Android.** Exchange codes manually or use your own WebDAV or self-hosted WebSocket service to pair and reconnect. Verify six digits on both devices before the first sync. You can supply your own STUN and TURN servers. See the [setup guide in Chinese](Monica%20for%20Android/docs/webrtc-sync.md).
- WebRTC sync shows setup, pairing and connection status. Add device shows the QR, scanner and pairing link actions together. Full-screen settings accept a pasted server configuration and use the generator slider for the WebDAV polling interval.
- WebRTC sync now cleans up temporary WebDAV signaling files while authenticating devices. It batches small writes and reads less data when resuming transfers, while still verifying the entire file.
- **Editing KDBX entries and returning to the list.** After a save, the password list, folders and details use the same committed database revision. Monica reuses unchanged independent entries and loads version details when you view an entry’s history. When cards are always expanded at the vault root, Monica can prepare their order before you return with either strict or relaxed website matching. Searches, filters and changes to grouping still use the current selection.
- **KDBX list loading.** Returning to an unchanged password list in the same foreground session shows verified passwords and notes together. Filter and card placeholders appear during the first read. Locking the vault or leaving the app hides entries immediately.
- **Saving passwords in remote KDBX files.** Monica writes a new or edited password to the encrypted KDBX file on this device and records the pending change before returning to the list. Monica checks the vault you just saved before looking for other pending uploads. You can keep editing during upload. Pending changes survive connection failures, and Monica checks for interrupted saves at unlock. The list reuses entries and stack information from the current unlocked database.
- **Google Drive sync.** When a KDBX upload receipt confirms the file ID, revision, size and SHA-256, Monica can skip downloading the file again. Incomplete receipts trigger a metadata check or a full readback. Refreshing an unchanged, synchronized database can also skip the download. Monica starts checking whether Drive rejects stale writes when you create a KDBX vault or open the password editor for an unlocked, writable vault. With automatic sync enabled, both the password list and the vault screen check the selected, unlocked Drive KDBX vault for updates when Monica returns to the foreground.
- **Opening Google Drive vaults.** Monica now starts fetching encrypted data when you select a KDBX or MDBX file. It checks the file ID, revision, size and content digest before reusing that data to avoid a second download.
- **MDBX on Google Drive.** New and existing standard vaults keep the original `.sync` folder tree. No migration is needed. Monica can also open compact folders created by experimental builds. If both folders exist for one vault, sync stops to avoid writing to the wrong location. Monica creates the device folder while uploading the initial vault. Background sync groups folder lookups, reads long histories in parallel batches and checks each downloaded segment’s path and revision together. If Drive updates only the metadata, Monica confirms the new revision again and checks the file’s identity, location, size and content digest.
- Expand folders in the storage, move and copy pickers or search by full path, even inside collapsed branches. Results show the parent path. Expanding, collapsing and selecting folders now give haptic feedback. [#237](https://github.com/Monica-Pass/Monica/pull/237)
- Enter a name first when creating a category or folder, then pick a database and parent folder from the storage bottom sheet. Expand the folder tree or search by full path. Switching databases keeps the name you entered. Storage location and folder cards now have a lighter background in dark mode.
- **Follow cloud sync in the breadcrumb bar.** For MDBX and KDBX on Google Drive, OneDrive and WebDAV, the single-line indicator shows the current operation. Long-press for details about MDBX segment transfers and attachment recovery or KDBX version comparisons and write verification. After you resolve a KDBX conflict manually, the bar shows the latest sync result.

- **Change KeePass folder icons.** Long-press a folder to open its properties. Choose from 69 standard icons, reuse an icon in the database, or pick an image, a Monica icon, a subscription icon, an installed app or icon pack, or an emoji. Icons are saved in the KDBX file and appear in lists and paths.
- Nearby sync continues with other items when a local passkey has blob extensions, an archive time is invalid, or an image, icon or attachment is missing. Check the details for affected items and retry after repair. [#234](https://github.com/Monica-Pass/Monica/issues/234)
- **KeePass (KDBX).** Unlocking Monica can reopen connected databases with saved credentials. Manually locked databases still require verification, and locking Monica revokes write access from open editors. Reconnecting to the same path checks the key file. Resolve conflicts where you started sync. Monica checks contents when remote versions change and preserves conflicting edits. WebDAV creation protects existing files, uploads check remote content, and retries follow server instructions. HTTP 403 identifies access problems separately from HTTP 401 authentication failures. When creating or opening a KeePass or MDBX database, you can reuse WebDAV backup credentials and set the directory and master password separately.
- After creating a KDBX file on Google Drive, Monica decodes the local encrypted copy when the file ID, revision, size and SHA-256 match. If the digest is missing, Monica downloads the file for verification. OneDrive also verifies new files, requires a remote version for writes and follows the server's resume ranges.
- **MDBX.** Faster first opens, foreground saves, history sync and bulk imports, with fewer list refreshes and resumable sync. If auto-sync is enabled, Monica checks for updates on unlock, foregrounding and re-entry. You can also sync from the All list. Imports verify read access in the destination vault and folder. Fixed stalled imports of older UUIDs and writes of authenticators the device could not read. If an existing MDBX entry cannot be read on this device, use a supported device or import the original file into a new Sky or Multi vault. Interrupted attachment updates preserve the originals. Editing or deleting a group of credentials requires validating the group first. Fixed some imported entries with custom fields or SSH keys failing to open, and stale read-only copies of unknown items deleted on another client.
- **Bitwarden and Vaultwarden.** Fixed duplicate local TOTP entries, false sync errors and new Vaultwarden authenticators getting stuck pending confirmation. Sync can recognize existing remote entries and retry requests that timed out before sending. Review entries that remain pending in the sync queue. An expired session while receiving a Bitwarden Send leaves the original content intact. When remote entries are unreadable, possible duplicates stay local and verified non-duplicates can upload. Linked codes open their parent login and refresh when the remote code is changed or cleared. The sign-in page offers registration and password hints, and sync issues show local and cloud versions. [#230](https://github.com/Monica-Pass/Monica/issues/230)
- Enable biometric unlock for the current account under Security in Bitwarden settings. Setup requires the account’s master password and strong system biometrics. The device-local binding and Never lock are mutually exclusive.
- Batch moves and copies to Bitwarden now check each login individually. Confirmed logins count as successful even if another item fails to sync. Pending sync, attachment failures and source deletion failures have separate messages. A matching login in the destination folder blocks the batch before duplicate writes.
- Bitwarden account keys and tokens use AES-GCM, with migration on the first unlock after updating. Plain HTTP and self-signed certificates have separate developer settings for WebDAV and self-hosted Bitwarden. Both default to off. Existing HTTP connections continue working after an upgrade, and trusting a new certificate requires checking its fingerprint. On Android 17, a domain that resolves to the directly connected network also prompts for local network permission, including public IPv6 addresses on that network. [#230](https://github.com/Monica-Pass/Monica/issues/230)
- Fewer repeated queries during startup, unlock, Dock navigation and large vault searches. Search shows title and account matches while checking custom fields, and discards stale results when you switch vaults or lock Monica.

- Filter by source, database and group when choosing a password or linking an authenticator. Set an auto-type sequence in advanced settings when creating a KeePass group. New panels follow the app theme and screen capture settings.

### Dock and Android compatibility

- Reduced the size of the Rust library in the APK by about 4 MiB on arm64 and 2.3 MiB on armv7 while retaining cross-network sync over WebRTC.
- Android source builds now require Rust 1.87 or later for JNI and device sync. Older compilers report the version requirement before compiling WebRTC dependencies.
- Refreshed the Lint baseline with Android Gradle Plugin 9.3.1 and fixed a false failure in the Steam login regression test after a variable was renamed. [#244](https://github.com/Monica-Pass/Monica/pull/244)
- In **Settings → Dock & FAB**, preview and reorder tabs, configure two shortcuts per page and add Passkeys as its own tab. The search shortcut opens or clears and closes search, and moves above the keyboard while it is visible. Swipe up or sideways to expand the Account & Sync overview. Dock tabs and shortcuts follow the haptic feedback setting.
- Fixed a possible biometric prompt crash during unlock or autofill on Android 15 and later, and fixed system controls covering the bottom row of the Monica keyboard on Android 17. [#226](https://github.com/Monica-Pass/Monica/pull/226)
