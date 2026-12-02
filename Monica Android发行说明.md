# Monica Android 1.0.333 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- 界面缩放可在 90%–130% 之间按 1% 调节。拖动时背景实时预览，松手保存；升级后保留旧设置的实际大小，直到用户主动重新调节。

- 卡包拖动排序时，卡片会轻微抬起，松手后回落。多选时点卡叠箭头，成员卡片会逐步展开或收起。

- 界面缩放的默认 100% 对应旧版的 90%。已调过缩放的用户升级后保留原来的实际大小。

- 堆叠展开、收起和调整界面 DPI 时，应用会在动画期间请求当前分辨率支持的高刷新率。设置卡片随缩放同步调整高度。

- 修复卡包拖动卡叠或单卡时，遇到字段不完整的 MDBX 证件会闪退的问题。排序只更新位置，保存失败时会提示，并重新显示已保存的顺序。

- 编辑已有密码并保存到锁定的 Bitwarden 库时，会提示解锁该账号。解锁后继续保存，取消或输错密码时保留编辑内容。

- 开发者设置里的「实况通知填充」默认关闭。启用系统自动填充并允许通知后，点通知可直接打开 Monica 选择器。通过通知填回原表单还需启用 Monica 无障碍服务；普通系统填充不需要。

- 键盘的密码、验证码和证件列表采用紧凑分组；验证码优先显示账号，窄屏大字号时将码值另起一行；展开条目后突出「立即填充」，其余字段仍可横向滑动选择。

- Monica 键盘细化键帽圆角和字体，26 键采用舒展行距，数字九键与符号保持紧凑间距；首排字母右上角显示 1–0，轻点输入字母、向上滑动输入对应数字，支持无障碍数字操作，密码框仍隐藏按键预览。

- Monica 键盘工具栏内新增临时「最近复制」提示，不增加键盘高度：仅显示两分钟内复制的当前单条文本，点按粘贴或关闭；敏感内容与密码框隐藏预览，过期或键盘隐藏时撤下，不保存剪贴板历史，粘贴或关闭后恢复完整工具栏。

- 「版本与链接」图标使用 M3E 太阳形背景，新增「开源许可证」二级页面，展示主要开源库与资源的版本、作者和许可证；支持搜索、离线阅读完整许可及来源声明，并可打开项目主页。

- 长按进入卡包多选时，卡叠保持收起。点箭头可平滑展开或收起当前卡叠。收起时保留完整封面，仅隐藏底下露出的叠层，复选框在右上角与单卡对齐。卡叠与单卡可混排并互相拖动，退出多选或重新打开后保留顺序；整叠选择、展开和管理入口保留，排序不改变成员与封面。

- 管理卡叠改为 M3E 分组圆角弹窗，支持长按卡片或直接拖动手柄排序，移除上下箭头；拖动时抬起并展开相邻圆角。背景复用检查更新的模糊效果，保存前的排序与移出可取消，支持大字号滚动和无障碍移动。

- 最近打开与常用改为 M3E 连体切换与分组列表，账号使用完整宽度，次数／日期自动换行，空账号不再显示横杠；少量项目和大字号也能滚动，切换列表不保留旧条目，防止连续点击重复打开。日期随应用语言更新，并补齐统计写入失败处理和次数上限保护。

- 选色器改为二维饱和度／亮度色板与竖向彩虹色相条，拖动实时预览；可精确输入或手动复制粘贴色值、选择快捷色板及还原起始颜色。取消／保存固定在底部，无效色值禁止保存，并支持键盘、无障碍调节与大字号滚动。

- 配色微调与自定义五色页面支持整页实时预览：风格、色相、主色和对比度调整即时呈现，选色弹窗同步变色；保存/应用后保留，取消或返回恢复原设置，支持减少动画和大字号。

- 将「OLED 绝对深色」统一更名为「Amoled 模式」，同步外观面板、设置摘要及各语言文案。

- 在密码页进入或退出多选时，单项、项目与折叠堆叠卡保持原来的高度，复选框在同一列对齐。单卡因显示字段增减而改变高度时平滑过渡，开启“减少动画”时直接切换。

- Amoled 模式降低密码堆叠卡、常用卡片和最近列表的亮度，保留纯黑背景与清晰的选中态。

- 配色按组排列，选中时三色色标从圆形平滑变为原生九瓣形，百分比使用太阳形徽章，对比度调节复用生成器的触感滚轮。再次点按已选配色，可预览并调整风格、对比度、反转色相和主色；每套方案单独保存，取消不改变当前主题。

