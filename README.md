<h1 align="center">Monica 本地密码库</h1>

<div align="center">

**中文** | [English](README_EN.md) | [日本語](README_JA.md) | [Tiếng Việt](README_VI.md) | [Русский](README_RU.md) | [黑羽川](彩蛋语言备份/README_Nya.md)

<img src="image/themepng.png" alt="Monica App Icon" width="420" />

<p><strong>聚合 Bitwarden 与 KeePass 的本地优先密码库</strong></p>
<p>Android · Local Vault · TOTP · WebDAV Backup</p>

[![Android 8.0+](image/badges/android-8.svg)](#getting-started) [![Kotlin](image/badges/kotlin.svg)](#getting-started) [![GPL-3.0](https://ziadoua.github.io/m3-Markdown-Badges/badges/LicenceGPLv3/licencegplv32.svg)](LICENSE) [![Stars](https://m3-markdown-badges.vercel.app/stars/1/3/Monica-Pass/Monica)](https://github.com/Monica-Pass/Monica/stargazers) [![Issues](https://m3-markdown-badges.vercel.app/issues/1/2/Monica-Pass/Monica)](https://github.com/Monica-Pass/Monica/issues)

<a href="https://github.com/Monica-Pass/Monica/releases"><img src="image/badges/release.svg" alt="Release" height="24" /></a> <a href="https://github.com/Monica-Pass/Monica/releases"><img src="image/badges/downloads.svg" alt="Downloads" height="24" /></a>

<a href="https://t.me/+IZUDLL-vWOA1Y2U1"><img src="image/badges/telegram-monica.svg" alt="Telegram" height="24" /></a> <a href="https://qm.qq.com/q/2vTdTkHV3u"><img src="image/badges/qq-group.svg" alt="QQ 1087865010" height="24" /></a>

<p align="center">
  <a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/afdian-joyinjoester.svg" alt="Afdian" height="24" /></a>
  <a href="https://ko-fi.com/joyinjoester"><img src="image/badges/kofi-support.svg" alt="Ko-fi" height="24" /></a>
  <a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/paypal-support.svg" alt="PayPal" height="24" /></a>
  <a href="https://liberapay.com/JoyinJoester"><img src="image/badges/liberapay-eur.svg" alt="Liberapay" height="24" /></a>
</p>

<a href="https://trendshift.io/repositories/27059"><img src="https://trendshift.io/api/badge/repositories/27059" alt="Monica | Trendshift" width="250" height="55" /></a>

[使用文档](https://monica-pass.github.io/MonicaDocs/) · [赞助与支持](#support) · [快速开始](#getting-started) · [通行密钥](#passkeys) · [开发指南](#development) · [社区与支持](#community) · [致谢与来源](#credits) · [贡献者](#contributors)

</div>

Monica 是一个聚合 **Bitwarden** 与 **KeePass** 的本地密码库（Local Vault）。
它以本地存储优先为核心，帮助你在 Android 设备上统一管理账号密码、2FA、私密笔记与敏感附件。

官网入口: https://monica-pass.github.io/MonicaDocs/

---

> [!IMPORTANT]
> **Android 密钥环境与备份**：在已有数据的设备上使用或切换 OMK / OhMyKeymint、Keystore / KeyMint 替换模块，或刷机、迁移系统前，请先导出独立的加密备份，并在不覆盖原库的环境中验证恢复。仅记住主密码或复制应用数据目录，不能保证所有历史数据都能在密钥环境变化后解密。
>
> 1.0.331 增加需原主密码和明确确认的独立恢复路径：已有恢复材料有效时，即使 Android Keystore 不可用，也可恢复原 MDK 和加密配置。正常使用不自动切换后端，原文件与系统 alias 保留。它不补造永久丢失的旧密钥，也不代表硬件绑定项目或未迁移历史数据已全部可恢复。
>
> 若已出现读取失败，请保留原应用数据与恢复材料，避免清除数据、卸载应用或重建密钥。说明与处理边界见[Android 密钥环境与数据恢复](Monica%20for%20Android/docs/security/keystore-environment.md)。

<a id="getting-started"></a>

## 快速开始

1. 在 [Releases](https://github.com/Monica-Pass/Monica/releases) 下载适合设备的 APK。大多数新手机可选 `arm64-v8a`。
2. 在 **Android 8.0 或更高版本**上安装 Monica，首次打开时设置主密码。本地使用无需注册云账号。
3. 如需自动填充，打开 Monica 的 **设置 → 自动填充与通行密钥**，按提示启用系统自动填充服务。

### 密码库与同步

- **本地使用**　管理登录信息、银行卡、身份信息、私密笔记和附件，也能生成 TOTP 动态验证码。
- **已有密码库**　可连接 Bitwarden 账号并同步，或直接打开和编辑 KeePass（`.kdbx`）与 Monica（`.mdbx`）数据库。
- **备份与传输**　可通过 WebDAV 备份或同步远端库，也可与已配对的设备在局域网内传输数据。普通版还支持 OneDrive 和 Google 云端硬盘。

<a id="passkeys"></a>

### 通行密钥（Android 14 及以上）

在 Monica 的 **设置 → 自动填充与通行密钥 → 通行密钥和密码设置** 中打开系统设置，启用 Monica。随后在支持通行密钥的网站或应用中发起创建或登录，按系统提示选择 Monica。

**小米 HyperOS 兼容性**　部分旧版国行 HyperOS 会隐藏第三方密码管理器的设置入口，或将首选服务重置为小米密码管理器。这会影响包括 Monica 在内的第三方密码管理器，导致创建通行密钥或登录时无法选择它们。

2026 年 12 月 17 日开始推送的[国行 HyperOS 4 第二期 Beta（OS4.0.100.1）](https://www.sina.cn/news/detail/5377141408533680.html) 已支持第三方密码管理器在身份验证后自动填充通行密钥。请先检查系统更新，更新后确认 Monica 仍已启用。能否创建新通行密钥还取决于机型、系统版本和发起请求的应用或浏览器。

旧版系统若仍无法选择第三方服务，已取得 root 权限并安装兼容框架的用户可参考社区模块 [HyperMonica](https://github.com/Wuming155/HyperMonica)。

---

## Android 版本重点

### 核心功能

- 默认的本地密码库使用字段级加密保护密码等敏感内容，具体范围见下方安全模型。
- 聚合导入: 支持 KeePass 数据迁移与 Bitwarden 兼容接入。
- 智能检索: 按标题、域名、标签快速定位凭据。
- 生物识别解锁: 使用系统级生物识别能力提升安全与可用性。
- TOTP 管理: 统一存储并生成动态验证码。

### 实现说明

- UI 层: Jetpack Compose + Material 3 Expressive + Navigation Compose。
- 数据层: Room（`PasswordDatabase`）+ DAO + Repository，并接入原生 KDBX 与 MDBX 存储。
- 并发模型: Kotlin Coroutines + Flow。
- 依赖装配: 通过构造函数、工厂及应用入口显式传递依赖。
- 安全能力: Android Keystore、EncryptedSharedPreferences、BiometricPrompt。
- 同步任务: WorkManager（`AutoBackupWorker`）用于自动 WebDAV 备份。
- 协议与集成: Retrofit + OkHttp（Bitwarden API）、kotpass（KeePass）、sardine-android（WebDAV）。

### 安全模型

- 本地敏感字段使用 AES-256-GCM。Room 数据库采用字段加密，标题、网址、用户名等元数据不保证全部加密；这不是整库加密。
- 本地主密码校验与 MDK 密码包装密钥使用 PBKDF2-HMAC-SHA256／600,000 次。无 KDF 元数据的历史 100,000 次凭据在原密码验证成功后升级，保留原 MDK 与记录密文；本地 Argon2id 标记和未知参数拒绝读取。Bitwarden、KDBX、MDBX 的格式与 KDF 分别处理。
- 便携加密备份：兼容 V1 使用 PBKDF2-HMAC-SHA256／100,000 次，增强 V2 使用 600,000 次；备份格式与本地主密码保护分别处理。
- 主密码找回：安全问题答案加本次系统锁屏凭据确认（Android 11+），一次性授权在取消、后台或锁定时撤销。新答案采用随机盐与 600,000 次 PBKDF2-HMAC-SHA256，旧 SHA-256 答案和备份保留兼容；尝试次数跨页面和进程重启保留。
- Bitwarden、KeePass 与 MDBX: 使用各自格式和配置规定的加密及密钥派生方式。
- 本地保护: 主密码哈希与安全配置由本地安全组件管理。
- 本地使用无需云账号，但应用声明网络权限。除配置的同步、备份与更新外，网站图标可向 Google S2 发送域名，泄露检查向 Pwned Passwords 发送 SHA-1 摘要前 5 位；显示页面或自动任务也可能联网。

---

<a id="support"></a>

## 赞助与支持

如果 Monica 对你有帮助，欢迎支持持续开发与安全投入。

<div align="center">
<a href="image/support_author.jpg"><img src="image/support_author.webp" alt="微信和支付宝赞助二维码" width="320"/></a>
<br/>
<sub>微信 / 支付宝扫码支持</sub>
</div>

<br/>

<div align="center">
<a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/pay-afdian.svg" alt="爱发电 / Afdian" height="48" /></a>&nbsp;&nbsp;
<a href="https://ko-fi.com/joyinjoester"><img src="image/badges/pay-kofi.svg" alt="Ko-fi" height="48" /></a>
<br />
<a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/pay-paypal.svg" alt="PayPal" height="48" /></a>&nbsp;&nbsp;
<a href="https://liberapay.com/JoyinJoester"><img src="image/badges/pay-liberapay.svg" alt="Liberapay" height="48" /></a>
</div>

你的支持将优先用于:

- 安全审计与加密方案强化。

- Android 体验优化与稳定性改进。

- 跨端功能统一与文档维护。

<!-- afdian-sponsors:start -->
### 爱发电鸣谢

感谢每一位支持 Monica 的朋友！

**本月打赏金额：¥0.00**

<table>
<tbody>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="1503384107"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="1503384107" width="56" height="56" /></a><br /><sub>1503384107<br />¥180.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="半夏微凉"><img src="https://pic1.afdiancdn.com/user/0eb2c0400a4511edac4a52540025c377/avatar/d97d62fbb2aa4fc296e8dabeae4be5de_w600_h600_s58.jpeg" alt="半夏微凉" width="56" height="56" /></a><br /><sub>半夏微凉<br />¥50.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="名字太长会有傻子跟着念吗"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="名字太长会有傻子跟着念吗" width="56" height="56" /></a><br /><sub>名字太长会有傻子跟着念吗<br />¥50.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="ToTxT"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="ToTxT" width="56" height="56" /></a><br /><sub>ToTxT<br />¥30.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="一生"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="一生" width="56" height="56" /></a><br /><sub>一生<br />¥30.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="lingtsuki"><img src="https://pic1.afdiancdn.com/user/fd7a69c6e64c11f0b3cb52540025c377/avatar/2ac045dc27e1ff6d3a986ec66d360a90_w1254_h1254_s1220.png" alt="lingtsuki" width="56" height="56" /></a><br /><sub>lingtsuki<br />¥25.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="LINGYU"><img src="https://pic1.afdiancdn.com/user/9b2ca6aaeb7411ee86205254001e7c00/avatar/87235f32a3abe937aefcc697a2a1eca2_w1050_h992_s239.jpg.gif" alt="LINGYU" width="56" height="56" /></a><br /><sub>LINGYU<br />¥20.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="洛初"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/a3a8b7f7e037e52e0ce6a9251964a78c_w132_h132_s7.jpeg" alt="洛初" width="56" height="56" /></a><br /><sub>洛初<br />¥15.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="江上渔者"><img src="https://pic1.afdiancdn.com/user/2f4196b6677111efbb0e5254001e7c00/avatar/4cdd26de31c6e057d3e56027abbba5b6_w1080_h1080_s224.jpeg" alt="江上渔者" width="56" height="56" /></a><br /><sub>江上渔者<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="."><img src="https://pic1.afdiancdn.com/user/user_upload_osl/af9876f746cd872842e5c95bf7cca733_w132_h132_s3.jpeg" alt="." width="56" height="56" /></a><br /><sub>.<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_7fd8c"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_7fd8c" width="56" height="56" /></a><br /><sub>爱发电用户_7fd8c<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="MoMo"><img src="https://pic1.afdiancdn.com/user/d5b4c84e1b1f11eb8bfe52540025c377/avatar/fc5269878b539aa923d6baf58afa7c5a_w496_h496_s20.jpeg" alt="MoMo" width="56" height="56" /></a><br /><sub>MoMo<br />¥10.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="langmang pomeng"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-yellow.png" alt="langmang pomeng" width="56" height="56" /></a><br /><sub>langmang pomeng<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="toG"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="toG" width="56" height="56" /></a><br /><sub>toG<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Memory15"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png" alt="Memory15" width="56" height="56" /></a><br /><sub>Memory15<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_70c34"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_70c34" width="56" height="56" /></a><br /><sub>爱发电用户_70c34<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="NovaX"><img src="https://pic1.afdiancdn.com/user/3a5c1cfc25b611f09aa55254001e7c00/avatar/6a9c4406d861193c64fbff10c741fddf_w2400_h2400_s2296.jpeg" alt="NovaX" width="56" height="56" /></a><br /><sub>NovaX<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_rywF"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="爱发电用户_rywF" width="56" height="56" /></a><br /><sub>爱发电用户_rywF<br />¥10.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="御坂07833号"><img src="https://pic1.afdiancdn.com/user/e40f486c7bb911ee8ca25254001e7c00/avatar/f4c8da76d80fd5a7cd276f6b5d7a6a54_w300_h300_s61.jpeg" alt="御坂07833号" width="56" height="56" /></a><br /><sub>御坂07833号<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="PVPWHGAME"><img src="https://pic1.afdiancdn.com/user/f110cee48d8611ee87e25254001e7c00/avatar/cfce45089c0692e2484d603e035a17be_w1720_h3728_s783.jpeg" alt="PVPWHGAME" width="56" height="56" /></a><br /><sub>PVPWHGAME<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_ff493"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_ff493" width="56" height="56" /></a><br /><sub>爱发电用户_ff493<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_a991e"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_a991e" width="56" height="56" /></a><br /><sub>爱发电用户_a991e<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_U9rq"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="爱发电用户_U9rq" width="56" height="56" /></a><br /><sub>爱发电用户_U9rq<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="不二"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png" alt="不二" width="56" height="56" /></a><br /><sub>不二<br />¥10.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_edaa4"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_edaa4" width="56" height="56" /></a><br /><sub>爱发电用户_edaa4<br />¥10.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_VYtU"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-yellow.png" alt="爱发电用户_VYtU" width="56" height="56" /></a><br /><sub>爱发电用户_VYtU<br />¥6.66</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_e928c"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_e928c" width="56" height="56" /></a><br /><sub>爱发电用户_e928c<br />¥6.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_ECca"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="爱发电用户_ECca" width="56" height="56" /></a><br /><sub>爱发电用户_ECca<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="雾里吖"><img src="https://pic1.afdiancdn.com/user/91791684625e11edadcd52540025c377/avatar/f571594cbec9beb8bf70a48fa4b00bee_w1290_h1290_s126.jpeg" alt="雾里吖" width="56" height="56" /></a><br /><sub>雾里吖<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_2a627"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_2a627" width="56" height="56" /></a><br /><sub>爱发电用户_2a627<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_f8b8d"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_f8b8d" width="56" height="56" /></a><br /><sub>爱发电用户_f8b8d<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="lxtli"><img src="https://pic1.afdiancdn.com/user/96ddfd063a5a11eca39452540025c377/avatar/1939d04e1051bfcf28406a616b91b402_w502_h837_s86.jpg" alt="lxtli" width="56" height="56" /></a><br /><sub>lxtli<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_UKW6"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-yellow.png" alt="爱发电用户_UKW6" width="56" height="56" /></a><br /><sub>爱发电用户_UKW6<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_af47d"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_af47d" width="56" height="56" /></a><br /><sub>爱发电用户_af47d<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_940ae"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_940ae" width="56" height="56" /></a><br /><sub>爱发电用户_940ae<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="shenzuxiaodao"><img src="https://pic1.afdiancdn.com/user/126529389d7c11ed937752540025c377/avatar/a3a62d5f4ebd5c2364006b433c364667_w1080_h1080_s57.jpeg" alt="shenzuxiaodao" width="56" height="56" /></a><br /><sub>shenzuxiaodao<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_RTEh"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="爱发电用户_RTEh" width="56" height="56" /></a><br /><sub>爱发电用户_RTEh<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="tian1326"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="tian1326" width="56" height="56" /></a><br /><sub>tian1326<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_1d5c4"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_1d5c4" width="56" height="56" /></a><br /><sub>爱发电用户_1d5c4<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="落"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="落" width="56" height="56" /></a><br /><sub>落<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="LT5S"><img src="https://pic1.afdiancdn.com/user/7e5bd1924bf211ebaa9852540025c377/avatar/70ee13a68dd2f1e6f67e3995331a3756_w480_h480_s43.jpeg" alt="LT5S" width="56" height="56" /></a><br /><sub>LT5S<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_a14a1"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_a14a1" width="56" height="56" /></a><br /><sub>爱发电用户_a14a1<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Vertin!"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/4ce9a4ab2fd4d18d0b49688d5350dd24_w132_h132_s6.jpeg" alt="Vertin!" width="56" height="56" /></a><br /><sub>Vertin!<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_ea390"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_ea390" width="56" height="56" /></a><br /><sub>爱发电用户_ea390<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Hin"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/34b11be94098b8a19923aa079c46f950_w132_h132_s7.jpeg" alt="Hin" width="56" height="56" /></a><br /><sub>Hin<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_f85f8"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_f85f8" width="56" height="56" /></a><br /><sub>爱发电用户_f85f8<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Alans1gn"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/d41029b165b34595e03af059525aa46b_w132_h132_s2.jpeg" alt="Alans1gn" width="56" height="56" /></a><br /><sub>Alans1gn<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Eamon"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/daeeb8c01a8c86e1585871643c64cbc0_w100_h100_s3.jpeg" alt="Eamon" width="56" height="56" /></a><br /><sub>Eamon<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="哇哦"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="哇哦" width="56" height="56" /></a><br /><sub>哇哦<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_xj7t"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-blue.png" alt="爱发电用户_xj7t" width="56" height="56" /></a><br /><sub>爱发电用户_xj7t<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Kiana Kaslana"><img src="https://pic1.afdiancdn.com/user/2a8bae681b3211eeb37b5254001e7c00/avatar/94a9bb340fed621cd44360a8b1fdb7d6_w1198_h981_s797.png" alt="Kiana Kaslana" width="56" height="56" /></a><br /><sub>Kiana Kaslana<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="海之南"><img src="https://pic1.afdiancdn.com/user/8a041df8860411edb23752540025c377/avatar/dad5974d3fca49d1aca5835d6818ea98_w2064_h2016_s3434.png" alt="海之南" width="56" height="56" /></a><br /><sub>海之南<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="重逢海风"><img src="https://pic1.afdiancdn.com/user/886243ac044b11edad3752540025c377/avatar/f50842fe3af48d89f4dfe2b95e2a4c66_w690_h647_s46.jpg" alt="重逢海风" width="56" height="56" /></a><br /><sub>重逢海风<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="yagaojun"><img src="https://pic1.afdiancdn.com/user/b3c6a738350e11ed8f3752540025c377/avatar/2322f1ee3d40356f3d97a4e93d0b4bb2_w1080_h1080_s91.jpeg" alt="yagaojun" width="56" height="56" /></a><br /><sub>yagaojun<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="可恶"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="可恶" width="56" height="56" /></a><br /><sub>可恶<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_97324"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_97324" width="56" height="56" /></a><br /><sub>爱发电用户_97324<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Jursin"><img src="https://pic1.afdiancdn.com/user/user_upload_osl/34d612b1c80939392ab74bae307ae41a_w132_h132_s6.jpeg" alt="Jursin" width="56" height="56" /></a><br /><sub>Jursin<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Memories white"><img src="https://pic1.afdiancdn.com/user/152f9a2c797011eba47252540025c377/avatar/505d7046fd33ebae8ff1af167177ef20_w800_h800_s409.jpeg" alt="Memories white" width="56" height="56" /></a><br /><sub>Memories white<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_hAKP"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png" alt="爱发电用户_hAKP" width="56" height="56" /></a><br /><sub>爱发电用户_hAKP<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="森王"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-orange.png" alt="森王" width="56" height="56" /></a><br /><sub>森王<br />¥5.00</sub></td></tr>
<tr><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_43357"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_43357" width="56" height="56" /></a><br /><sub>爱发电用户_43357<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="坏名字qwq"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-yellow.png" alt="坏名字qwq" width="56" height="56" /></a><br /><sub>坏名字qwq<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Draking"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-yellow.png" alt="Draking" width="56" height="56" /></a><br /><sub>Draking<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="airem"><img src="https://pic1.afdiancdn.com/user/26696d60ee9111ee832a5254001e7c00/avatar/1267d3f1a84cc1d6b6ea9e7ae4bac522_w791_h791_s327.jpeg" alt="airem" width="56" height="56" /></a><br /><sub>airem<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="Janson"><img src="https://pic1.afdiancdn.com/user/ad16e57c584511ef8a9152540025c377/avatar/d318e7eb2a040a0e53696a38eb982e52_w160_h160_s4.png" alt="Janson" width="56" height="56" /></a><br /><sub>Janson<br />¥5.00</sub></td><td align="center" width="120"><a href="https://afdian.com/a/JoyinJoester" title="爱发电用户_0e739"><img src="https://pic1.afdiancdn.com/default/avatar/avatar-purple.png?imageView2/1/" alt="爱发电用户_0e739" width="56" height="56" /></a><br /><sub>爱发电用户_0e739<br />¥5.00</sub></td></tr>
</tbody>
</table>
<!-- afdian-sponsors:end -->

---

<a id="development"></a>

## 开发者信息

### MDBX 本地数据库格式

MDBX 是 Monica 的本地加密密码库格式，支持嵌套文件夹、附件、提交历史、冲突检测、删除标记、快照恢复和 Tiga 安全模式。

其他客户端接入时，请先查阅 [MDBX 跨端存储兼容契约](docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md)，了解业务类型、未知字段保留和同步验收要求。另见 [MDBX workspace 说明](mdbx/README.md)、[客户端接入指南](mdbx/CLIENT_INTEGRATION_GUIDE.zh-CN.md)和[完整格式规范](mdbx/docs/README.zh-CN.md)。

### 项目分层（代码现状）

- `takagi/ru/monica/ui`: Compose 页面与组件。
- `takagi/ru/monica/data`: Room 实体、DAO、数据库迁移。
- `takagi/ru/monica/repository`: 数据访问封装。
- `takagi/ru/monica/security`: 加密、密钥与鉴权相关实现。
- `takagi/ru/monica/bitwarden`: API、加密、映射、同步与视图模型。
- `takagi/ru/monica/autofill_ng`: 自动填充服务与流程。
- `takagi/ru/monica/passkey`: Android 14+ Credential Provider 相关实现。
- `takagi/ru/monica/workers`: 后台任务（如自动 WebDAV 备份）。
- `mdbx`: Monica MDBX 本地数据库格式的 Rust workspace 与客户端接入文档。

### 主要组件（源码可验证）

- Android UI: Jetpack Compose, Material 3 Expressive, Navigation Compose。
- 数据与状态: Room, DataStore Preferences, ViewModel。
- 安全: Android Keystore, EncryptedSharedPreferences, BiometricPrompt。
- 网络与协议: Retrofit, OkHttp, Kotlinx Serialization。
- 同步与生态: sardine-android(WebDAV), kotpass(KeePass), Bitwarden API 对接。
- 异步与任务: Coroutines, Flow, WorkManager。
- 其他能力: CameraX + ZXing（二维码扫描）, Credentials API（Passkey）。

### 构建与贡献

下表对应当前开发源码，不代表这些版本已包含在最新发布的 APK 中。

| 组件 | 当前源码配置 |
| --- | --- |
| 构建 JDK / Java 与 Kotlin 字节码 | JDK 17 / target 11 |
| Android SDK | compile 37 · target 34 · minimum 26（Android 8.0） |
| Gradle Wrapper / Android Gradle Plugin | 9.7.0 / 9.3.1 |
| Kotlin / KSP | 2.4.21 / 2.3.13 |
| Compose BOM | 2026.09.00 |
| Material 3 Expressive | 1.5.0-rc01，独立固定，不随 BOM |
| Room / Navigation Compose | 2.8.5 / 2.10.2 |
| Lifecycle Runtime 与 ViewModel | 2.11.0 |
| DataStore / WorkManager / CameraX | 1.3.0 / 2.12.0 / 1.6.2 |

使用与当前 AGP 兼容的 Android Studio，或直接运行 Gradle Wrapper。构建前准备 SDK Platform 37、Android NDK、Rust 和 `cargo-ndk`；JNI 库会从源码构建。

版本以[依赖目录](Monica%20for%20Android/gradle/libs.versions.toml)、[Gradle Wrapper](Monica%20for%20Android/gradle/wrapper/gradle-wrapper.properties)和[应用构建配置](Monica%20for%20Android/app/build.gradle)为准。完整环境准备见 [Android 构建说明](Monica%20for%20Android/README_ZH.md)。

```bash
cd "Monica for Android"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
# 为 x86_64 模拟器准备主包与设备测试包：
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -PincludeX86TestAbi
```

从仓库根目录进入 Android 工程后执行 Gradle 命令；Windows PowerShell 使用 `./gradlew.bat`。默认 APK 面向 ARM；最后一条增加 x86_64 并打包测试 APK，不会自动运行设备测试。

欢迎通过 Issue / PR 参与功能和安全改进。

---

<a id="community"></a>

## 社区与支持

欢迎加入 Telegram 或 QQ 群讨论。反馈问题或提出功能建议，请使用 GitHub Issues。

[![加入 Telegram 群](https://ziadoua.github.io/m3-Markdown-Badges/badges/Telegram/telegram2.svg)](https://t.me/+IZUDLL-vWOA1Y2U1) [![加入 QQ 群 1087865010](image/badges/qq-community.svg)](https://qm.qq.com/q/2vTdTkHV3u) [![在 GitHub 上反馈问题或提出建议](https://ziadoua.github.io/m3-Markdown-Badges/badges/Github/github2.svg)](https://github.com/Monica-Pass/Monica/issues) [![赞助 Monica](https://ziadoua.github.io/m3-Markdown-Badges/badges/Sponsor/sponsor2.svg)](#support)

### F-Droid 打包与联系

F-Droid 元数据或打包问题，请发邮件联系：

[![发送邮件](https://ziadoua.github.io/m3-Markdown-Badges/badges/Mail/mail2.svg) joyin8888@foxmail.com](mailto:joyin8888@foxmail.com)

**友情链接** · [Linux.do](https://linux.do) · [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

<a id="credits"></a>

## 致谢与来源

Monica 的设计、兼容性适配与部分功能方向，受到了以下项目与软件的启发与帮助：

| 项目 | 参考与使用范围 | 许可证 / 来源 |
| --- | --- | --- |
| [AtomGit](https://atomgit.com/Monica-Pass/Monica) | 在国内托管 Monica，帮助中国大陆用户更快访问项目。 | 托管平台，不适用 |
| [Keyguard](https://github.com/AChep/keyguard-app) | Android 端密码管理器的交互设计与体验参考。 | [All Rights Reserved](https://github.com/AChep/keyguard-app/blob/master/LICENSE) |
| [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | Android 端密码库滚动条样式参考。 | [Proprietary License](https://github.com/PixelPlayerHQ/PixelPlayer/blob/master/LICENSE) |
| [Bitwarden](https://bitwarden.com/) | 开源密码管理生态、Vault 模型与同步能力的重要参考。 | 客户端: [GPL-3.0](https://github.com/bitwarden/clients/blob/main/LICENSE.txt); 服务器: [AGPL-3.0](https://github.com/bitwarden/server/blob/main/LICENSE.txt); 部分组件: [Bitwarden License](https://github.com/bitwarden/clients/blob/main/LICENSE_BITWARDEN.txt) |
| [KeePass](https://keepass.info/) | 本地密码库理念与 `.kdbx` 生态兼容的重要基础。 | [GPL-2.0-or-later](https://keepass.info/help/v2/license.html) |
| [Stratum Auth](https://github.com/stratumauth/app) | 验证器图标：v1.4.0 的 icons / extraicons。 | GPL-3.0 · [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0) · [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons) |
| [Steam Desktop Authenticator](https://github.com/Jessecar96/SteamDesktopAuthenticator) | Steam maFile 格式、Steam Guard 与交易确认兼容性的参考。 | [MIT](https://github.com/Jessecar96/SteamDesktopAuthenticator/blob/master/LICENSE) |
| [steamguard-cli](https://github.com/dyc3/steamguard-cli) | Steam Guard 登录、令牌迁移与确认协议实现的参考。 | [GPL-3.0](https://github.com/dyc3/steamguard-cli/blob/master/LICENSE) |
| [AnotherVaporAuth](https://github.com/freefrank/AnotherVaporAuth) | Steam 移动验证器、登录批准与确认流程体验的参考。 | [MIT](https://github.com/freefrank/AnotherVaporAuth/blob/main/LICENSE) |
| [SVG Credit Card & Payment Icons](https://github.com/aaronfagan/svg-credit-card-payment-icons) | 银行卡与支付方式图标。 | [Apache-2.0](https://github.com/aaronfagan/svg-credit-card-payment-icons/blob/main/LICENSE) |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) | HyperOS 可选模块的部分 Hook 实现。 | [GPL-3.0](Monica%20for%20Android/app/src/main/assets/licenses/HyperPasskey-GPL-3.0.txt) · [来源说明](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager) | 凭据提供方与系统配置诊断参考。 | GPL-3.0 · [来源说明](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [password-manager-switch](https://github.com/cr-zhichen/password-manager-switch) | Shizuku 默认密码管理器设置逻辑。 | [MIT](Monica%20for%20Android/app/src/main/assets/licenses/password-manager-switch.txt) |
| [ImageToolbox](https://github.com/T8RIN/ImageToolbox) | 圆润轨道与花形滑钮，改编自 T8RIN。 | [Apache-2.0](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox-Apache-2.0.txt) · [来源说明](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox.txt) |

品牌名称与 Logo 的商标权归各自权利人所有。

### 许可证

Copyright (c) 2025 JoyinJoester

Monica 基于 [GNU General Public License v3.0](LICENSE) 开源发布。

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica&type=Date)](https://star-history.com/#Monica-Pass/Monica&Date)

[Trendshift](https://trendshift.io/repositories/27059)

<a id="contributors"></a>

## 贡献者

感谢每一位参与代码、翻译、测试、问题反馈和文档改进的朋友。

<p align="center">
  <img src=".github/assets/contributor-flag.svg" alt="贡献者" width="660" />
</p>

以下为 Monica 主仓库与 F-Droid 仓库的 GitHub 贡献账号，按账号去重。

<!-- contributors:start -->
<table align="center">
<tbody>
<tr>
  <td align="center"><a href="https://github.com/JoyinJoester"><img src="https://avatars.githubusercontent.com/u/87232423?v=4&amp;s=96" width="64" height="64" alt="JoyinJoester" /><br /><sub><b>JoyinJoester</b></sub></a></td>
  <td align="center"><a href="https://github.com/Junyxor"><img src="https://avatars.githubusercontent.com/u/130233273?v=4&amp;s=96" width="64" height="64" alt="Junyxor" /><br /><sub><b>Junyxor</b></sub></a></td>
  <td align="center"><a href="https://github.com/aiguozhi123456"><img src="https://avatars.githubusercontent.com/u/126325311?v=4&amp;s=96" width="64" height="64" alt="aiguozhi123456" /><br /><sub><b>aiguozhi123456</b></sub></a></td>
  <td align="center"><a href="https://github.com/Mrmiaomrzh"><img src="https://avatars.githubusercontent.com/u/189438881?v=4&amp;s=96" width="64" height="64" alt="Mrmiaomrzh" /><br /><sub><b>Mrmiaomrzh</b></sub></a></td>
  <td align="center"><a href="https://github.com/Chaniug"><img src="https://avatars.githubusercontent.com/u/35595273?v=4&amp;s=96" width="64" height="64" alt="Chaniug" /><br /><sub><b>Chaniug</b></sub></a></td>
  <td align="center"><a href="https://github.com/claude"><img src="https://avatars.githubusercontent.com/u/81847?v=4&amp;s=96" width="64" height="64" alt="claude" /><br /><sub><b>claude</b></sub></a></td>
  <td align="center"><a href="https://github.com/buzhidao10068"><img src="https://avatars.githubusercontent.com/u/200157145?v=4&amp;s=96" width="64" height="64" alt="buzhidao10068" /><br /><sub><b>buzhidao10068</b></sub></a></td>
  <td align="center"><a href="https://github.com/tommynok"><img src="https://avatars.githubusercontent.com/u/69355171?v=4&amp;s=96" width="64" height="64" alt="tommynok" /><br /><sub><b>tommynok</b></sub></a></td>
</tr>
<tr>
  <td align="center"><a href="https://github.com/qisumi"><img src="https://avatars.githubusercontent.com/u/29310111?v=4&amp;s=96" width="64" height="64" alt="qisumi" /><br /><sub><b>qisumi</b></sub></a></td>
  <td align="center"><a href="https://github.com/1parado"><img src="https://avatars.githubusercontent.com/u/98088789?v=4&amp;s=96" width="64" height="64" alt="1parado" /><br /><sub><b>1parado</b></sub></a></td>
  <td align="center"><a href="https://github.com/XMZO"><img src="https://avatars.githubusercontent.com/u/50775621?v=4&amp;s=96" width="64" height="64" alt="XMZO" /><br /><sub><b>XMZO</b></sub></a></td>
  <td align="center"><a href="https://github.com/wzcv"><img src="https://avatars.githubusercontent.com/u/16702445?v=4&amp;s=96" width="64" height="64" alt="wzcv" /><br /><sub><b>wzcv</b></sub></a></td>
  <td align="center"><a href="https://github.com/wan-ans"><img src="https://avatars.githubusercontent.com/u/104829459?v=4&amp;s=96" width="64" height="64" alt="wan-ans" /><br /><sub><b>wan-ans</b></sub></a></td>
</tr>
</tbody>
</table>
<!-- contributors:end -->

完整贡献记录：[Monica](https://github.com/Monica-Pass/Monica/graphs/contributors) · [F-Droid](https://github.com/Monica-Pass/Monica-Fdroid/graphs/contributors)
