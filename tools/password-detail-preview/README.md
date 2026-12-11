# Monica 密码详情页设计预览工程（Standalone Review）

本工程为独立于生产主工程的 Android Compose（Material 3 Expressive）密码详情页视觉方案评审工具，仅使用虚构只读数据（`example.com` / `acme.example` / 模拟密钥与令牌），不接入真实数据库、认证、同步服务或系统剪贴板。

本目录是单独的 Gradle 根工程，未被 `Monica for Android/settings.gradle` 引用，没有接入正式应用导航或业务逻辑。收藏可切换虚构本地状态；编辑、归档、删除等仅保留预览入口，不写入数据库。早期详情稿中的二维码为占位；独立的 [二维码 / 条形码弹窗](CODE-SHEET.md) 使用可解码的合成码图，两者是独立方案。

从本目录使用现有 Wrapper 构建：`../../Monica\ for\ Android/gradlew -p . :preview:assembleDebug`。Windows PowerShell 使用 `& '../../Monica for Android/gradlew.bat' -p . :preview:assembleDebug`。需要 Android SDK 37、JDK 17 和项目声明的 Gradle/Compose 依赖。可传 `-PpreviewBuildRoot=D:/MonicaEvidence/password-detail-preview/build` 将构建产物直接写到 D 盘。

## Android 自动填充下拉菜单

独立预览使用真实 `RemoteViews` 渲染账号、手动选择和解锁提示行。账号标识是主标题，同名服务作为副标题；账号和「打开 Monica」一起排成无描边的紧凑卡片组。模拟宿主可调整深浅色、宽度、字号与示例场景，点按只更新示例状态。

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.autofilldesign.AutofillDropdownPreviewActivity --ez dark true --ei widthDp 244 --es scenario qq_pair
adb shell am start -n design.monica.details.preview20261208/design.monica.details.autofilldesign.AutofillDropdownPreviewActivity --ez dark true --ei widthDp 244 --es scenario new_password
```

新密码场景单独预览正式版已存在的「生成强密码」建议和确认弹窗。显示、换一个、复制和使用只操作预置示例。

[行布局及示例入口](preview/src/main/java/design/monica/details/autofilldesign)没有接入正式自动填充服务。Android 和 OEM 控制系统弹窗的外框及定位；预览外框用于展示行的尺寸和对比。

## 快速初始化

这一版替换前一稿。页面内容以正式向导为准：欢迎与语言、布局预设、底栏、页面微调、安全与自动填充、导入和准备就绪。默认保留当前布局；只有确认后才应用预设。两个 Bitwarden 风格预设的底栏相同，预览区会分别显示密码库总览和列表，它们都能用于其他类型的数据库。底栏可直接拖动行尾把手；设置入口固定。提交布局后还可以从准备页返回编辑，再直接回到准备页。

在构建时引用正式版的 `AppSettings`、`QuickSetupPreset`、主题代码和字体。六套配色沿用向导原有选项，默认跟随 Android 动态色（Android 12 及以上）。界面和可选项使用纯预览状态；安全、自动填充、导入和 Monica Plus 只说明在正式版会打开的页面。语言可以在中文和英文之间实时预览。

七步共用一个 Material 3 Expressive 图形区。官方形状随步骤变形，页面内容按前进或返回的方向移入和收回，RTL 下自动镜像。预设、底栏和色样的选择也有对应的形状反馈。系统停用动画或传入 `reduceMotion=true` 时，页面和图形直接切换。

安装本工程的 Debug 包后，可直接打开中文浅色方案，或验证窄屏、大字号、深色和再次初始化：

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.quicksetup.QuickSetupPreviewActivity --ei densityDpi 440
adb shell am start -n design.monica.details.preview20261208/design.monica.details.quicksetup.QuickSetupPreviewActivity --ez dark true --ez revisit true --ef fontScale 1.5 --ei densityDpi 520 --ez reduceMotion true
```

预览入口位于 [quicksetup](preview/src/main/java/design/monica/details/quicksetup)，与正式应用的导航、登录、设置和导入分开。正式版首次向导仍在设置主密码之后。接入时需继续使用正式应用的认证、系统状态和导入回调，并补齐新增文案的翻译。预览测试不代表正式版的退出、冷启动续接或自动检查更新已修复。