- 六款莫奈配色重新搭配了背景、卡片和强调色：浅色更柔和，夜间保留各幅画的底色，Amoled 保留纯黑背景和带色卡片。配色页预览随当前外观变化。键盘和自动填充窗口也跟随 Amoled 设置。

- 通行密钥登录页采用 Material 3 Expressive 图形提示：确认前静止，验证和登录时随状态变化。支持减少动画、Amoled 深色和大字号滚动。

- 使用通行密钥登录时，按钮会显示“正在验证身份”或“正在登录”。关闭主密码验证弹窗后可以重试；私钥解析与签名移到后台，等待时界面保持响应。

- 主界面切换配色、浅色、深色和 Amoled 时会平滑过渡，配色预览跟随应用外观。配色页进出及底部标签切换支持“减少动画”。

- Android 12 及以上版本的「版本与链接」和更新弹窗在系统跨窗口模糊不可用时也能模糊背景，关闭后恢复清晰。

- Amoled 模式保留纯黑背景，密码库列表、验证器及其他卡片用深灰色分层，更容易辨认。

- 导入通行密钥时，预览和完成页按实际字段列出跳过原因和数量，例如缺少 PRF 种子、Base64 无效、压缩流截断、解压长度不符，或所选库无法保存指定扩展。可无损读取的 Base64、zlib 封装和十进制长度字符串也可导入；同时明确提供空缓冲区和零长度时保留空值。库内保留原始字段，再导出时写成标准 CXF，不改变私钥、种子或 blob 内容。

- 关闭截图保护时，设置中的盾牌和状态说明会显示随主题变化的柔和红色；切换时平滑过渡，开启“减少动画”时立即变色。

- 密码库概览和库内列表可以用账号备注查找密码，同一项目里其他账号的备注也能搜到。补齐库内列表的账单地址备注、回收站的账号备注，以及笔记页与正文分开保存的备注。

- 从 Google 等密码管理器导入通行密钥时，可以选本地库、KeePass 或 MDBX。完整的 PRF（hmac-secret）、credBlob 和 largeBlob 随凭据保存，再通过系统凭据交换导出时保留原字节。选择 Bitwarden 时会明确跳过带这类数据的通行密钥，同批其他可用凭据仍可导入。
- Monica 作为发送方时，即使应用进程尚未启动，也能验证来自系统选择器的接收方；导出仍需解锁并确认。
- 客户端请求 PRF 时，Monica 在用户验证和来源校验后用原凭据计算结果，可继续解开网站迁移前加密的数据。材料不完整或算法不支持的 PRF 凭据和支付凭据会跳过；largeBlob 仍仅读。

## English

- Interface scaling now uses whole 1% steps from 90% to 130%. The background previews changes while dragging; release to save. Previously saved sizes stay unchanged until you adjust them.

- Wallet cards lift during a drag and settle on release. In multi-select, tapping a stack’s arrow gradually reveals or retracts its cards.

- The default 100% interface scale now matches the previous 90% size. If you previously adjusted the scale, your interface keeps its size after updating.

- Stack transitions and interface scaling now request a high refresh rate at the current display resolution while moving. Settings cards resize in sync with the scale transition.

- Fixed a crash when dragging a wallet stack or single card with an incomplete MDBX document in the list. Sorting updates only the position. If saving fails, the wallet shows an error and displays the saved order.

- Saving an existing password to a locked Bitwarden vault now prompts you to unlock that account. Saving resumes after unlock. Canceling or entering an incorrect password keeps your edits.

- Live notification autofill is off by default in Developer settings. With Android autofill and notifications enabled, tap the notification to open the Monica picker directly. Filling the original form from the notification requires Monica’s accessibility service. Ordinary Android autofill does not.

- Keyboard password, authenticator and wallet lists use compact grouped rows. Codes move below the account on narrow layouts with large text. Expanded entries highlight Quick fill and keep individual fields within horizontal reach.

- Monica keyboard refines keycap corners and typography, with wider spacing for letters and compact number/symbol grids. Top-row letters show 1–0 hints: tap for a letter or swipe up for its number. Accessible number actions are available; password fields still hide key previews.

- Monica keyboard now offers a temporary recent-clipboard chip inside the toolbar without increasing keyboard height: tap to paste or dismiss the current single text clip copied within two minutes. Sensitive clips and password fields hide previews; suggestions expire and clear when the keyboard hides. The full toolbar returns after pasting or dismissing; no clipboard history is stored.

