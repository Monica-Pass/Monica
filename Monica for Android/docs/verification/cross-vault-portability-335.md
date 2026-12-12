# Android 1.0.335 · 跨库移动、复制与 Bitwarden JSON

[#201](https://github.com/Monica-Pass/Monica/pull/201) 后续验证。所有记录、文件和账号都是测试生成的。Android 使用普通版与 F-Droid 的 x86_64 Debug 独立包；本地库为 Room，KeePass 与 MDBX 使用真实文件，Bitwarden 使用本机 MockWebServer 与真实的条目加解密和同步代码。

| 验证对象 | 怎么验证 |
| --- | --- |
| 四库的登录条目 | 分别直接在 Room、KDBX、MDBX 和模拟 Bitwarden 服务器创建来源，对 12 个有向组合各做一次复制和一次移动。独立读取目标字段与保护位；复制后重读来源，移动后检查源条目、回收站或服务器回执。 |
| 自定义字段 | 覆盖同名、仅大小写不同、保留名、隐藏、空值、换行、控制字符、字面引用和伪装成扩展的字段名。Bitwarden → KDBX → Bitwarden 验证顺序、精确值、类型及原生密码；Monica 的网址匹配元数据单独验证。KDBX 的真实插件、有效引用及冲突密码别名另作拒绝用例。 |
| 专用登录 | 核对 SSH 公私钥、指纹和元数据；GPG 公钥分段、用户标识与私密值；API 密钥与端点；SSO 提供方；企业 Wi-Fi 配置；带前导零的条码；Steam 从 KDBX 的 maFile 附件读出，经原生 Steam 存储写入 MDBX，核对原文件扩展数据。仅有云端标记而缺文件时，阻止该条迁移，其他登录可继续。 |
| 钱包与附件 | 对照序列化模型检查笔记、验证码、银行卡、证件、账单地址、支付账号六类夹具覆盖的属性。另测银行分行/PIN、证件模板、登机牌条码、OTP 计数器及特殊格式、卡面图和二进制附件。对可写目标重开文件或从全新的 Bitwarden 密文条目下载后比较。 |
| 不完整或不可迁移的来源 | 单独验证原生未知属性、未知卡种、未解析的附件/绑定、冲突保留字段、来源修订变化和带独立 FIDO 的登录。不能完整保存时不得删原记录，不能把遗漏的条目报作成功。PRF 密钥只允许向受支持的格式迁移。 |
| 部分 JSON 导入 | 一份 7 条的合成 Bitwarden JSON 含 5 种可导入的类型、一个未知属性和一个受限条目。预览 5 可导入、2 跳过；未确认不写，确认后整条导入，输入文件不变。另测条目内重复键、文件夹 UUID 大小写、冲突文件夹、文件替换、取消、锁库和事务回滚。 |

六类钱包模型共 135 个序列化属性，已用模型描述符与样本字段名逐个比对。能独立存在的数据做写入、重开、读回；依赖不存在的附件或关联记录时，单独验证拒绝且保留来源。字段名清单见验证记录的 `walletModelFields`。

[测试数据定义](../../app/src/androidTest/assets/cross-vault) · [四库测试](../../app/src/androidTest/java/takagi/ru/monica/repository/CrossVaultPortabilityTest.kt) · [实际 JSON 导入及界面测试](../../app/src/androidTest/java/takagi/ru/monica/bitwarden/export/BitwardenJsonTransferInstrumentedTest.kt)

Bitwarden 来源登录的文字和隐藏字段可以经 KeePass 往返，包括同名的两个字段或恰好叫 `Password` 的自定义字段。字段名是空字符串的用例在本地 ↔ KeePass 验证；Bitwarden 的无名、名称两端带空格、链接或未知类型字段没有被当作普通文本放行。KDBX 中实际生效的引用和插件也不同于外部管理器导入的字面文本。不能还原其含义时，该条来源仍保留。

Bitwarden JSON 的部分导入入口写入 Monica 本地库。比如样本中有一条未知成员和一条受限记录：预览列出各自原因，确认后只写其余五条，原文件不变。需要放进其他库的兼容条目，可再用跨库移动或复制。

在独立的合成 Android 测试用户内，传入 `retainPortabilityFixtures=true`、等于目标应用 ID 的 `isolatedPackage` 和该测试库的 `testMasterPassword`。运行 `createReopenAndCheckInteroperabilityFiles`、`encryptedZipAsksBeforeCopyingAndWrongPasswordWritesNothingForEveryDestination` 和 `reviewedMixedFileImportsAllFiveTypesAndSkipsOnlyWholeInvalidItems`。四个测试文件位于该应用的 `cache/cross-vault-fixtures/`：

| 合成文件 | 用途或打开密码 |
| --- | --- |
| `cross-vault.kdbx` | 登录、钱包、专用条目、附件、可签名的合成 Passkey、原生插件和别名。密码为 `Synthetic transfer fixture password`。使用测试专用的低成本 KDF。 |
| `cross-vault.mdbx.zip` | 通过 Monica「完整备份」创建的文件，包含 `vault.mdbx`、清单及加密附件目录；库密码与 KDBX 相同。在 Android 选「恢复 MDBX 完整备份」。在电脑上打开时，解压后保留目录结构，仅拷贝主文件可能丢失附件内容。 |
| `monica-local.enc.zip` | Monica 加密 ZIP 导入样本，含密码、隐藏字段、笔记、关联的 Passkey 和 8192 字节附件；密码为 `Synthetic ZIP password`。 |
| `bitwarden-mixed.json` | 无需密码，可用来复测“导入 5 条、跳过 2 条”。 |

两个文件库样本还包含 HOTP、mOTP、Yandex、Steam OTP、卡片编辑顺序，以及有条码的旅行证件。缺失附件或绑定的负例会在运行时单独创建，不混入用于成功往返的记录。

电脑端独立复验使用 [verify-cross-vault-samples.py](../../scripts/verify-cross-vault-samples.py)。安装 PyKeePass 与 cryptography 后，运行：

```text
python scripts/verify-cross-vault-samples.py SAMPLES --mdbx-cli PATH_TO_MDBX --keepassxc-cli PATH_TO_KEEPASSXC_CLI --extract-to NEW_DIRECTORY
```

这里的 `mdbx` 是 Monica MDBX 命令行。脚本核对两个库里的同一把通行密钥、PRF 推导、原生字段和附件内容，并保留解压后的完整 MDBX。也会在内存中独立解开 Monica 加密备份，核对关联的密钥和 8192 字节附件。四个输入文件的哈希在复验前后必须相同。JSON 的逐条导入和备份的错误密码重试另由 Android 设备用例验证。

KeePassXC 2.7.11 的对照实验：同一 SHA-256 凭据只保留标准 URI 或 KeePass 原生属性时都生成正确的 8 位码；同时存在旧式种子和设置时，它优先按 SHA-1 生成。修复后的文件仅在 SHA-1 时写该旧格式。上面的可选 `--keepassxc-cli` 参数会实际生成 SHA-1、SHA-256、SHA-512 和 Steam 的码，与独立计算的同一时间窗口结果逐一比较，并通过文件导出验证二进制附件。

旧版 Monica 已经写出的 SHA-2 验证码也有对照用例：同一条记录里五个旧字段和受保护的 URI 完全一致时允许迁出；故意只改其中一个种子时，拒绝移动，不在目标创建副本，并核对来源 KDBX 的原始字节不变。

在 MuMu（API 35，x86_64）上，普通版与 F-Droid 各通过 161 项设备用例及 135 项 JVM 测试。设备矩阵包含完整 MDBX 备份恢复与样本生成。另验证了大字号深色导入确认页，以及两个独立应用经本机 WebDAV 的发布与接收。混淆 Release 用隔离包名、前后相同的签名覆盖安装（普通版 334 → 335，F-Droid 333 → 335）；原密码能解锁，旧记录、新写入和旧备份恢复的记录均在新进程中读回。

另外用两个版本各自的同一主包，复测了截图中 **372 项** 的批量移动。模拟 Bitwarden 账号有 373 条合成登录，其中 372 条走密码列表使用的检查、批量 KDBX 写入及来源回收流程。按每条登录自己的目标 UUID 从文件核对用户名、密码、自定义字段顺序、值和隐藏标记；确认服务器仅回收选中的 372 条，未选记录的内容保持不变。此项通过设备测试调用列表的实际业务方法，未重演手指点选 372 条，也未使用反馈者的原库。

电脑端分别复验两版自己生成的文件：PyKeePass 4.1.1.post1 从每个 KDBX 读出 26 条记录，mdbx 0.2.0 从每个 MDBX 完整备份读出 25 条。逐项核对原生字段和保护位、二进制附件、SSH 密钥、Steam 扩展数据、卡片 PIN 与条码前导零。两个文件库中的 Passkey 均可签名，PRF 能打开同一份预先加密的数据。

对跨库能力的限制也做了负向验证：独立账单地址、支付账号没有 Bitwarden 对应类型；登录的布尔或链接字段、原生插件和未知结构不能当普通文本写入。密码历史不能完整写入目标时保留来源。对待发布的 MDBX 内嵌笔记，只有原登录未变、每个新附件的名称、大小、类型与摘要相符，才写入引用。

实际结果见[验证记录](cross-vault-portability-335-results.json)。这些用例没有连接商业 Bitwarden 实例或使用用户原库；不覆盖所有插件、未来字段或服务端并发。两个独立数据库之间没有原子事务；Bitwarden 的回收接口也没有原子修订条件。