---

## 原版详情 · 密码展开（`mode=original-detail-motion`）

已决定沿用原版详情布局，星匣整套设计停止接入。这里单独演示密码卡片展开与收起：固定单行掩码、长密码随卡片长高、再次隐藏立即撤下明文，眼睛按钮留在原位。可选 `scenario=multi` 与 `secretLength`，也支持深浅主题、字号、RTL 和减少动画。独立码图预览仍由 `mode=code-sheet` 打开。

[原版详情与转移确认的接入说明](DESIGN-HANDOFF.md)记录了需要保留的范围。

## 密码 / TOTP 触点菜单（`mode=field-menu`）

在同一版原生详情上点密码或 TOTP，比对随触点定位、M3E 进场、原生涟漪与触觉反馈的共用菜单。[使用与接入说明](FIELD-MENU.md)。

## 新建 KeePass 页面过渡动效（`mode=create-motion` + `motionVariant=0|1`）

除上述密码详情页 4 套原稿与 3 套星匣精修外，本工程另提供独立的新建 KeePass 数据库页面进入 / 返回动效评审模式（复现路径：`KeePass 数据库列表 -> 右下 + -> 存储位置底部面板 -> 本地「新建」 -> 创建 KeePass 数据库`），包含可复用的标量阶段动效壳 `KeePassCreateMotionHost` 与两套 M3E 对比方案：

- `motionVariant=0`：**已选／默认 · 升幕展页 · Rising Sheet Morph** — 承接底部来源面板纵向动势升起并舒展顶角（`28dp -> 0dp`），列表退入景深；返回时第 0 帧卸载表单，空白同色层反向回落。
- `motionVariant=1`：历史备选 **横轴深移 · Directional Shared Axis** — 沿水平层级轴（自动镜像 RTL）从尾侧滑入并舒展前缘圆角（`24dp -> 0dp`），列表视差退后并清退前景防叠影；返回时第 0 帧卸载表单，空白同色层向尾侧退场。
- 支持 `--es mode create-motion --ei motionVariant 0|1 --es motionStart manager|sheet`，并共用 `dark`、`fontScale`、`rtl`、`reduceMotion`。底部「创建」按钮保持不可提交状态，不模拟成功，无真实数据库/联网/文件选择/剪贴板操作。
- 详细参数、状态机、安全边界、`testTag` 列表与 `adb` 启动命令见 [`CREATE-MOTION.md`](CREATE-MOTION.md)。

---

## 星匣精修变体（历史稿，`variant=0` + `refinement=0..2`）

以下是「星匣 · Atelier Capsule」原有 3 套精修变体，仅供历史参考；已决定不接入星匣布局和其余交互。未传 `refinement` 时查看星匣原稿（`variant=0`），其余三套原方向（`variant=1..3`）也仅供历史参考。

三套精修严格遵循正式版详情页基础信息流与交互边界，共享以下统一规范：

