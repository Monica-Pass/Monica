# Monica Android 降低 Keystore 依赖：实施清单与首轮审计

2026-12-22 · **暂停降低 Keystore 依赖的架构迁移和 APK 签名轮换。** 普通版隔离测试中，主动移除设备绑定 Passkey 的不可导出私钥后，正确主密码能打开密码存储，但无法让该凭据再次签名。见[故障注入记录](../verification/keystore-recovery-20261222.zh-CN.md)。本次未测试换签，无法据此判断升级或换签是否会导致密钥丢失。

普通版与 F-Droid 已完成第一阶段静态排查。以下保留原计划，未勾选项均未完成验收。

**验收目标**：在设备安全存储不可用时，已经设置主密码且恢复材料完整的用户，经过明确认证仍能离线读写可恢复数据。不可导出、材料缺失、不可读、撤销或版本未知时保留原件，准确说明受影响的功能。卸载、清数据或丢失设备后，单靠主密码无法恢复不存在的文件。

## 1. 第一阶段 · 已查证的依赖

基线为 [普通版 ded1172a](https://github.com/Monica-Pass/Monica/commit/ded1172a3c6b2fc85936c2cdf053b37264c6a626) 和 [F-Droid ea0573b7](https://github.com/Monica-Pass/Monica-Fdroid/commit/ea0573b77347408def8c3e41e334da3d30eb6c82)。[逐文件索引](keystore-dependency-index.zh-CN.md)列出了检索表达式、两版固定行链接及差异。路径以各版 Android 工程的 `app/src/main/java/takagi/ru/monica/` 为起点。

- [x] 比较主包 Java/Kotlin 生产源码。普通版命中 152 个文件，F-Droid 命中 149 个，133 个全文一致，16 个两边均命中但内容不同，3 个只在普通版命中。计数包含调用、定义和导入，不能推断受影响的用户量。
- [x] 逐项检查 6 个直接访问平台密钥的文件。两版这 6 个文件一致，详见下表。排除仅有常量或注释的命中，区分 TLS 的 AndroidCAStore、PKCS12 与应用私钥库。
- [x] 追踪主密码、恢复快照、旧密文、Passkey 和后台入口，核对现有迁移清单、触发时机及异常处理。
- [ ] 关闭本节末尾的待证问题，附隔离夹具结果。仅扫描源码无法证明设备可恢复性。范围不含第三方 SDK 内部、厂商实现、所有构建变体或真实用户数据。

### 两版差异复核

对两个版本均命中但全文有差异的 16 个文件，逐个比较去除首尾空白后的命中行序列。13 个序列相同，外围调用条件仍需分版验收。其余 3 个差异集中在：

- CipherSyncProcessor 读取已有银行卡与证件卡面时的解密调用。验证云端刷新后本地卡面是否保留。
- LocalKeePassViewModel 保存开库密码的分支与调用形式。验证空密码配密钥文件、有密码及不保存密码三种情况。
- MdbxViewModel 的远端身份、令牌与 Google Drive 绑定分支。验证恢复后选择的远端账号及数据库身份未变化，禁止将缺失凭据解释为新库。

仅普通版命中的位置为 GoogleDriveBackup 的备份配置、CredentialExchangeRegistrar 的导出入口校验值和 AccountHost 的来源身份解密。入口校验值不能替代解锁授权。此处只比较检索结果，未判定两版功能等价。

### 直接使用平台密钥的位置

| 文件与入口 | 当前作用 | 失效时应保留的边界 |
|---|---|---|
| [SecurePreferencesStore](../../app/src/main/java/takagi/ru/monica/security/SecurePreferencesStore.kt) · preflight / open / openRaw | 常规偏好通过 MasterKey 和 EncryptedSharedPreferences 打开。已有文件但缺密钥集或别名会阻止普通打开。选中密码存储后走独立分支 | 不能将打不开的库判断为新安装。保留原偏好、密钥集和选择记录 |
| [SecurityManager](../../app/src/main/java/takagi/ru/monica/security/SecurityManager.kt) · getMdkForCrypto / encryptData / decryptData | 优先使用当前进程已解锁的数据主密钥（MDK），也会尝试持久化包装。历史字段可直接绑定设备密钥 | 必须区分没有会话、认证过期、密钥丢失及密文损坏 |
| [BiometricMdkBinding](../../app/src/main/java/takagi/ru/monica/security/BiometricMdkBinding.kt) · create / read | 设备保护的 MDK 包装，支持带认证条件的绑定 | 快捷解锁失败后使用原主密码认证。恢复成功前不替换原绑定 |
| [PasskeyPrivateKeySupport](../../app/src/main/java/takagi/ru/monica/passkey/PasskeyPrivateKeySupport.kt) | 检查旧别名、读取密钥、尝试导出兼容材料 | 别名存在、能签名和能导出是三个不同结论 |
| [PasskeyAuthActivity](../../app/src/main/java/takagi/ru/monica/passkey/PasskeyAuthActivity.kt) · signWithPrivateKey | 先解析受保护引用与私钥材料，兼容旧 AndroidKeyStore 别名 | 旧别名可能只能在原设备使用。禁止生成新密钥冒充原凭据 |
| [PasskeyRepository](../../app/src/main/java/takagi/ru/monica/repository/PasskeyRepository.kt) · deletePrivateKey | 删除流程中的旧别名清理 | 健康检查、解密失败和迁移失败不得触发清理。需复核共享引用和并发删除 |

### 数据在何处依赖设备

**主密码与恢复。** `security/LocalPasswordCredentials` 包装原 MDK。`PasswordKdf` 新凭据使用 PBKDF2-HMAC-SHA256 600,000 次，缺历史元数据时兼容 100,000 次，未知配置拒绝。Argon2id 尚未用于此处。更换 KDF 不属于本次工作。

[LocalVaultRecovery](../../app/src/main/java/takagi/ru/monica/security/LocalVaultRecovery.kt) 的 authenticatePasswordMaterial 校验密码、恢复密钥、快照、凭据及原 MDK。verifyProtection 还比较当前偏好、MDK 和选择状态。文件存在或结构可读不等于已验证，更不等于所有独立字段可解密。快照覆盖偏好，不包含整个 Room、附件原文件或外部原生库。

`MainActivity` 和 `security/SecureStorageEntry` 经用户确认调用 `ConfirmedStorageRecovery`。普通恢复可使用新一代设备保护存储，显式 recoverWithoutKeystore 可转到密码存储，停用旧生物识别绑定和部分自动化。两条路径需分别验证。无恢复材料时不能假设此入口可用。密码存储的进程会话也不能自动授权其他进程。

**字段格式。** `MDK|` 仍要求拿到正确的 MDK。`V2|`、`C2|` 直接依赖设备密钥，旧密钥已丢失且没有其他完整副本时，主密码无法还原它们。`AU|`、`CP|` 表示 MDK 的包装，不能当作普通字段迁移。已设置主密码但缺 MDK 时 encryptData 拒绝写入；未设置主密码时允许兼容设备加密。encryptDataLegacyCompat 在有主密码时也走常规路径，不能仅凭函数名判断格式。

| 数据与证据入口 | 已有路径 | 待核验的故障或遗漏 |
|---|---|---|
| 本地密码、银行卡、SSH、验证器、安全项目、历史、自定义字段、操作记录 | [PortableLocalCipherMigration](../../app/src/main/java/takagi/ru/monica/security/PortableLocalCipherMigration.kt) 按表和列处理，检查嵌套 JSON，回读成功后按行及旧值条件更新 | 单列迁移不能证明整行可恢复。分别检查嵌套 OTP、笔记正文、历史记录、未知格式和损坏行 |
| 附件 | `attachments/storage/AttachmentKeyVault` 包装内容密钥，Room 迁移覆盖 wrapped_cek | 必须解开内容密钥并读完整文件，对比摘要。缺文件、缺密钥、损坏分别报告 |
| 本地 Passkey | [PasskeyPrivateKeyStore](../../app/src/main/java/takagi/ru/monica/passkey/PasskeyPrivateKeyStore.kt) 将可导出材料置于受保护偏好，Room 保存引用。另有旧内联材料、别名及带扩展的数据包 | 同时核对记录与快照引用。只恢复列表不算通过。设备绑定密钥失效需使用其他登录方式重新注册 |
| Passkey 备份、外部源 | `passkey/PasskeyBackupPortabilityPolicy` 要求加密备份并验证材料，缺失时可成为仅引用记录。WebDavHelper 记录失败项 | 逐项比较备份、恢复和服务器验签。原生 KDBX、MDBX、Bitwarden 和外接硬件分别核验，不能以 Room 投影替代 |
| KDBX、MDBX | 覆盖保存的开库密码、远端账号及密码、MDBX 设备密钥外层格式。KeePassKeyFileStore 另迁移内部密钥文件 | 保留原库、外部密钥文件、URI 授权及组合凭据。分别实开、读附件、验证修订，禁止改写用户原库 |
| Bitwarden | `bitwarden/crypto/BitwardenVaultSecrets` 处理 BW1 包装。RecoverableBitwardenSettings 单独维护设置，PortablePreferenceCipherMigration 处理离线秘密和 KeePass 凭据过渡值 | 区分服务器可重取的缓存、未上传的本地修改及冲突副本。SendDraftStore 和附件恢复记录写入有 MDK 检查，不得按普通缓存清空 |
| 备份和远端凭据 | `utils/WebDavHelper`、`backup/FolderBackupStore` 读受保护偏好。普通版另检查 Google Drive 与 OneDrive 授权 | 设置可读不保证第三方令牌仍有效。F-Droid 无 MSAL 登录，不因共享文件名推断功能可用。不可解密时暂停备份，不能上传空值覆盖旧备份 |
| Steam、局域网同步 | steam_accounts 有专用列清单。配对、元数据与设备身份另存，详见下节 | 密钥不可读时暂停同步，不重置身份、配对或远端副本 |
| 系统和后台入口 | `ime/MonicaInputMethodService`、自动填充、通行密钥服务、NotificationValidatorService、AutoBackupWorker 各有独立读路径 | 验证冷启动、独立 :ime 进程、锁定、切后台、超时、取消、迟到结果。不能将主进程内存中的解锁状态视为跨进程授权 |

### 本轮发现与优先验证清单

- [ ] **P0 · 确认旧密文是否仍在使用。** 主界面认证后先处理 Bitwarden 等路径，部分维护任务等待 15 秒，随后依次处理偏好、Room、历史、常用账号、密钥文件和 Steam。短会话、锁定、异常或进程退出可能让部分工作未执行。已转换数量为零也可能意味着跳过或不可读。构造短会话和中断夹具，按存储来源记录扫描、可迁移、已迁移、未读、失败、并发冲突数量，不记录内容。
- [ ] **P0 · 验证 Passkey 的真实可用性。** 用旧版创建可导出、旧别名、仅引用、扩展数据及外部来源夹具。保留注册公钥，分别模拟快捷解锁密钥丢失、偏好主密钥不可用和原签名别名丢失。显式恢复后以新挑战验签，核对原凭据 ID、RP、来源、用户验证和计数器。只读健康检查不能消耗计数器或发起登录，实际验签仅在隔离测试账户进行。
- [ ] **P0 · 无主密码和无恢复快照。** 分别验证未设置主密码、已设置但未登记、快照过期或撤销、未知版本、密码错误及镜像冲突。确认各入口能否写入设备密文。没有经过验证的独立恢复材料时禁止承诺可恢复或切换默认存储。
- [ ] **P1 · 局域网同步存储覆盖。** `lansync/DeviceRoomVaultMetadata` 的 device_sync_vault_metadata 和 device_sync_content_extensions、DeviceMetadataAssets 的 device_sync_metadata_assets、DeviceSteamSyncStore 的 device_sync_steam_identity 均有加密 payload。DeviceSyncPreferences 另将配对与副本信息写到 monica-device-sync 的 protected 项。上述四表一项未列入两份通用迁移清单。协调器有前台与解锁检查，尚未证明真实用户留下了 C2/V2。先验证无主密码及历史升级路径能否产生此类记录，再决定是否需要补迁移。
- [ ] **P1 · 外层格式与文件。** 核对 BitwardenConflictStore 的 sealed 快照、MdbxImportResumeStore 的导入进度、附件队列、独立密钥文件和未同步草稿。用新旧格式分别读写，区分专用迁移、只能重新授权和无法替代的本地记录。
- [ ] **P1 · 版本差异与边界。** 复核索引中全部 16 个差异文件及 3 个单版命中项，追踪封装、依赖注入、第三方 SDK 和非主包调用。两版分别执行适用用例，不向 F-Droid 引入专属云服务。

初始测试入口位于 `app/src/androidTest/java/takagi/ru/monica/security/`。优先复用 LocalVaultRecoveryInstrumentedTest、LocalPasswordRecoveryProtocolInstrumentedTest、PortableCipherMigrationCoverageTest、BiometricWrapperRecoveryInstrumentedTest、SensitiveMigrationConcurrentEditTest 和 SecureStorageRecoveryUiTest。已有模拟私钥字符串的读回用例不能证明实际签名成功。上述用例仅检查了源码。本次另用隔离夹具验证两类 ES256 凭据，完整的 Passkey 登录流程仍待验证。

## 2. 主密码独立解锁

- [ ] 在原认证边界内复用已验证的主密码包装与恢复材料，明确首次初始化、普通解锁、密码存储解锁和用户确认恢复四条路径。验证完全没有可用 Keystore 的新设备能否安全初始化。
- [ ] 主密码独立解开原 MDK，生物识别仅作为可撤销的快捷方式。弱 PIN、会话缓存和后台任务不得成为独立解密凭据。未配置主密码的用户先明确选择恢复方案，不静默转换。
- [ ] 锁定、撤销、切用户和进程退出后失效。主密码修改应同步更新快照和凭据代次，验证旧密码无法通过应用重新打开当前库。已离线复制的旧备份另按原密码管理。
- [ ] 通过条件为设备密钥服务不可用时，主密码可解锁可恢复数据，新增、编辑、冷启动重开均正确。失败时不创建替代密钥、不清库、不降级到明文。

## 3. 历史数据迁移

- [ ] 先只读盘点，再经原认证和确认流程执行。先验证独立加密恢复点及空间，旧设备密钥仍可用时才迁移。保留原密文、原配置和恢复材料。
- [ ] 按来源分批执行，验证明文往返与原修订，旧值未变化才提交。中断可续、重复执行无副作用，失败逐项保留。不得覆盖后续编辑、变更同步归属或自动处理未知字段。
- [ ] 通过条件为每条旧记录都有可核验结论。无法导出的密钥单列，未解决项目不计为成功。对照大库首帧、解锁时间和内存，不把全库扫描放到启动主线程。

## 4. 隔离故障与升级验收

- [ ] 用合成数据在旧版混淆 Release 建库，再用同包名、同签名的新 Release 覆盖升级。禁止用卸载、清数据或全新安装代替。记录版本、APK 哈希、签名指纹和 ABI，仅保留脱敏结果。
- [ ] 分开模拟服务超时、设备密钥无效、指纹变化、偏好密钥集缺失、损坏的恢复快照、并发改密、中途断电和锁定。只对隔离夹具注入故障，验证失败前后原文件与恢复材料未被错误改写。
- [ ] 主界面和各系统入口分别验证旧记录、新写入、备份恢复、新进程冷启动、重启、离线、拒绝授权和取消。把数据可读、可写、可签名、可备份和可恢复分别记录。
- [ ] 通过条件为全部 P0 有实测证据，任何未验证数据都不被标为成功。保留设备绑定限制、第三方登录状态和未覆盖机型说明。

## 5. APK 签名轮换独立评估

- [ ] 前四阶段验收后才评估。使用独立测试签名验证 Android 17 混合签名与旧系统兼容、系统升级、应用内更新、凭据提供程序选择、第三方回调和原 Passkey 验签。
- [ ] 分别验证签名允许覆盖安装与旧版本可读取新数据库。回退能力不能代替数据兼容性。普通版和 F-Droid 按各自签名主体评估。
- [ ] 在设备与工具链验证、回退演练和发布决策完成前，保持正式签名不变。

相关资料：[设备环境与离线备份](keystore-environment.md) · [早期恢复方案与历史限制](local-vault-recovery-316.md) · [安全启动](secure-startup-318.md)。历史文档按当时版本理解，现状以本次基线源码为准。
