# Monica 密码详情页设计预览工程（Standalone Review）

本工程为独立于生产主工程的 Android Compose（Material 3 Expressive）密码详情页视觉方案评审工具，仅使用虚构只读数据（`example.com` / `acme.example` / 模拟密钥与令牌），不接入真实数据库、认证、同步服务或系统剪贴板。

本目录是单独的 Gradle 根工程，未被 `Monica for Android/settings.gradle` 引用，也没有修改正式应用导航。此轮仅供选择设计，所有复制、连接、发送、归档、删除及保存反馈均为本地演示；验证码、强度、同步状态和时间是固定示例，二维码是视觉占位，不能用于真实扫码配网。Compose 的原生绘图只用于页面图形，不使用 M3E Canvas 或设计草图。

从本目录使用现有 Wrapper 构建：`../../Monica\ for\ Android/gradlew -p . :preview:assembleDebug`。Windows PowerShell 使用 `& '../../Monica for Android/gradlew.bat' -p . :preview:assembleDebug`。需要 Android SDK 37、JDK 17 和项目声明的 Gradle/Compose 依赖。可传 `-PpreviewBuildRoot=D:/MonicaEvidence/password-detail-preview/build` 将构建产物直接写到 D 盘。

---

## 四套视觉设计方向

| `variant` | 名称 | 核心视觉结构与设计意图 | 色彩语言 |
| :---: | --- | --- | --- |
| `0` | **星匣 · Atelier Capsule** | 有机多边形徽章（`Cookie9Sided` / `SoftBurst` / `Pentagon` / `Clover4Leaf` / `Gem`）、双色凭据胶囊（上方账号区 + 下方主色调密文区与分段强度条）、独立暖色 2FA 胶囊、连接式 `ToggleButton` 多账号切换组、外大内小分组圆角卡片，以及底部悬浮胶囊操作栏。 | 温润鸢尾紫 × 陶土暖橙 |
| `1` | **棱镜 · Prism Deck** | 沉浸式顶部色块头图内置官方 `SplitButtonLayout`（主快捷操作 + 下拉菜单）、首屏 2 列 Bento 指标仪表板（验证码 / 强度 / 扫码块 / 到期倒计时 / 活跃度）、横向多账号卡片组、高对比度 1dp 线框技术面板与可折叠手风琴区块；无底部操作栏，垂直阅读视野完整。 | 矿物青灰 × 琥珀金 |
| `2` | **折页 · Folio Sheet** | 饱和钴蓝全宽顶幕（含低透明 `Sunny` 几何水印）无缝叠接 `32dp` 大圆角暖白折页纸面；纸面顶部提供 4 项快捷图标胶囊、底部下划线式多账号页签、去重卡片感的通栏细线编排清单（`01` / `02` / `03` 章节编号），特殊功能以暖色内嵌折页呈现，右下角配经典 `ExtendedFloatingActionButton`。 | 深海钴蓝 × 暖石白纸面 |
| `3` | **密匣 · Obsidian Vault** | 顶部路径面包屑 + 竖向强调条与 `Gem` 几何徽章、可交互横向模块跳转芯片（`FilterChip` 点击平滑滚动定位）、标志性反色暗调 **Cipher Slab 密文舱**（揭示/遮罩双键切换 + 语法高亮明文）、多账号纵向堆叠切换行（支持直复制兄弟账号），以及底部全宽命令栏。 | 森林鼠尾草绿 × 深邃墨曜舱 |

---

## 支持的 8 类只读场景（`scenario`）

所有场景均包含折叠下方的真实扩展信息（自定义字段、关联网址、备注、存储位置与技术档案等），支持深浅色模式、大字号缩放（如 `1.3x` / `1.5x`）与 RTL 镜像布局。