- **沿用正式版 `ActionStrip`**：三套精修统一使用与生产 `PasswordDetailScreen` 一致的右下悬浮 `ActionStrip`（`56dp` `CircleShape`、`6dp` 阴影、水平 `8dp` 内边距、`4dp` 间距、4 个标准 `48dp` `IconButton`、`tertiaryContainer` / `onTertiaryContainer` 配色）。顺序与图标保持原样：**收藏**（本地虚构切换）、**编辑**（空回调）、**归档**（空回调）、**删除**（`error` 着色、空回调）；无复制/更多按钮，无快速编辑弹窗；内容底部预留滚动空隙。
- **精简头图与去重图标**：顶部只保留一个站点/场景多边形徽章、标题与网址，去掉多余的分类/数量/多库 chip；账号区移除重复大头像圆框，用户名与密码行使用轻量功能图标（`@` / 钥匙）。
- **简洁强度色块**：密码强度只显示等级文字，移除分段长条、熵值、更新时间和左侧装饰竖条。
- **多账号直接纵向列出**：取消横向多账号切换器，按账号顺序直接纵向完整列出每个账号的用户名、密码（各账号独立显隐）及紧邻其后的 TOTP 卡片。
- **密码单行收拢与平滑展开**：隐藏态始终为固定单行圆点（`••••••••`，不随密码长度换行、不泄露长度）；点击显隐按钮时沿用 Bitwarden 设置页真实动效物理参数（空间弹簧 `damping=1.0 / stiffness=410 / threshold=0.001` 单层 `Layout` 高度过渡，内容位移 `-12dp*(1-p)`、缩放 `0.97+0.03*p`、顶起/RTL 感知原点；显隐按钮形变独立使用表现弹簧 `damping=0.78 / stiffness=420`），无嵌套高度动画；隐藏时第 0 帧立即卸载明文（无淡出残留），由空高度平滑收拢至单行，并遵循系统减少动画设置。密码、Wi-Fi 密码、API 令牌、SSH 私钥/口令及全部受保护自定义字段统一适用。
- **TOTP 纯色 M3E 连续变形与 Next 预览**：去掉顶部算法/发行方说明及复制按钮，保留大号当前验证码、低调的 `Next` 下一组虚构码，以及纯色填充的官方 `MaterialShapes` + `Morph` 连续变形倒计时图形（无描边、无水位、无渐变、无附加外圈，中央直立显示剩余秒数）。整张卡片点击触发纯本地复制反馈并对应当前显示码（不读写系统剪贴板）；周期结束时 `Next` 自动成为新当前码并生成下一组不同虚构码，兼容 `1.5x` 大字号排版。

| `refinement` | 名称 | TOTP 纯色变形与位置 | 表面与细节差异 |
| :---: | --- | --- | --- |
| `0` | **星匣 · 左侧形变** (`Atelier Left Morph`) | 左侧 `56dp` 纯色填充连续变形图形（`Sunny → Cookie9Sided → Cookie6Sided → Pentagon → SoftBurst`），右侧大号当前码 + `Next` 预览。 | 标准浅紫背景与柔和卡片层级，显隐与复制按钮固定在密码顶行不随展开跳动。 |
| `1` | **星匣 · 右侧形变** (`Atelier Right Morph`) | 右侧 `56dp` 纯色填充连续变形图形（`Cookie9Sided → Cookie7Sided → Clover4Leaf → Gem`），左侧大号当前码 + `Next` 预览。 | 浅色下采用纯白抬升卡片与无描边柔和密文舱，阅读层级对比更利落。 |
| `2` | **星匣 · 轻盈缩聚** (`Atelier Compact Morph`) | 右侧 `60dp` 纯色填充连续变形图形（`SoftBurst → Cookie9Sided → Cookie6Sided → Clover4Leaf → Pentagon`），随剩余时间轻度缩聚并在周期重置时回弹，左侧大号当前码 + `Next` 预览。 | 密文舱使用柔和色面，取消左侧竖条；密码强度统一为简洁文字色块。 |

---

## 原始四套视觉设计方向（历史参考）

| `variant` | 名称 | 核心视觉结构与设计意图 | 色彩语言 |
| :---: | --- | --- | --- |
| `0` | **星匣 · Atelier Capsule** | 原始首轮星匣稿（未传 `refinement` 时展示）。 | 温润鸢尾紫 × 陶土暖橙 |
| `1` | **棱镜 · Prism Deck** | 首轮历史参考稿。 | 矿物青灰 × 琥珀金 |
| `2` | **折页 · Folio Sheet** | 首轮历史参考稿。 | 深海钴蓝 × 暖石白纸面 |
| `3` | **密匣 · Obsidian Vault** | 首轮历史参考稿。 | 森林鼠尾草绿 × 深邃墨曜舱 |

---

## 支持的 8 类只读场景（`scenario`）

所有场景均包含折叠下方的真实扩展信息（自定义字段、关联网址、备注、存储位置与技术档案等），支持深浅色模式、大字号缩放（如 `1.3x` / `1.5x`）与 RTL 镜像布局。

