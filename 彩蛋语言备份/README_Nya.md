<h1 align="center">Monica ～猫猫的本地秘密保险箱喵</h1>

<div align="center">

[中文](README.md) | [English](README_EN.md) | [日本語](README_JA.md) | [Tiếng Việt](README_VI.md) | [Русский](README_RU.md) | **黑羽川**

<img src="image/themepng.png" alt="Monica App Icon" width="500" />

<p><strong>把 Bitwarden 和 KeePass 都收进肉球里的本地优先密码库喵</strong></p>
<p>Android · Local Vault · TOTP · WebDAV Backup</p>

[![Release](https://img.shields.io/github/v/release/Monica-Pass/Monica-for-Android?style=flat-square)](https://github.com/Monica-Pass/Monica-for-Android/releases)
[![Downloads](https://img.shields.io/github/downloads/Monica-Pass/Monica-for-Android/total?style=flat-square)](https://github.com/Monica-Pass/Monica-for-Android/releases)
[![Last Commit](https://img.shields.io/github/last-commit/Monica-Pass/Monica-for-Android?style=flat-square)](https://github.com/Monica-Pass/Monica-for-Android/commits)
[![QQ群](https://img.shields.io/badge/QQ群-1087865010-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qm.qq.com/q/2vTdTkHV3u)
[![Telegram](https://img.shields.io/badge/Telegram-Monica%20Community-26A5E4?style=flat-square&logo=telegram&logoColor=white)](https://t.me/+IZUDLL-vWOA1Y2U1)

[![爱发电](https://img.shields.io/badge/爱发电-JoyinJoester-ea4aaa?style=flat-square)](https://afdian.com/a/JoyinJoester)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-joyinjoester-29ABE0?style=flat-square&logo=kofi&logoColor=white)](https://ko-fi.com/joyinjoester)
[![PayPal](https://img.shields.io/badge/PayPal-Support%20Monica-FFD140?style=flat-square&logo=paypal&logoColor=00457C)](https://www.paypal.com/ncp/payment/BHSYWK73CA8FW)
[![Liberapay · EUR](https://img.shields.io/badge/Liberapay-EUR-F6C915?style=flat-square&logo=liberapay&logoColor=black)](https://liberapay.com/JoyinJoester)
<br>
<a href="https://trendshift.io/repositories/27059" target="_blank"><img src="https://trendshift.io/api/badge/repositories/27059" alt="JoyinJoester%2FMonica | Trendshift" style="width: 250px; height: 55px;" width="250" height="55"/></a>

</div>

Monica 是人家认真打理的小窝喵。

它会把 **Bitwarden** 和 **KeePass** 的好东西都轻轻叼回来，放进本地的秘密保险箱里喵。密码、2FA、私密笔记、敏感附件，都可以在 Android 设备上乖乖待好喵。

人家的想法很简单喵：重要的数据最好睡在自己的窝里，不要随便交给陌生的云朵保管喵。

### 先把猫耳朵竖起来听一件重要的事喵

Monica 的开发者只是一个会犯懒的大笨蛋铲屎官喵。

他有时候会偷懒，有时候会说「反正 AI 写得比我好」这种很欠揉脑袋的话喵。所以你要答应人家：一定要好好备份喵。数据隐私是无价的小鱼干，不能全都压在一个篮子里喵。

官网入口在这里喵: https://monica-pass.github.io/MonicaDocs/

---

## 给刚进窝的小猫看喵

### Monica 适合谁喵

- 如果你喜欢本地优先的密码管理，不想把账号数据托管到第三方云，Monica 会很合适喵。
- 如果你既使用 Bitwarden，也维护 KeePass（`.kdbx`）数据，Monica 可以帮你把两边的东西放进同一个窝里喵。
- 如果你想在 Android 应用和手机浏览器里完成自动填充，Monica 也可以陪你一起工作喵。

### 你可以得到什么喵

- **本地加密保险箱**：登录信息、银行卡、身份信息、私密笔记和附件都会被好好收起来喵。
- **双生态聚合**：Android 端包含 Bitwarden API/同步能力，也包含 KeePass（`.kdbx`）读写能力喵。
- **可选同步与备份**：可以通过自己的 WebDAV 基础设施在设备之间搬运数据喵。
- **内置 TOTP**：密码和二次验证码可以在同一个应用里管理喵。

### MDBX 本地数据库格式喵

MDBX 是 Monica 正在搭的新本地优先加密 vault 格式喵。它不是一张简单的密码表喵，而是把嵌套文件夹、附件、提交历史、冲突检测、tombstone 删除链路、快照恢复和 Tiga 安全模式都放进同一个窝里的数据库格式喵。

如果你想让其他客户端也能读写 MDBX，先看 [MDBX workspace 说明](mdbx/README.md) 和 [MDBX 客户端接入指南](mdbx/CLIENT_INTEGRATION_GUIDE.zh-CN.md) 喵。完整格式规范在 [mdbx/docs](mdbx/docs/README.zh-CN.md) 喵。

### 怎么把 Monica 带回家喵

1. 去 [Releases](https://github.com/Monica-Pass/Monica/releases) 下载适合设备的 APK 喵。
2. 在 Android 8.0+ 设备上安装喵。
3. 初始化主密码喵，然后把它好好记住喵。

### 通行密钥与小米 HyperOS 喵

Android 14 及以上可以在 Monica 的 **设置 → 自动填充与通行密钥 → 通行密钥和密码设置** 里打开系统设置，启用 Monica 喵。

部分旧版国行 HyperOS 会隐藏或重置第三方凭据提供方，包括 Monica 在内的密码管理器都可能遇到这个问题喵。2026 年 12 月 17 日开始推送的[国行 HyperOS 4 第二期 Beta（OS4.0.100.1）](https://www.sina.cn/news/detail/5377141408533680.html) 已支持第三方密码管理器在身份验证后自动填充通行密钥。更新后记得确认 Monica 已启用喵。创建新通行密钥还要看机型、系统版本和使用的应用或浏览器。

旧版系统若仍无法选择第三方服务，已取得 root 权限并安装兼容框架的用户可参考社区模块 [HyperMonica](https://github.com/Wuming155/HyperMonica) 喵。

---

## Android 版会做什么喵

### 核心本领喵

- **本地 Vault**：所有核心凭据都在本地加密存储喵。
- **聚合导入**：支持 KeePass 数据迁移，也支持 Bitwarden 兼容接入喵。
- **智能检索**：可以按标题、域名、标签快速找到凭据喵。
- **生物识别解锁**：用系统级生物识别能力提升安全和可用性喵。
- **TOTP 管理**：统一存储并生成动态验证码喵。

### 给懂技术的猫看的实现说明喵

- **UI 层**：Jetpack Compose + Material 3 + Navigation Compose 喵。
- **数据层**：Room（`PasswordDatabase`）+ DAO + Repository 喵。
- **并发模型**：Kotlin Coroutines + Flow 喵。
- **依赖注入**：Koin，应用启动于 `MonicaApplication` 喵。
- **安全能力**：Android Keystore、EncryptedSharedPreferences、BiometricPrompt 喵。
- **同步任务**：WorkManager（`AutoBackupWorker`）负责自动 WebDAV 备份喵。
- **协议与集成**：Retrofit + OkHttp、kotpass、sardine-android 喵。

### 安全模型喵

- **加密算法**：AES-256-GCM，认证加密喵。
- **密钥派生**：PBKDF2-HMAC-SHA256，使用高迭代参数喵。
- **本地保护**：主密码哈希与安全配置由本地安全组件管理喵。
- **网络边界**：网络权限主要用于 Bitwarden 联动、WebDAV 备份和同步等在线能力喵。

---

## 给人家投喂小鱼干喵

如果 Monica 对你有帮助，欢迎支持持续开发与安全投入喵。

<div align="center">
<img src="image/support_author.jpg" alt="Support Monica" width="320"/>
<br/>
<sub>微信 / 支付宝扫码支持喵</sub>
</div>

<br/>

<p align="center">
  <a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW">
    <img src="https://img.shields.io/badge/PayPal-Support%20Monica-FFD140?style=for-the-badge&amp;logo=paypal&amp;logoColor=003087" alt="通过 PayPal 支持 Monica" />
  </a>
  <a href="https://liberapay.com/JoyinJoester">
    <img src="https://img.shields.io/badge/Liberapay-EUR-F6C915?style=for-the-badge&amp;logo=liberapay&amp;logoColor=black" alt="Liberapay · EUR (€)" />
  </a>
</p>

你的小鱼干会优先用于喵：

- 安全审计与加密方案强化喵。
- Android 体验优化与稳定性改进喵。
- 跨端功能统一与文档维护喵。

---

## 给想一起搭窝的开发猫看喵

### 项目分层喵

- `takagi/ru/monica/ui`：Compose 页面与组件喵。
- `takagi/ru/monica/data`：Room 实体、DAO、数据库迁移喵。
- `takagi/ru/monica/repository`：数据访问封装喵。
- `takagi/ru/monica/security`：加密、密钥与鉴权相关实现喵。
- `takagi/ru/monica/bitwarden`：API、加密、映射、同步与视图模型喵。
- `takagi/ru/monica/autofill`：自动填充服务与流程喵。
- `takagi/ru/monica/passkey`：Android 14+ Credential Provider 相关实现喵。
- `takagi/ru/monica/workers`：后台任务，比如自动 WebDAV 备份喵。
- `mdbx`：Monica MDBX 本地数据库格式的 Rust workspace 和客户端接入文档喵。

### 当前使用的成熟组件喵

- Android UI：Jetpack Compose, Material 3, Navigation Compose 喵。
- 数据与状态：Room, DataStore Preferences, ViewModel 喵。
- 安全：Android Keystore, EncryptedSharedPreferences, BiometricPrompt 喵。
- 网络与协议：Retrofit, OkHttp, Kotlinx Serialization 喵。
- 同步与生态：sardine-android（WebDAV）, kotpass（KeePass）, Bitwarden API 对接喵。
- 异步与任务：Coroutines, Flow, WorkManager 喵。
- 其他能力：CameraX + ML Kit（二维码扫描）, Credentials API（Passkey）喵。

### 构建与贡献喵

- Android Studio：最新稳定版喵。
- JDK：17+ 喵。
- Android 配置：`compileSdk 35`，`targetSdk 34`，`minSdk 26`，详见 `Monica for Android/app/build.gradle` 喵。
- Android 构建基线：AGP `8.6.0`，Kotlin `2.0.21`，Compose BOM `2026.03.00` 喵。
- 版本信息以 `Monica for Android/gradle/libs.versions.toml` 与 `Monica for Android/app/build.gradle` 为准喵。
- 欢迎通过 Issue / PR 参与功能和安全改进喵。

---

## 摸摸头致谢喵

Monica 的设计、兼容性适配与部分功能方向，受到了这些优秀开源项目和软件的启发喵：

- [Keyguard](https://github.com/AChep/keyguard-app) - Android 端密码管理器的交互设计与体验参考喵。
- [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) - Android 端密码库滚动条样式参考喵。
- [Bitwarden](https://bitwarden.com/) - 开源密码管理生态、Vault 模型与同步能力的重要参考喵。
- [KeePass](https://keepass.info/) - 本地密码库理念与 `.kdbx` 生态兼容的重要基础喵。
- [Stratum Auth](https://github.com/stratumauth/app) - 身份验证器体验、图标资源与相关兼容支持参考喵。

---

## 猫猫的朋友喵

- [Linux.do](https://linux.do)
- [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

## Star History 喵

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica-for-Android&type=Date)](https://star-history.com/#Monica-Pass/Monica-for-Android&Date)

---

## 社区和支持喵

- Telegram 群组喵：[加入 Monica 社区](https://t.me/+IZUDLL-vWOA1Y2U1)

---

## 许可证喵

Copyright (c) 2025 JoyinJoester

Monica 基于 [GNU General Public License v3.0](LICENSE) 开源发布喵。

## 第三方图标标注喵

- 本项目本地打包了来自 [Stratum Auth app](https://github.com/stratumauth/app) 的图标资源喵（版本 [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0)，目录 [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons)，GPL-3.0）。
- 银行卡/支付卡图标来源：本地目录 [SVG Credit Card & Payment Icons](svg-credit-card-payment-icons-main)（Apache-2.0）喵。
- 品牌名称与 Logo 的商标权归各自权利人所有喵。

## F-Droid contact

For F-Droid metadata or packaging issues, contact: joyin8888@foxmail.com

