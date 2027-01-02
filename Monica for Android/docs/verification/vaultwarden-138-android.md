# Android 自托管注册与 Vaultwarden 1.38.0 验证

适用范围：Monica Android 普通版、F-Droid。所有账号、条目、附件和登录材料都是本轮本机回环环境生成的合成数据。没有使用用户账号或生产服务。

## 发现与修复

1. 在关闭邮件验证的 1.37.5 和 1.38.0 上，注册开始接口默认可返回纯文本令牌。实测显式请求 `Accept: application/json` 后两个版本均返回 JSON 字符串，原先只接受对象的客户端无法继续注册。现在同时处理字符串、原有对象和需要邮件验证的空响应；不把令牌写入日志或持久化配置。
2. 1.38.0 的 `/api/config.version` 是 Bitwarden 兼容版本（实测 `2026.6.0`），不能用于判定 Vaultwarden 发行版本。自托管现代注册仅在配置标识为 Vaultwarden 后读取同一配置中的 API 端点 `/version`。已识别的 1.38.0 及以上稳定版本复用官方区的签名 V2 注册；1.37.5 保留原流程。配置响应提供的 URL 不会改变请求目标。
3. 版本只用于选择新账号注册格式。登录和上传仍以密码解包和账号签名校验为准，既有账号不自动转换。V2 注册失败不会回退并重发旧格式。仅当自托管注册开始接口返回 404/405 时才沿用旧注册端点。

## 可复核环境

- 官方 [Vaultwarden 1.38.0 发行说明](https://github.com/dani-garcia/vaultwarden/releases/tag/1.38.0)、[邮件令牌响应](https://github.com/dani-garcia/vaultwarden/blob/1.38.0/src/api/identity.rs#L1176)、[版本与配置](https://github.com/dani-garcia/vaultwarden/blob/1.38.0/src/api/core/mod.rs#L197)、[注册格式](https://github.com/dani-garcia/vaultwarden/blob/1.38.0/src/api/core/accounts.rs#L116)。
- 使用官方 `vaultwarden/server` Alpine 镜像 linux/amd64 中经过 SHA-256 校验的服务程序。WSL 只绑定 127.0.0.1，独立 SQLite 目录，开启注册，关闭 Web Vault 和邮件验证。服务版本通过程序 `--version` 与 HTTP `/api/version` 双重核对。
- 端口 39137：1.37.5，镜像清单 `sha256:bda2ee084beddcb179ca433a2c24a548205fef9d3807319e3d27aed02eeed3ce`。
- 端口 39138：1.38.0，镜像清单 `sha256:86fecf56c126d9e34c452d6a6728f2ae554fe79bf8cf4833903b372c8953aa1f`。
- 端口 39139：对 39137 的合成 SQLite 库执行一致性备份，保留该合成库的附件文件，在副本上启动 1.38.0 迁移数据库。此处验证的是服务升级后原账号可用，不是把账号加密套件从 V1 迁移到 V2。
- 常规回归：`BitwardenAccountRegistrationTest`、`BitwardenAccountV2Test`、`BitwardenDownloadSnapshotTest`。实服测试默认跳过，两个隔离服务就绪后，在运行 `:app:testDebugUnitTest --tests '*BitwardenVaultwardenLiveTest'` 的进程中设置 `MONICA_VAULTWARDEN_TEST=1`。使用 Robolectric API 34 和 Android 的注册、登录、签名校验、上传、同步解析与解密代码。
- 官方客户端使用 npm 发布的 [@bitwarden/cli 2026.11.2](https://www.npmjs.com/package/@bitwarden/cli/v/2026.11.2)，每个服务使用全新且相互隔离的 CLI 数据目录。CLI 要求 HTTPS，单独为回环端口添加透明 TLS 反代（40137、40138、40139），仅向该 CLI 进程追加临时证书信任，不改变系统证书、应用传输策略或服务响应内容。

## 实测结果

2027-01-02 的最终专项测试结果如下。实服两轮都使用同一组官方 CLI 互改夹具；两轮之间由官方 CLI 恢复测试备注。每轮基础注册测试另建随机账号。

| 用例 | 普通版 | F-Droid |
| --- | ---: | ---: |
| 注册协议、版本判断、错误处理及环境隔离 | 13/13 | 13/13 |
| 1.37.5 和 1.38.0 两种新账号往返 | 2/2 | 2/2 |
| 与官方 CLI 交替编辑：1.38.0 新签名账号、升级后的旧账号 | 2/2 | 2/2 |

以上用例均无跳过。两版各自完成修改后，官方 CLI 重新解锁并同步两个 1.38.0 账号，核对新备注、原密码、TOTP 参数、卡片、身份和文本 Send，确认附件及 Passkey 仍各有一项。

- 普通版和 F-Droid 均在 1.37.5 与 1.38.0 各注册一个合成账号，初次登录均确认密码库为空且无不可读项目；前者使用旧式用户密钥，后者使用签名账号并验证安全状态。分别创建登录、银行卡、身份三条项目、一个加密附件和一个文本 Send。清除本轮内存密钥后重新登录，按服务返回的条目密钥解密，逐项核对登录密码、含非默认参数的 TOTP、P-256 Passkey 标识和密钥字节及计数器、银行卡号、身份字段、附件字节及 Send 文本。两个实服基础用例在两版均通过。
- 在普通版创建的两个库及 1.37.5 升级到 1.38.0 的副本上，官方 CLI 均能解锁并读取 3 条项目，核对登录密码、TOTP 参数、银行卡号和身份字段，并确认登录下有 1 个 Passkey 和 1 个附件。CLI 在两个 1.38.0 账号中分别更新了登录备注。使用 CLI 从三个库分别下载附件，解密后的文件名及完整字节均与原始合成内容一致，三个库的文本 Send 明文也均通过核对。
- 官方 CLI 互改用例的复核方式：使用刚才两个专用合成账号的测试 UUID 分别设置 `MONICA_VW_SIGNED_ID`、`MONICA_VW_UPGRADED_ID`；以官方 CLI 将唯一登录项备注设为 `Official CLI edit`。实服测试登录并核对账号密钥类型、原密码和备注，按当前修订写入 `Monica edit`。随后用官方 CLI 再次同步读取；下一轮开始前需要恢复测试备注。这两个用例未设对应变量时会跳过，不会接收用户指定的服务器地址或真实账号。
- `BitwardenDownloadSnapshotTest` 的 3 项、`BitwardenAccountV2Test` 的 7 项和 `BitwardenSyncQueueTest` 的 6 项在普通版通过。涵盖真实空列表与缺失区段、保留不可读项目 ID、拒绝歧义和损坏的签名状态、错误密钥无法解密、下载警告不掩盖核心解密或上传失败。异常输入由合成向量验证，未污染真实服务数据。

## 验证边界

本报告覆盖 Android 客户端的协议与加解密路径，不等同于逐页点击验收。Passkey 验证范围是加密同步与字段保留，不包括网站发起的 WebAuthn 登录。附件验证的是自托管直传与下载；Send 验证的是发送方文本写入和同步解密。未测试真实邮件投递、外部对象存储、组织共享、SSO、MFA、文件 Send 或正式生产账号。没有向任何服务提交用户数据。