| `scenario` | 场景说明 | 展示亮点 |
| --- | --- | --- |
| `login` | 常规登录凭据（GitForge） | 账号别名、密码语法高亮与强度条、2FA 倒计时、关联网站/应用、自定义字段、修订历史、备注与存储信息 |
| `multi` | 多账号项目（云帆协作空间） | 3 个账号（个人研发 / 租户管理 / 测试只读）纵向直接列出，各自拥有独立显隐密码、紧邻 TOTP 与所属密码库，共享项目网址与字段 |
| `keepass` | KeePass 原生条目（生产堡垒机总控） | `WorkOps.kdbx` 路径、受保护与普通自定义字段（含 Auto-Type 与 `{REF:...}`）、3 个二进制附件、4 条可展开/点开的修订历史版本、Argon2id 参数与 UUID |
| `bitwarden` | Bitwarden 同步条目（星云财务结算门户） | 文件夹与集合路径、主密码二次确认（Reprompt）标记、4 条不同匹配策略（主机/基础域名/正则/从不）的 URI 列表、隐藏/布尔/联动字段与 Cipher ID |
| `wifi` | 无线网络配置（Studio-5G-Office） | SSID、WPA3-Personal (SAE)、隐藏网络标识、频段与网关信息、密码揭示、内置 Canvas 渲染的 Wi-Fi 二维码预览与二维码弹窗 |
| `api` | API 访问令牌（OpenForge CI 发布令牌） | 提供方与 Production 环境标识、API Base URL、Bearer 令牌掩码/揭示、到期倒计时、权限 Scope 芯片组、cURL 调用示例与 MDBX 存储信息 |
| `ssh` | SSH 密钥对（生产集群部署密钥） | Ed25519 · 256 bit、SHA-256 指纹、OpenSSH 公钥、默认单行遮罩的 OpenSSH 私钥与私钥口令独立揭示、授权主机与 `~/.ssh/config` 片段 |
| `passkey` | 通行密钥（Example Cloud） | RP 名称与 RP ID、用户标识、使用次数与最近使用时间、可点击的绑定密码卡片、备份/可同步状态、传输方式、Credential ID 与 AAGUID |

---

## 本地交互范围

- **密文显示 / 隐藏**：支持密码、API 令牌、Wi-Fi 密码、SSH 私钥、SSH 口令以及所有受保护自定义字段的独立切换；揭示状态对数字、符号与字母进行差异化着色。
- **收藏切换**：右下 `ActionStrip` 收藏图标可切换本地虚构收藏状态并给出本地反馈。
- **未接入业务的操作入口**：编辑、归档、删除仅保留正式版入口外观，点击为空预览回调，不弹窗、不修改数据，也不伪造完成提示（所有正式编辑、归档、删除与同步业务均未接入）。
- **折叠与只读详情弹窗**：附件、修订历史、URI 规则、SSH 主机、WebAuthn 元数据与自定义字段支持平滑展开/收起；`wifi` 场景支持查看二维码占位弹窗，历史修订行支持查看只读版本详情弹窗。
- **纯本地复制反馈**：字段复制与 TOTP 整卡点击仅触发底部轻量提示胶囊，不读写系统剪贴板。

---

## 截图自动化启动参数（`PreviewActivity`）

`PreviewActivity` 在 `attachBaseContext` 中固定 `densityDpi = 480` 以在模拟器上获得一致的手机比例，并完整支持 edge-to-edge 状态栏与导航栏安全区。

- **无 `variant` / `refinement` 参数启动**：进入内置评审选择器（可交互切换场景、深浅色、字号倍数、RTL、密码长度与 3 套星匣精修）。
- **带 `variant` / `refinement` 参数启动**：直接全屏渲染目标详情页，**不附带任何预览工具栏**。