- The version dialog uses an M3E sun-shaped icon background and opens a new Open source licenses page with major library/resource versions, authors, searchable credits, offline license texts and attribution notices, and project links.

- Long-pressing to select keeps wallet stacks closed. Tap a stack’s arrow to smoothly expand or collapse it. Closed stacks keep their full cover, hiding only the exposed backplates, with the checkbox aligned to single cards at the top right. Stacks and single cards share a mixed drag order that survives leaving selection and reopening. Group selection, expansion and management remain available; dragging does not change membership or the cover.

- Stack management now uses an M3E grouped dialog with direct handle or long-press dragging instead of up/down arrows. Lifted rows and adjoining corners respond to dragging. The backdrop uses the update dialog blur; order and membership stay in a cancellable draft until Save, with large-text scrolling and accessible move actions.

- Recent & frequent uses connected M3E controls and grouped rows, with full-width account text and wrapping usage metadata. Short lists also scroll at large text sizes; empty identities omit the placeholder. Mode switches remove outgoing rows immediately and repeated taps open only once. Dates follow the app locale; usage writes handle I/O failures and counts saturate safely.

- The color picker now has a two-dimensional saturation/brightness field and vertical rainbow hue strip with live preview. Enter, copy or paste a hex color, use quick swatches, or reset to the opening color. Cancel/Save stay at the bottom; invalid values cannot be saved. Keyboard, accessibility adjustments and large text are supported.

- Palette tuning and custom seed editors preview changes across the whole page immediately, including nested color dialogs. Save/Apply keeps changes; Cancel or Back restores the saved palette. Reduced motion and large text remain supported.

- Rename “OLED Pure Black” to “Amoled mode” in the appearance sheet and settings summary across all languages.

- On the password page, entering or leaving selection keeps entries, projects and collapsed stacks in place. Their checkboxes share one column. Standalone cards resize smoothly when display fields change, or immediately with reduced motion.

- Amoled mode darkens password stacks, wallet card faces and recent rows while preserving the black canvas and selection colors.

- Grouped palette rows show three theme colors. The selected swatch morphs into a native nine-lobed badge; contrast uses a Sunny percentage badge and the generator’s haptic wheel. Select a palette, then tap it again to adjust its style, contrast, hue inversion or primary color. Adjustments are saved per palette; dismissing the editor leaves the active theme unchanged.

- The six Monet palettes now tint the page and its cards as well as the accents. Daylight uses softer colors, night keeps each painting’s hue, and Amoled keeps a black canvas with tinted cards. The picker previews the active appearance. The keyboard and autofill windows also respect the Amoled setting.

- The passkey sign-in screen now uses a shape that animates during verification and sign-in. It stays still with reduced motion; account details and actions can scroll at large text sizes.

- Passkey sign-in now shows readable progress during verification and sign-in. Closing the master password prompt restores the login actions. Key decoding and signing run off the UI thread.

- The main app now transitions between palettes, light, dark and Amoled. The color picker follows the app appearance. Palette navigation and dock switches respect Reduce Animations.

- On Android 12 and later, Version & Links and update dialogs blur the page behind them even when system window blur is unavailable.

- Amoled mode keeps the background pure black and uses distinct dark gray surfaces for vault rows, authenticator cards, and other cards.

- Passkey import now shows the affected field, reason and count in the preview and result. It distinguishes missing PRF seeds, invalid Base64, truncated compressed data, length mismatches and extensions the selected vault cannot store. Alternate Base64, validated zlib streams, quoted decimal sizes and explicitly empty zero-length blobs are accepted. The vault retains the original fields; re-export emits standard CXF without changing the key, seeds or blob contents.

- When screenshot protection is off, its shield and status text use a subtle red suited to the current theme. Colors transition smoothly on toggle, or change immediately with reduced animations.

- Search the vault overview or item list by account remarks, including remarks on another account in the same project. Search also finds billing address remarks in the vault list, account remarks in the recycle bin, and imported remarks stored separately from a note’s body.

- When importing passkeys from Google or another password manager, choose Local, KeePass or MDBX to retain supported PRF, credBlob and largeBlob data. Credential exchange exports preserve the original bytes. Selecting Bitwarden skips those passkeys and still imports other eligible credentials.
- Monica can verify a recipient selected in the system picker even when its own process starts cold. Export still requires authentication and confirmation.
- When a client requests PRF, Monica verifies the user and caller origin and uses the original credential secret, so sites can decrypt previously encrypted data. Incomplete or unsupported PRF material and payment credentials are skipped; largeBlob remains read-only.