| `scenario` | 场景说明 | 展示亮点 |
| --- | --- | --- |
| `login` | 常规登录凭据（GitForge） | 账号别名、密码语法高亮与强度条、2FA 倒计时、关联网站/应用、自定义字段、修订历史、备注与存储信息 |
| `multi` | 多账号项目（云帆协作空间） | 3 个账号（个人研发 / 租户管理 / 测试只读）实时切换，各自拥有独立密码、2FA、角色标签与所属密码库，共享项目网址与字段 |
| `keepass` | KeePass 原生条目（生产堡垒机总控） | `WorkOps.kdbx` 路径、受保护与普通自定义字段（含 Auto-Type 与 `{REF:...}`）、3 个二进制附件、4 条可展开/点开的修订历史版本、Argon2id 参数与 UUID |
| `bitwarden` | Bitwarden 同步条目（星云财务结算门户） | 文件夹与集合路径、主密码二次确认（Reprompt）标记、4 条不同匹配策略（主机/基础域名/正则/从不）的 URI 列表、隐藏/布尔/联动字段与 Cipher ID |
| `wifi` | 无线网络配置（Studio-5G-Office） | SSID、WPA3-Personal (SAE)、隐藏网络标识、频段与网关信息、密码揭示、内置 Canvas 渲染的 Wi-Fi 二维码预览与全屏二维码弹窗 |
| `api` | API 访问令牌（OpenForge CI 发布令牌） | 提供方与 Production 环境标识、API Base URL、Bearer 令牌掩码/揭示、到期倒计时、权限 Scope 芯片组、cURL 调用示例与 MDBX 存储信息 |
| `ssh` | SSH 密钥对（生产集群部署密钥） | Ed25519 · 256 bit、SHA-256 指纹、OpenSSH 公钥、默认遮罩的 OpenSSH 私钥与私钥口令独立揭示、授权主机与 `~/.ssh/config` 片段 |
| `passkey` | 通行密钥（Example Cloud） | RP 名称与 RP ID、用户标识、使用次数与最近使用时间、可点击的绑定密码卡片、备份/可同步状态、传输方式、Credential ID 与 AAGUID |

---

## 本地交互能力

- **密文显示 / 隐藏**：支持密码、API 令牌、Wi-Fi 密码、SSH 私钥、SSH 口令以及所有受保护自定义字段的独立切换；揭示状态对数字、符号与字母进行差异化着色。
- **收藏切换**：顶部或操作栏实时切换收藏状态并给出本地反馈。
- **多账号切换**：`multi` 场景下四套设计分别以连接按钮组、横向卡片组、折页页签、纵向堆叠行完成无缝切换。
- **折叠与跳转**：附件、修订历史、URI 规则、SSH 主机、WebAuthn 元数据与自定义字段支持平滑展开/收起；`variant=3` 支持顶部芯片平滑滚动定位。
- **底部弹窗（ModalBottomSheet）**：
  - **快速编辑**：可本地编辑标题与备注并实时刷新页面预览。
  - **更多操作**：提供编辑、安全发送、复制摘要、归档、回收站等操作入口。
  - **Wi-Fi 二维码弹窗**：`wifi` 场景支持放大二维码及密码揭示。
  - **历史版本详情弹窗**：点击 `keepass` / `login` / `bitwarden` 的历史修订行可查看变更字段与历史密文快照。
- **纯本地复制反馈**：所有复制动作仅触发底部轻量提示胶囊，不读写系统剪贴板。

---

## 截图自动化启动参数（`PreviewActivity`）

`PreviewActivity` 在 `attachBaseContext` 中固定 `densityDpi = 480` 以在模拟器上获得一致的手机比例，并完整支持 edge-to-edge 状态栏与导航栏安全区。

- **无 `variant` 参数启动**：进入内置评审选择器（可交互切换场景、深浅色、字号倍数、RTL 与 4 套方向）。
- **带 `variant` 参数（`0..3`）启动**：直接全屏渲染目标详情页，**不附带任何预览工具栏**。

| Intent Extra | 类型 | 可选值 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `variant` | `Int` | `0..3`（缺省进入选择器） | 0=星匣，1=棱镜，2=折页，3=密匣 |
| `scenario` | `String` | `login` \| `multi` \| `keepass` \| `bitwarden` \| `wifi` \| `api` \| `ssh` \| `passkey`（默认 `login`） | 预览数据场景 |
| `dark` | `Boolean` | `true` / `false`（默认 `false`） | 深色主题 |
| `fontScale` | `Float` | 默认 `1.0`（支持如 `1.3`, `1.5`） | 字体缩放倍数 |
| `rtl` | `Boolean` | `true` / `false`（默认 `false`） | 从右到左布局 |

### 示例 `adb` 启动命令

```bash
# 直接打开：星匣（variant 0）· KeePass 场景 · 浅色 · 1.0x
adb shell am force-stop design.monica.details.preview20261208
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 0 --es scenario keepass --ez dark false --ef fontScale 1.0 --ez rtl false

# 直接打开：棱镜（variant 1）· 多账号场景 · 深色 · 1.3x 字号
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 1 --es scenario multi --ez dark true --ef fontScale 1.3

# 直接打开：折页（variant 2）· Bitwarden 场景 · 浅色
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 2 --es scenario bitwarden --ez dark false

# 直接打开：密匣（variant 3）· SSH 密钥场景 · 深色
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --ei variant 3 --es scenario ssh --ez dark true
```