| Intent Extra | 类型 | 可选值 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `variant` | `Int` | `0..3`（缺省进入选择器；传 `refinement` 时自动指向 `0`） | 0=星匣，1=棱镜，2=折页，3=密匣 |
| `refinement` | `Int` | `0..2`（可选；缺省保持星匣原稿） | 0=左侧形变，1=右侧形变，2=轻盈缩聚（仅作用于星匣） |
| `scenario` | `String` | `login` \| `multi` \| `keepass` \| `bitwarden` \| `wifi` \| `api` \| `ssh` \| `passkey`（默认 `login`） | 预览数据场景 |
| `dark` | `Boolean` | `true` / `false`（默认 `false`） | 深色主题 |
| `fontScale` | `Float` | 默认 `1.0`（支持如 `1.3`, `1.5`） | 字体缩放倍数 |
| `rtl` | `Boolean` | `true` / `false`（默认 `false`） | 从右到左布局 |
| `secretLength` | `Int` | `0`（默认原 fixture）或 `1..512`（如 `8`, `32`, `128`） | `>0` 时将当前场景密码/口令替换为对应长度的确定性虚构可读串（含大小写字母、数字与符号） |
| `countdownStart` | `Int` | `1..30`（默认 `19`） | TOTP 实时倒计时初始剩余秒数，按真实时间递减并在周期结束重置为 `30` |
| `reduceMotion` | `Boolean` | `true` / `false`（默认 `false`） | 预览专用减少动画开关，与系统 `ValueAnimator.areAnimatorsEnabled()` 共同生效 |
| `revealSecret` | `Boolean` | `true` / `false`（默认 `false`） | 预览专用参数，`true` 时启动即展开主密文字段（默认收拢单行） |

### 自动化验证 Compose `testTag`（界面不可见，已开启 `testTagsAsResourceId = true`）

- `atelier_secret_container`：主密文舱容器（高度展开/收拢观测目标）
- `atelier_secret_text`：主密文文本（隐藏态为单行固定圆点，展开态为完整明文）
- `atelier_secret_toggle`：主密文显隐切换按钮
- `atelier_secret_copy`：主密文复制按钮
- `atelier_totp_card` / `atelier_totp_morph` / `atelier_totp_countdown` / `atelier_totp_code` / `atelier_totp_next`：TOTP 整卡、纯色变形图形容器、倒计时秒数、当前虚构验证码与 `Next` 下一组虚构码文本
- 多账号场景（`multi`）：第 1 个账号（`yf-dev`）保持上述基础 `testTag`，其余账号附加 `_<accountId>` 后缀（如 `atelier_secret_toggle_yf-admin`、`atelier_totp_code_yf-admin`、`atelier_totp_next_yf-admin`、`atelier_secret_text_yf-qa`）
- `atelier_action_bar` / `atelier_action_favorite` / `atelier_action_edit` / `atelier_action_archive` / `atelier_action_delete`：原版 `ActionStrip` 容器及收藏、编辑、归档、删除四个按钮
- `atelier_cf_text_<id>` / `atelier_cf_toggle_<id>`：受保护自定义字段文本与显隐按钮

### 示例 `adb` 启动命令

```bash
# 星匣精修 0（左侧形变）· 128 位长密码 · 1.5x 字号 · TOTP 初始 5 秒（便于观察周期重置）
adb shell am force-stop design.monica.details.preview20261208
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 0 --ei refinement 0 --es scenario login --ez dark false --ef fontScale 1.5 --ei secretLength 128 --ei countdownStart 5

# 星匣精修 1（右侧形变）· 多账号场景 · 深色 · 32 位密码
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 0 --ei refinement 1 --es scenario multi --ez dark true --ei secretLength 32 --ei countdownStart 19

# 星匣精修 2（轻盈缩聚）· KeePass 场景 · 浅色 · 减少动画模式
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 0 --ei refinement 2 --es scenario keepass --ez dark false --ez reduceMotion true

# 直接打开：星匣原稿（variant 0，不传 refinement）· KeePass 场景
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 0 --es scenario keepass --ez dark false --ef fontScale 1.0 --ez rtl false
```

## 新建表单与 Tiga 动效补充

最新独立预览新增 `mode=vault-form-motion`、`formKind=keepass|mdbx`：KeePass 高级加密选项与 MDBX 解锁方式平滑展开，以及 Tiga 连续滑动、整卡配色、跨档触觉与星光闪烁。见 [设计说明](VAULT-FORM-MOTION.md) 和 [验证记录](VERIFICATION-VAULT-FORM-MOTION.md)。本地原生录像评审页为 http://127.0.0.1:8793/index.html，仍未接入正式软件。
