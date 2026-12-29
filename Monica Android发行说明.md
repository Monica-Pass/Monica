# Monica Android 1.0.336 · Ononoki Yotsugi

状态 / Status: 未发布 / Unreleased

## 中文

- 在同一次前台使用期间，从详情或编辑页返回 KDBX 列表时可直接显示当前库最新保存的内容。若远端库的本机文件已写入，但应用在登记上传前退出，下次解锁或同步时会核对文件版本并恢复待上传的修改。
- 加快 KDBX 保存后返回列表及自定义字段查找。列表复用当前版本已筛选的条目，同时修复并发启动时可能重复打开 Room 数据库的问题。
- 优化保存密码后返回列表的响应速度。快捷筛选项随横向滚动按需加载，减少首次显示卡片时的重复布局、图标加载和分组计算。进入多选时再准备批量操作数据，卡片、收藏按钮和快捷筛选项在外观变化时才启动配色动画。短时间读取数据库时立即显示进度弧，持续加载时再播放动画。
- KDBX 密码保存成功后，返回同一密码库即可使用刚保存的列表，后台继续核对文件。KDBX 和 MDBX 同步时保留文件夹路径，已在本机保存的改动会显示提示，随后缩成进度图标。同步失败或发生冲突时可查看状态并重试。
- 加快本地外部 MDBX 保存时的历史校验。长时间编辑后返回列表时，若确认只新增了一条密码，就只重新读取并核对这一条。
- 缩短本地外部 MDBX 保存后的自动同步等待。文件暂时打不开时，重试可复用已校验的快照。另一份副本有改动时，批量写入同步历史，加快合并。
- 加快在文件较多的目录中保存本地外部 MDBX 密码。文件暂时无法打开时，前台会自动重试一次。诊断日志新增写回和读回校验耗时。
- 修复保存密码后，本地外部 MDBX 文件仍在自动写回或刚写回完成时，列表误报「未同步」的问题。右上角只显示当前库的同步进度，短时间内返回列表可避免重复导入整库。
- 优化 WebDAV、OneDrive 和 Google Drive 上的 KDBX 与 MDBX 同步。连续保存 KDBX 密码时，返回列表可复用待上传任务。MDBX 减少重复读取，分批并行检查已上传附件，缩短多设备和多附件库的同步等待。
- 缩短 Google Drive 连续保存的等待时间。KDBX 保存时优先用上传回执核对文件 ID、新版本、大小和 SHA-256。回执信息不足时再查元数据，仍缺少内容校验信息才下载整库。连续保存可复用该版本的条件写入标记。MDBX 合并目录查询，并在核对路径时一次申请增量目录和文件所需的 ID。
- 加快 MDBX 待上传内容的恢复。解锁后若安全存储仍在初始化，自动同步会等它就绪再继续。前台上传遇到短暂断连或 WebDAV 网关异常时，会更快核对远端已收到的内容，再补传缺失的更改。
- 在 Google Drive 新建 KDBX 时并行查重和申请文件 ID。首次检查写入保护时，按预分配的 ID 创建临时文件，直接使用返回的版本信息，仍会验证过期写入被拒绝并读回测试内容。同一账号在一小时内重启应用可复用检查结果。设备重启或应用更新后重新检查，每次覆盖仍须匹配远端版本。
- 在 Monica 内连接的远端 KeePass 库中新增或编辑密码时，写入本机加密工作副本后即可返回列表。上传和校验在后台完成，列表会显示待上传、同步失败或冲突状态。
- 修复 Steam 邮箱激活成功却提示失败的问题。在线新建或迁入的令牌只保存到本地，完成后可手动移到其他库。新建时先加密保存并回读令牌，再提交激活码。若结果不明，可在本地查看标为「待确认激活」的令牌。
- 修复常用账号模板内容文字偏小的问题。共享输入框现在跟随主题，默认字号为 16sp，行高为 24sp。 [#231](https://github.com/Monica-Pass/Monica/issues/231) · [#232](https://github.com/Monica-Pass/Monica/pull/232)
- 主密码、密码编辑、项目凭据、模板密钥和云备份输入框在从左到右显示时也会保留主题字号和行高。 [#233](https://github.com/Monica-Pass/Monica/pull/233)
- 编辑已有银行卡、证件或账单地址时，在「自定义卡面」中点保存即可单独保存卡面。其他修改和新建条目仍需在编辑页保存。
- 修复卡叠中「数字海报」卡面展开或收起时，右下角图案被横向截断的问题。
- 优化刚解锁时的 Dock 切页和数据库筛选。保险库首页一次汇总各库的条目数，收起的筛选栏按需加载数据库按钮。
- 切换 Dock 页面时顶栏保持原位，列表向下平滑进入。下拉搜索松手后更快回到原位。
- 修复下拉 KeePass 数据库详情面板时，面板在屏幕顶部附近来回跳动的问题。
- MDBX 路径栏和同步按钮上下对齐，状态文字换行时两侧一起增高。
- 首次打开含大量密码的 MDBX 库时，分批写入本地密码列表，缩短等待列表和同步状态更新的时间。
- 点击自定义的 Dock 小 FAB 或设置页预览中的小 FAB 时，会按应用的触觉反馈设置轻振。
- 在设置页直接上滑「账号与同步」浮条即可展开同步概览，无需按住等待。也可横滑展开，展开和收起时均有触觉反馈。
- Dock 按下时立即显示单层小圆角，松开后平滑变圆。数据库筛选按钮增加触觉反馈，菜单减少首次展开时的动画开销。
- 切换语言后，卡面编辑器里的亮度、模糊和字体调节数值会按新语言的格式显示。
- 内置卡面的“查看全部”面板现在直接展开，仅列表可滚动，避免上滑展开时干扰卡面点选。可用关闭按钮或系统返回退出。
- 开启自动匹配时也可直接点选内置卡面。点选后会关闭自动匹配、立即更新预览并提供触觉反馈。连续切换卡面时只在保存时处理最终选中的图片，避免按钮闪烁和页面跳动。
- 从订阅中选择卡面或图标时，即使图片仍在加载或订阅正在刷新，也可用左上角箭头或系统返回键取消请求并回到订阅列表。
- 修复 Bitwarden 登录项保存两步验证码时可能多出本地副本、同步误报失败的问题。编辑绑定的验证码会打开所属登录项，网页端修改或清空验证码后，验证器列表会按同一保险库内的条目修订时间更新。

- 解锁 Monica 后，已接入的 KDBX 库可用保存的凭据重新打开。应用运行期间主动锁定的库仍需验证。重新接入同一路径时核对密钥文件内容，避免沿用旧副本。
- 通过系统文件管理器编辑 KDBX 时，常规保存减少一次整库读取，并保留写后校验。更换写入模式前会重新检查文件，写入失败时保留其他应用写入的新版本和加密恢复副本。
- 锁定 Monica 后，之前打开的 KDBX 编辑页和冲突处理页不能继续写入。解锁后重试有本地改动的失败上传，保留待处理的冲突。
- 在 WebDAV 和 OneDrive 新建 KDBX 后核对读回的文件内容，防止误接入被其他设备替换的同名文件。
- 修复 MDBX 验证器在设备无权读取时仍写入、同步后编辑或删除闪退的问题。旧版遗留条目经核对后可移入回收站。
- 在发起同步的页面显示 KDBX 冲突。远端只有版本号变化时核对内容并按新版本写回，双方都修改时保留冲突。WebDAV 新建文件时防止覆盖同名文件，上传 KDBX 工作副本前核对文件内容，避免服务器复用版本标记时覆盖他人的修改。取消本地固定五分钟封锁，按服务器和账号遵守明确的等待时间。
- 减少 Google Drive 新建小型 KDBX 时的网络往返，保留新建后的回读校验。OneDrive 写回要求远端版本。
- 分片上传时按 OneDrive 返回的续传范围发送后续数据，避免只按本地已发送范围推算进度。WebDAV 403 显示权限拒绝，不再误报为用户名或密码错误。

- 新建或打开 KeePass、MDBX 数据库时，可选择复用全量备份的 WebDAV 服务器和登录凭据，数据库目录和主密码仍可单独设置。

- 移除「Dock 与 FAB」中长按排序时只覆盖部分卡片的白色高亮。

- Steam 的确认、库存和市场页现在可从右上角菜单直接返回令牌页、添加账号。使用本地存储且已配对设备时，也可手动发起 Wi-Fi 同步。

- 密码页新增「按账号堆叠」。不同网站或应用的密码可按相同的邮箱或手机号堆叠，支持从用户名、邮箱和手机号字段匹配。手动堆叠和「不堆叠」优先。

- 启用统一进度条时，验证器标准卡片会收起验证码下方多余的空隙。修复大字号下同时显示发行方和账号时，账号文字底部被裁切的问题。双列磁贴收紧底部留白，当前码和下一组码分行对齐，大字号下也能看到下一组码。设置预览同步显示所选布局。 [#227](https://github.com/Monica-Pass/Monica/pull/227)

- 可在「受信任的浏览器与应用」中为第三方浏览器和应用分别授权使用软件通行密钥和 USB/NFC 物理密钥。创建和登录时显示调用应用与网站，确认后重新核对授权。已有授权仅沿用物理密钥权限。 [#225](https://github.com/Monica-Pass/Monica/pull/225)

- 密码页菜单重新加入时间线（[#217](https://github.com/Monica-Pass/Monica/issues/217)）。可按列表、月历或周历查看记录，用名称、数据库、变更类型和日期时间筛选。数据库筛选用图标和短名称区分本地、KeePass、MDBX 与 Bitwarden，同名库可单独选择。新版开始加密记录本地登录备注的变更，可核对前后内容并单独恢复备注。

- 修复 Android 15 及以上版本中解锁和自动填充调用系统生物识别弹窗时，因设置需要系统权限的图标而可能闪退的问题。 [#226](https://github.com/Monica-Pass/Monica/pull/226)

- 修复原生输入框标记为“非自动填充”后，在同一页面再次聚焦或表单变化时仍可能弹出建议、重复记录的问题。
- Steam（[#224](https://github.com/Monica-Pass/Monica/issues/224)）支持从令牌页主动检查登录状态，也可在 Dock 自定义中给 Steam 添加刷新小按钮。扫码和待批准登录共用核对界面，“记住此设备”默认关闭。库存可组合筛选可交易、可上架物品，并在 Steam 提供时显示 CS2 磨损值。点开单条确认可查看交易或安全操作详情，再选择批准、拒绝或关闭。确认、库存和市场页可在顶栏切换账号和搜索，通过右上角菜单切换页面或刷新。确认页按类型筛选，确认队列为空时可直接刷新，批量批准或拒绝前可逐条核对所选请求。切换库存搜索词会回到首行。库存使用等大磁贴，市场列表分别显示买家支付和实际到手金额。
- 密码卡片改用紧凑布局，彩色标签可展开查看。KeePass 来源图标与收藏按钮对齐，通行密钥和验证码各有独立标识。展开密码堆叠后，普通浏览时隐藏排序手柄，仅在多选模式下可长按卡片拖动排序。排在第一张的卡片会成为收起时的封面。修复主界面下拉搜索松手后瞬间回顶的问题。列表会减速回弹，接近原位时打开搜索，途中可再次拖动。开启“减少动画”时直接归位。
- 修复「账号与同步」页面上滑到边界时浮层抖动的问题。MDBX 建库滑块的轨道厚度和滚轮尺寸与密码生成器一致，调色板色相滑块也采用同款滚轮和触觉反馈。
- 密码历史按版本分组显示，点按可平滑展开或隐藏旧密码。自动填充的非填充字段、黑名单和不保存名单各有独立管理页，可按应用查看规则。
- 卡包可在经典卡叠和层叠视图之间切换。手机上点按卡片时，卡面平滑移到详情页顶部，标题和号码从卡边移到卡面上的对应位置，详情字段随之展开。单卡详情下拉和回弹时，卡号跟随卡面平移。加载期间卡面持续可见。下拉时详情顶栏和字段随手势淡出，卡叠工具栏逐渐出现。卡面始终在字段上方，松手后从当前位置回到卡叠。叠放时，卡片露出的边缘会显示精简信息。在层叠视图长按即可拖动排序，筛选时隐藏的卡片保留原位。
- 卡面可选品牌卡、银行卡、票根、数字海报、会员徽章和侧边栏六种排版。可逐卡开关自动匹配、选择内置图案或自选图片，调节背景亮度、模糊、字重和字宽，控制信息显隐。可直接点选横排内置卡面，也可展开全部。手动选择后自动关闭匹配，编辑时始终显示完整卡面。无图片也能保存样式。
- 修复账单地址在本地与 MDBX 之间移动失败的问题，移动时会核对目标记录和卡面附件。
- 在 Dock 与 FAB 设置中，再次点按已展开的页面即可收起快捷入口。
- 卡包会记住上次选择的快速筛选。重新打开应用时，会继续显示所选的银行卡、证件等类型，手动切回“全部”也会保留。
- 修复导入缺少名称列的浏览器 CSV 时，密码可能出现在用户名栏的问题。现在按表头匹配网址、用户名和密码，缺少名称时用网址作标题，跳过列数与表头不符的行。
- 密码库将同一 KDBX 条目中的密码、验证码和通行密钥显示在同一张卡片上。点按盾牌可打开验证器，点按钥匙可查看通行密钥详情。
- 浏览器无障碍填充会核对所选账号的网址，并限制在当前焦点所在的表单容器内。无法确认连接协议时，Monica 会暂停推荐和无障碍填充。
- 改善 Android 自动填充对内嵌网页的识别。系统提供具体网页输入框时按该字段选择表单，跳过可识别的 Cloudflare Turnstile 验证控件和隐藏响应字段。无障碍填充在网页写入失败后不再模拟点击，并减少对浏览器页面的重复扫描。
### 启动与多库列表

- 减少启动和切换 Dock 时重复加载的数据，优化大型密码库的搜索、分组、键盘列表和安全分析。切库或锁定后会丢弃过期的搜索结果。
- 更新密码列表和保险库的文件夹状态栏。路径可连续展开和收起，同库快速切换目录时保留原路径，等待较久时在末端显示加载提示。同步、批量操作和锁定状态使用统一样式，MDBX 同步按钮可展开显示进度或异常。
- 简化登录页布局计算，提前生成内置图标索引，减少解锁时的资源争用。
- 打开“全部”时，分批读取 MDBX 库中的 API 令牌，优先处理手动选择的库。独立的本地密码条目可以跳过重复项分组。
- 减少密码列表刷新时重复查询附件和堆叠信息的次数。数据库较多时，提前在后台计算筛选菜单的换行位置，让展开更流畅。

### Bitwarden 与 Vaultwarden 安全

- 同步时减少重复查询文件夹。修复接收 Bitwarden Send 期间会话失效可能导致应用崩溃的问题，保留原有的加密内容。
- 修复 Vaultwarden 省略密钥标识时新建验证器一直等待确认的问题。同步时可认回已有条目，发送前超时可再次上传，仍待确认的条目可在同步队列核对后重试。Android 17 上，Bitwarden 和 WebDAV 连接的域名解析到当前直连网段时（包括同网段的公网 IPv6 地址），也会提示授予局域网权限。 [#230](https://github.com/Monica-Pass/Monica/issues/230)
- 开发者设置新增 HTTP 明文连接和 HTTPS 自签名证书两个开关，默认关闭。连接 WebDAV 或登录自部署 Bitwarden 时可按提示开启，首次信任或更换证书时需核对指纹。升级时会为已使用 HTTP 的用户保留连接能力。
- 使用 AES-GCM 加密保存在本机的账号密钥、访问令牌和刷新令牌。升级后解锁 Monica 时会自动迁移旧记录。恢复加密备份时，会在当前设备上重新加密这些数据。

### 云备份

- 修复部分 maFile 使用占位 SteamID 时不同账号被识别为同一账号的问题。导入前检查标识与令牌冲突，避免覆盖原账号或丢失会话。
- 通行密钥支持 [LibreCaBLE](https://github.com/GN998/LibreCaBLE) 的新包名，继续兼容旧版。新旧版本均须通过原签名校验。
- [#223](https://github.com/Monica-Pass/Monica/issues/223) 修复 Android 自动填充在不同高校之间误推荐账号的问题。主域名匹配按公共后缀区分站点，同一学校的子域名仍可共享候选。
- [#215](https://github.com/Monica-Pass/Monica/issues/215#issuecomment-7813324659) 在 Steam 账号详情的登录批准区点击刷新，可验证当前账号的登录状态。区分网络故障和登录过期，防止并发刷新覆盖新会话。库存刷新失败时标明旧数据，并显示 Steam 提供的物品磨损等级。
- [#221](https://github.com/Monica-Pass/Monica/issues/221) · [PR #222](https://github.com/Monica-Pass/Monica/pull/222) 修复部分 Seafile 服务器为目录补斜杠时导致的 WebDAV 云备份连接失败。保留目录末尾的斜杠，在原 HTTPS 站点完成目录探测，鉴权失败时显示 HTTP 状态码。
- Google Drive 和 OneDrive 手动备份失败时可查看具体项目和原因。若只有部分通行密钥无法导出，可重试或确认跳过这些密钥，另存一份加密的部分备份。部分备份仅支持合并恢复，保留云端旧备份。
- Google Drive 自动备份遇到数据不完整时会提示手动重试。相同数据会等到下个备份周期再检查，启用「改动后备份」时，修改相关数据也会触发检查。
- Google Drive、OneDrive 和 WebDAV 重试时会重新检查通行密钥，已恢复可读的密钥会一并备份。新出现的失败项需要再次确认。
- 修复 OneDrive 在图片、附件等数据缺失时仍可能上传并清理旧备份的问题。修正永久备份的加密标识，兼容旧文件名。

### 局域网同步与备份恢复

- 从旧版 ZIP 备份恢复安全笔记、验证器、银行卡和证件时，如果 CSV 缺列、引号损坏或有记录无法读取，Monica 会在写入文件、配置和本地数据前停止替换。合并时仍可恢复可读记录，并在报告中列出失败项。
- 修复旧版 CSV 引号外空格导致密码漏恢复的问题，保留受保护的自定义字段和包含内部标记的普通备注。恢复分类、图标、图片和附件前先检查密码记录。表头缺列、密码记录为空或 JSON 与 CSV 中的登录信息、备注或自定义字段不一致时，停止覆盖。
- 修复部分 Steam 和其他验证器同步到新设备后无法再次备份的问题。接收前会检查旧同步包中的设备专属密文，遇到无法读取的字段时保留原记录。已同步到本机且无法解密的旧记录仍需从可读取的原设备或有效备份恢复。
- 补齐验证器自定义图标和回收站图片的备份。缺少所需文件时，WebDAV 会在上传前停止。修复已归档密码的时间识别，并减少重复恢复和回同步产生的重复笔记与文件夹。

### 编辑与同步界面

- Bitwarden 同步时，若部分远端登录项无法解密，仍可上传能排除重复的其他密码。可能重复的密码会保留在本地。对 NodeWarden 等服务保留旧条目密钥的历史记录，若能验证标题使用了保险库密钥，同步问题会提示密钥不匹配。上传前读取遇到临时断流时会重试一次。
- 可在密码编辑页的「添加内容」中添加或移除多个标签。编辑时可批量粘贴并自动去重。彩色标签显示在列表和详情的「存储信息」中，筛选菜单可同时选择多个标签，并与快捷筛选、文件夹组合使用。KDBX 条目读写原生标签。
- [#220](https://github.com/Monica-Pass/Monica/issues/220) 在 KDBX 密码库列表和详情显示原生标签，支持按标签搜索。新建通行密钥自动添加 Passkey 标签，可在自动填充设置中自定义或清空标题后缀。编辑已有通行密钥时保留原条目的标题和标签。
- [#219](https://github.com/Monica-Pass/Monica/pull/219) 修复从 Bitwarden 或 Vaultwarden 同步后银行卡和证件卡面无法显示的问题。支持其他客户端设置的图片文件名，替换或清除卡面时保留外部普通附件。
- Bitwarden 登录页将服务器和账号信息分组显示，注册和密码提示可在底部面板完成。同步问题可以展开查看，冲突详情分别显示本地和云端版本。
- 选择密码和绑定验证器时，可以按来源、数据库和分组筛选。添加内容可直接滚动查看全部选项。新建 KeePass 分组时，可在高级设置中填写自动输入序列。
- 通行密钥进入和退出多选时，卡片保持原有高度。新面板跟随应用配色与全局截屏保护设置。

### Dock 与 FAB

- 切换底部 Dock 标签时会轻震一次。按下时选中背景呈小圆角，松开后平滑过渡为胶囊形。
- 在「设置 → Dock 与 FAB」中可预览底部导航、长按拖动页面排序，并为每个页面配置主按钮侧边和上方的两个快捷入口。拖动时，展开的配置会平滑收起。通行密钥也可以单独放进 Dock。深色模式下，编辑页背景调亮，展开区域更易辨认。
- 有顶部搜索框的页面可添加「搜索」小 FAB。点放大镜展开顶部搜索，再点叉号清空关键词并收起搜索框。无论搜索按钮放在侧边还是上方，只有它会随键盘滑到右上方，键盘收起时沿原路返回。

### Monica 键盘

- 修复 Android 17 上收起键盘、切换输入法按钮和手势条遮挡底排按键的问题。底部切换区与键盘背景同色，系统图标随背景明暗自动调整。

### MDBX 密码库

- 减少重复刷新时的读取和写入。附件更新中断时保留原文件和关联，重试后再切换到新附件。修复重复别名和并发编辑可能导致列表与原库不一致的问题。
- 重新打开外部 MDBX 库时，核对本地修订和外部文件内容，跳过未变化文件的重复合并与写回。恢复中断的同步后，自动同步和手动同步都会继续写回期间新增的密码，减少首次保存后的等待。
- 开启自动同步后，如果两端同时新增记录，Monica 会在前台继续上传合并结果。遇到短暂断线或部分 WebDAV 网关错误时，会先核对远端再自动重试一次。
- 从密码列表打开提交历史后，返回时直接过渡到列表，消除中途闪现的管理首页。
- 更可靠地保存自动同步开关。已开启自动同步的库在更新或重启后，解锁并回到前台就会继续上传待同步的改动。
- 减少首次同步时重复开库、检查和写入列表的开销。WebDAV 递归目录查询长时间无响应时，提前改用逐层查询。
- WebDAV 同步分批并行读取历史目录，缩短历史记录较多时的等待。同步后分批更新密码列表、核对附件，减少大库反复刷新的次数。
- 加快 MDBX 新建后的自动同步和手动同步。进库预加载与同步不再同时写入同一份列表，密码未变时可复用原密文，并分批核对自定义字段和密码历史。
- 支持递归列目录的 WebDAV 服务可以一次返回 MDBX 同步目录树，减少历史目录较多时的网络往返。加快前台保存后同步，远端目录不完整时回退到逐层检查。
- 修复经典列表加载时偶尔误切回“全部”、导致已选库未触发自动同步的问题。“全部”列表的右上角菜单和搜索栏可手动同步已连接的远程 MDBX 库，有多个库时可选择目标，同名库显示来源路径。
- 新建密码时按需加载附件服务和图标，在后台读取常用账号建议。验证码预览显示时才启动计时，同步图标只在同步进行时旋转。
- 开启自动同步后，解锁、回到前台或重新进入远程库时会主动检查更新。网络故障后重新进入库，可在后台任务等待重试时提前同步。
- 搜索先显示标题、账号等已匹配的记录，再补齐自定义字段的结果。减少同步、列表分组和文件夹计数时的重复读取与计算。
- 修复其他客户端删除未知类型条目后，本地仍保留只读记录的问题。
- 修复部分导入条目因自定义字段为字典或空值、SSH 密钥信息为对象而无法打开详情的问题。
- 新建密码时直接载入所选库和文件夹，按需加载银行卡和笔记，减少从 KeePass 切回 MDBX 后保存时的等待。多凭据详情先显示当前账号，其他账号经原库验证后即可查看，整组核对完成后可编辑或删除。
- 批量导入按条目 ID 查找记录，减少重复加密和附件查询。中断后可更快继续导入，重复导入时复用已保存的条目。修复导入旧版 UUID 记录时可能卡住的问题。
- 从 Bitwarden CSV 等来源导入密码前，Monica 会检查当前设备能否读取目标库和文件夹中的密码，避免导入后只能看到列表、无法查看详情或自动填充。若已有条目受限，详情页会提示使用符合要求的设备，或将原始文件导入新建的 Sky 或 Multi 库。

## English

- Returning from a KDBX entry or editor in the same foreground session shows the latest saved entries immediately. If Monica closes after saving a remote vault on this device but before queuing the upload, it checks the file revision and restores pending edits on unlock or sync.
- Sped up returning to the KDBX list after saving and looking up custom fields. The list reuses the filtered entries for the current revision. Fixed a race that could open the Room database twice during startup.
- Improved responsiveness when returning to the list after saving a password. Quick filters now load as you scroll horizontally, and the initial list needs fewer layout, icon loading and grouping operations. Monica prepares bulk actions on entering selection mode and starts color transitions on cards, favorite buttons and quick filters only when their appearance changes. A progress arc appears immediately during database reads and animates for longer waits.
- After saving a KDBX password, you can use the updated list as soon as you return to the same vault while Monica rechecks the file. KDBX and MDBX sync now keeps the folder path available. A local save confirmation shrinks to a progress icon during sync. Failures and conflicts remain visible with a retry action.
- Sped up history verification when saving to a local external MDBX file. When you return to the list after a long edit, Monica rereads and checks only the new password if it can confirm that this was the only change.
- Reduced the wait for automatic sync after saving to a local external MDBX file. Retries can reuse a verified snapshot when the file is temporarily unavailable. When another copy has changed, buffered writes speed up the history merge.
- Saving passwords to a local external MDBX file is faster in folders with many files. If the file is temporarily unavailable, Monica retries once in the foreground. Diagnostics now include write and readback verification times.
- Fixed the password list showing “not synced” during or immediately after an automatic save to a local external MDBX file. The indicator now tracks the selected vault, and returning to the list shortly after a refresh avoids importing the entire vault again.
- Improved KDBX and MDBX sync over WebDAV, OneDrive and Google Drive. Returning to the list after consecutive KDBX password saves reuses the pending upload. MDBX avoids redundant reads and checks previously uploaded attachments in parallel batches to reduce waiting on vaults with many devices or attachments.
- Reduced waiting between saves on Google Drive. KDBX saves verify the file ID, new version, size and SHA-256 in the upload response. Incomplete responses trigger a metadata check. Monica downloads the vault only if the size or checksum is still missing. Subsequent saves reuse the matching ETag for conditional writes. MDBX groups directory queries and reserves IDs for new folders and the segment file in one request while checking the upload path.
- MDBX resumes pending uploads sooner after unlock by waiting for secure storage to finish starting up. After a dropped connection or a temporary WebDAV gateway error, foreground sync checks what reached the server sooner and sends only missing changes.
- When creating a KDBX file on Google Drive, Monica checks the filename and reserves a file ID in parallel. The first conditional write check creates a temporary file by reserved ID and uses its returned revision. Monica still verifies that Drive rejects stale writes and reads back the test content. The check is valid for the same account across app restarts for up to an hour. A device restart or app update resets it. Each replacement still requires a matching remote revision.
- When you add or edit a password in a remote KeePass vault connected through Monica, you can return to the list once the encrypted working copy is saved on your device. Monica uploads and verifies the file in the background. The list shows pending uploads, sync failures and conflicts.
- Fixed a Steam email activation error that could discard a successfully activated authenticator. Online setup and transfers now save to the local vault only. You can move the authenticator afterward. Monica encrypts and verifies new authenticators before submitting the activation code. If the result is unclear, look for “Pending activation” in the local vault.
- Fixed small text in the common account template editor. Shared input fields now follow the theme, with 16sp text and a 24sp line height by default. [#231](https://github.com/Monica-Pass/Monica/issues/231) · [#232](https://github.com/Monica-Pass/Monica/pull/232)
- Master password, password editor, project credential, template key and cloud backup fields now retain the theme’s font size and line height when displaying left-to-right text. [#233](https://github.com/Monica-Pass/Monica/pull/233)
- When editing an existing bank card, document, or billing address, tapping Save in Customize card face now saves just the face. Save other changes and new entries in the main editor.
- Fixed the lower-right shape on Poster cards being cut off as cards expand or collapse in a stack.
- Reduced work when switching Dock tabs and opening database filters just after unlock. The vault home screen now counts entries across databases in one pass, and the collapsed filter row loads buttons as needed.
- The top bar stays in place as the incoming list slides down when switching Dock tabs. Pull-to-search now settles faster after release.
- Fixed a jump near the top of the screen when dragging down the KeePass database details sheet.
- The MDBX path bar and sync button now match heights and grow together when the status text wraps.
- When you first open an MDBX vault with many passwords, Monica now updates the local password list in batches so the list and sync status are ready sooner.
- Custom Dock FABs and their previews now follow the app’s haptic feedback settings when tapped.
- Swipe up on Accounts and sync in Settings to open the overview without pausing. You can also swipe toward the start edge. Opening and closing provide haptic feedback.
- Dock items now show one rounded rectangle on press and smoothly round out on release. Database filter buttons give haptic feedback and the menu initializes fewer animations when opening.
- The card face editor now updates the number format for brightness, blur and font controls when you switch languages.
- The built-in card face gallery now opens fully expanded. Only the list scrolls, so dragging the panel no longer interferes with taps. Use the close button or Back to exit.
- Tapping a built-in card face turns off automatic matching, updates the preview immediately and gives haptic feedback. Only the final selection is encoded when you save, so switching designs no longer makes the controls flash or shift.
- When choosing a card face or icon from a subscription, use the back arrow or system Back to cancel a pending download or refresh and return to the subscription list.
- Fixed duplicate local authenticators and spurious sync failures when saving a Bitwarden login with a two-step verification code. Editing a bound code opens its login. After a web edit or removal, the authenticator list uses the latest synced revision of that item in the same vault.

- After you unlock Monica, registered KDBX databases reopen with saved credentials. A database you manually lock still requires verification during that app session. Reconnecting to the same path checks the key file contents before reusing a saved copy.
- Saving KDBX edits through the system file picker now takes one fewer full read and still verifies the saved file. Monica rechecks the file before retrying in another write mode and preserves another app’s changes and an encrypted recovery copy if the write fails.
- Locking Monica stops earlier KDBX editors and conflict reviews from writing changes. Unlocking retries failed uploads with local changes and leaves conflicts for review.
- Verify newly created KDBX files on WebDAV and OneDrive before connecting them so a replacement at the same path cannot be registered by mistake.
- Check MDBX read access before saving an authenticator. Editing or deleting an inaccessible authenticator no longer crashes the app. Verified entries left by an earlier save can be moved to trash.
- Show KDBX conflicts where sync was requested. Check file contents before retrying a metadata-only version change and preserve conflicting edits. WebDAV creates use a no-overwrite condition. Check remote contents before uploading a KDBX working copy to detect edits even when the server reuses a version tag. Retry delays now follow server instructions per account and origin, removing the fixed five-minute lockout.
- Reduce Google Drive round trips when creating small KDBX files while retaining read-back verification after creation. Require a remote version for OneDrive updates.
- Resume OneDrive chunk uploads from the ranges returned by the server. Report WebDAV 403 as a permission denial instead of a username or password error.

- When creating or opening a KeePass or MDBX database, you can reuse the WebDAV server and sign-in credentials from full backups. The database location and master password stay separate.

- Removed the partial white highlight when pressing and holding a Dock row to reorder it in Dock & FAB.

- The Steam confirmations, inventory and market menus now let you return to codes and add an account. With local storage and a paired device, you can also start a manual Wi-Fi sync.

- The password page can now stack passwords across sites and apps by matching email addresses or phone numbers in the username, email and phone fields. Manual stacks and Never stack take priority.

- Removed extra space below the code on standard authenticator cards when the unified progress bar is active. Fixed clipping of the account name at large font sizes when both issuer and account are shown. Two-column tiles use less bottom space and align both rows of codes across cards. The next code stays visible at larger font sizes. Settings previews reflect the selected layout. [#227](https://github.com/Monica-Pass/Monica/pull/227)

- In Trusted browsers and apps, grant third-party browsers and apps separate access to software passkeys and USB/NFC security keys. Registration and sign-in show the calling app and website and recheck access after confirmation. Existing grants apply only to security keys. [#225](https://github.com/Monica-Pass/Monica/pull/225)

- Brought Timeline back to the password menu ([#217](https://github.com/Monica-Pass/Monica/issues/217)). Browse a list, month or week and filter by name, vault, event type and date or time. Icons and short names distinguish local, KeePass, MDBX and Bitwarden vaults. You can select vaults with the same name separately. New local login note changes are encrypted in history. Compare versions and restore just the note.

- Fixed a crash on Android 15 and later when unlocking Monica or confirming autofill with biometrics. The prompt now uses the system-provided icon without requesting privileged branding. [#226](https://github.com/Monica-Pass/Monica/pull/226)

- Fixed repeated autofill suggestions and duplicate exclusions when a native field marked as non-autofill regains focus or the form changes on the same screen.
- Steam ([#224](https://github.com/Monica-Pass/Monica/issues/224)) lets you check your session from the codes page and add an optional refresh shortcut in Dock settings. QR and pending logins share a review screen with “Remember this device” off by default. Combine tradable and marketable inventory filters and see CS2 wear values when Steam provides them. Open a trade or security confirmation to review its details, then approve, reject, or close it. Switch accounts and search from the top bar of Confirmations, Inventory and Market. Use the overflow menu to switch pages or refresh. Filter confirmations by type, refresh an empty queue, and review each selected request before approving or rejecting the batch. Changing the inventory query now returns to the first row. Inventory uses equal-sized tiles, and listings show buyer prices and seller proceeds.
- Compact password cards now have expandable color-coded tags. The KeePass icon lines up with the favorite button. Passkeys and verification codes have distinct icons. Expanded password stacks hide drag handles while browsing. To reorder cards, enter selection mode, then press and hold a card and drag it. The first card becomes the cover. Fixed pull-to-search snapping back on the main screen. Search opens as the list settles, and a new drag can interrupt the return. With reduced motion enabled, the list returns immediately.
- Fixed a jump in the floating panel when scrolling up in Accounts and sync. The MDBX creation slider matches the track thickness and wheel size of the password generator. The hue picker also uses the generator’s wheel and haptic feedback.
- Password history groups past versions into cards that expand to reveal the password. Excluded fields, blocked apps and save exclusions each have a dedicated management screen with rules organized by app.
- Switch between classic and layered wallet stacks. On phones, the selected card moves smoothly into place and stays visible while its details load. The title and number move from the exposed edge into place as the card opens, followed by the detail fields. The number stays aligned with the card when pulling down and releasing a standalone detail view. As you pull down, the detail toolbar and fields fade out and the stack toolbar fades in. The card stays above the fields and returns to its stack from where you release it. Overlapping cards show a compact label on the exposed edge. Press and hold a card in layered view to reorder it. Cards hidden by a filter keep their positions.
- Choose a brand, bank card, ticket, number poster, membership badge or sidebar layout. Set automatic matching per card, choose built-in artwork or your own photo, and adjust background brightness, blur, font weight and width. Choose which fields to show and pick built-in artwork directly from the strip or the full gallery. Manual selection turns off automatic matching. The editor always shows the full card. Save layouts with or without an image.
- Fixed an issue that prevented moving billing addresses between local storage and MDBX. Monica verifies the destination record and card image before removing the source.
- Tap an expanded page again in Dock & FAB settings to collapse its shortcuts.
- The wallet now remembers your last quick filter across app restarts, including bank cards, documents, and All.
- Fixed a browser CSV import issue that could put passwords in the username field when the name column was missing. Monica now matches fields by header, uses the URL as the title when needed, and skips rows whose column count differs from the header.
- The vault now shows the password, verification code and passkey from one KDBX entry on a single card. Tap the shield to open the authenticator or the key to view passkey details.
- Browser accessibility fill checks the selected account’s website and stays within the focused form container. Monica withholds suggestions and accessibility fill when it cannot verify the connection scheme.
- Improved Android autofill in embedded web pages. Monica uses the field identified by Android to select the form and skips recognized Cloudflare Turnstile widgets and hidden response fields. Accessibility fill no longer simulates a click after a failed web input write, and browser scans do less repeated work.
### Startup and multi-vault lists

- Reduced repeated loading at startup and when switching Dock tabs. Improved search, grouping, keyboard lists and security analysis for large vaults. Stale search results are discarded when you lock or switch vaults.
- Updated the folder bar in the password and vault lists. Breadcrumbs expand and retract smoothly. Switching folders in the same database keeps the path visible and shows a loading indicator only for longer waits. Sync, batch operations and lock notices share a layout, and the MDBX sync button expands to show activity or errors.
- Simplified login screen layout and indexed bundled icons at build time to reduce resource contention when unlocking.
- The All view now reads API tokens from MDBX vaults in small batches, prioritizing the vault you select. Independent local passwords skip duplicate grouping.
- Reduced repeated attachment and stack queries when refreshing the password list. With many databases, the filter menu now calculates row breaks in the background before you expand it.

### Bitwarden and Vaultwarden security

- Reduced repeated folder lookups during sync. Fixed a crash when a session expired while downloading Bitwarden Sends, preserving the previous encrypted content.
- Fixed new authenticator entries getting stuck when Vaultwarden omits the wrapping key ID. Sync can now match earlier uploads and retry after a timeout before transmission. You can also review and retry unresolved entries in the sync queue. On Android 17, Bitwarden and WebDAV also offer local network permission when a domain connects to an address on the local link, including a global IPv6 address. [#230](https://github.com/Monica-Pass/Monica/issues/230)
- Developer settings now have separate HTTP and self-signed HTTPS switches, both off by default. WebDAV and self-hosted Bitwarden prompt when needed. Verify the fingerprint before trusting a new or changed certificate. Upgrades preserve existing HTTP connections.
- Monica now encrypts account keys, access tokens and refresh tokens on this device with AES-GCM. Unlock Monica after updating to migrate existing records. Restoring an encrypted backup re-encrypts these credentials on the destination device.

### Cloud backups

- Fixed maFile imports that could treat different accounts as one when a placeholder SteamID was present. Import checks for conflicting identities and tokens before replacing an account or losing its session.
- Passkeys now support the new [LibreCaBLE](https://github.com/GN998/LibreCaBLE) package name while retaining compatibility with older versions. Both require the original signing certificate.
- [#223](https://github.com/Monica-Pass/Monica/issues/223) Fixed Android autofill suggesting accounts from unrelated universities. Base-domain matching now uses the Public Suffix List while retaining suggestions across subdomains of the same institution.
- [#215](https://github.com/Monica-Pass/Monica/issues/215#issuecomment-7813324659) Refresh Login Approvals in Steam account details to verify the current session. Network failures are distinguished from expired sessions, and concurrent refreshes cannot overwrite newer local credentials. Inventory now flags stale data after a failed refresh and displays exterior grades supplied by Steam.
- [#221](https://github.com/Monica-Pass/Monica/issues/221) · [PR #222](https://github.com/Monica-Pass/Monica/pull/222) Fixed WebDAV backup connection failures when a Seafile proxy redirects a directory to add a trailing slash. Directory requests preserve the slash and stay on the original HTTPS site. Authentication errors now show the HTTP status code.
- Manual Google Drive and OneDrive backups now show which items failed and why. If only some passkeys cannot be exported, retry or confirm that you want to skip them for this backup. The encrypted partial copy supports merge restore only and keeps older cloud backups.
- If an automatic Google Drive backup is incomplete, you can retry manually. Google Drive checks again at the next scheduled interval or when selected data changes with backup after changes enabled.
- Google Drive, OneDrive, and WebDAV recheck passkeys on retry. Recovered keys are included, and new failures require confirmation.
- Fixed OneDrive uploading and removing older backups when images, attachments, or other data were missing. Permanent encrypted backups now use the correct filename extension, and older names are still recognized.

### Nearby sync and backup restore

- When a legacy ZIP backup contains missing CSV fields, malformed quotes or unreadable records for secure notes, authenticators, bank cards or documents, Monica stops replacement before writing files, settings or local data. Merge restores readable records and lists failures in the report.
- Restoring older CSV backups now accepts spaces outside quotes and preserves protected custom fields and ordinary notes containing metadata markers. Monica checks password records before restoring folders, icons, images and attachments. Monica stops replacement if a password column or record is missing, a record is empty, or the JSON and CSV copies disagree on credentials, notes or custom fields.
- Fixed a problem that prevented some Steam and other authenticator entries from being backed up after sync. Monica checks older transfers for device-specific encrypted fields before merging and preserves unreadable records. Previously synced records that cannot be decrypted still require a readable source device or a valid backup.
- Backups now include uploaded authenticator icons and images in the trash. WebDAV stops before upload if required files are missing. Fixed timestamp handling for archived passwords and reduced duplicate notes and folders after repeated restores and syncs.

### Editing and sync

- When some Bitwarden logins cannot be decrypted, Monica can still upload other passwords after ruling out duplicates. Possible duplicates stay pending locally. For older records on services such as NodeWarden, sync issues now identify titles verified with the vault key when the server retained an item key. An interrupted read before upload is retried once.
- Add or remove multiple tags from Add content in the password editor. Paste several tags at once and duplicates are removed automatically. Color-coded tags appear in the list and in the storage section of password details. Select multiple tags to match all of them alongside quick filters and folders. KDBX entries use native tags.
- [#220](https://github.com/Monica-Pass/Monica/issues/220) KDBX vault lists and details now show native tags, and vault searches match tags. New passkeys receive the Passkey tag and a title suffix you can change or clear in Autofill settings. Editing a passkey preserves the original entry title and tags.
- [#219](https://github.com/Monica-Pass/Monica/pull/219) Fixed missing bank card and document images after Bitwarden or Vaultwarden sync. Monica recognizes image filenames set by other clients and keeps ordinary attachments when you replace or remove a card image.
- Bitwarden groups server and account fields on the sign-in screen. Register or request a password hint in a bottom sheet. Expand sync issues and compare local and cloud versions in separate sections.
- Filter passwords and authenticators by source, database and group. Scroll through all Add content options. Set a default auto-type sequence under advanced options when creating a KeePass group.
- Passkey cards keep their height when entering and leaving multi-select. The new sheets follow the app palette and screenshot protection setting.

### Dock & FAB

- Switching Dock tabs gives a single haptic tap. The indicator takes on smaller corners while pressed and rounds into a pill on release.
- Open Settings → Dock & FAB to preview the bottom bar, press and hold to reorder pages, and choose shortcuts beside and above each page’s main button. The editor collapses smoothly as you drag. You can also add Passkeys directly to the Dock. In dark mode, a lighter background makes expanded sections easier to see.
- On pages with a search bar, add the Search shortcut. Tap the magnifying glass to open search at the top, then tap the X to clear your query and close the bar. From either slot, only the Search button slides to the right edge above the keyboard. It slides back as the keyboard closes.

### Monica keyboard

- On Android 17, the hide button, keyboard switcher and gesture handle now sit below the bottom row of keys. The navigation area matches the keyboard background, with light or dark icons for contrast.

### MDBX vaults

- Reduced repeated reads and writes during refresh. Interrupted attachment updates now keep the previous file and its link until a retry succeeds. Fixed inconsistencies caused by duplicate aliases and concurrent edits.
- Reopening an external MDBX vault now checks the local revision and the file contents to avoid merging and rewriting an unchanged file. After recovering an interrupted sync, both automatic and manual sync continue with passwords saved in the meantime, reducing the wait after the first save.
- With automatic sync enabled, Monica now finishes uploading the merge when two devices add entries at the same time. While the app is in the foreground, it also checks the remote copy and retries once after a brief disconnect or a temporary WebDAV gateway error.
- Returning from commit history to the password list no longer flashes the database manager.
- Monica now saves the automatic sync setting before confirming the change. Vaults with automatic sync enabled resume pending uploads when you unlock the app in the foreground after an update or restart.
- The first sync avoids redundant vault opens, health checks and list updates. If a recursive WebDAV listing stalls, Monica switches to per-directory checks sooner.
- WebDAV sync reads history folders in small parallel batches to reduce delays on vaults with long histories. Monica batches password updates and attachment checks to reduce repeated list refreshes in large vaults.
- Faster automatic and manual MDBX sync after saving. Preloading and sync no longer write to the same list concurrently. Monica can reuse unchanged password ciphertext and checks custom fields and password history in batches.
- MDBX now fetches the sync tree in one request on WebDAV servers that support recursive listings. Foreground saves start syncing sooner, and incomplete listings fall back to per-directory checks.
- Fixed a race that could switch the classic list back to All while loading and skip auto-sync for the selected vault. The All view now offers manual sync from the top-right menu and search bar. Choose a vault when several remote MDBX vaults are connected. Paths distinguish vaults with the same name.
- The new password form loads attachment services and icons on demand and reads account suggestions in the background. The OTP timer runs only while a preview is visible. The sync icon spins only during sync.
- With auto-sync enabled, Monica checks for changes when you unlock the app, return to the foreground, or reopen a remote vault. After a network failure, reopening the vault can start a sync while the background job waits to retry.
- Search shows matches from titles, usernames and other main fields as custom field results load. Sync, list grouping and folder counts reuse more of the work already done.
- Fixed stale read-only records left behind when another client deleted an item of an unknown type.
- Fixed an issue opening imported logins with dictionary or null custom fields, or SSH key data stored as an object.
- The new password form opens with the selected vault and folder and loads cards and notes on demand. Saving takes less time after switching from KeePass to MDBX. When a login has multiple accounts, the selected account appears first. You can view other accounts as the vault verifies them and edit or delete once the full group is verified.
- Bulk imports look up entries by ID and avoid redundant encryption and attachment queries. Interrupted imports resume faster, and retries reuse saved entries. Fixed a hang when importing legacy UUID records.
- Before importing passwords from Bitwarden CSV or other sources, Monica checks whether the device can read passwords in the destination vault and folder. This prevents adding entries that appear in the list but cannot be viewed or used for autofill. For existing restricted entries, Monica suggests using a compatible device or importing the original file into a new Sky or Multi vault.
