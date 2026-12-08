# 跨库条目复制/移动字段转换分歧矩阵审计（2026-11-28）

审计对象：写出方向（Room `PasswordEntry` 公共模型 → 目标原生库）在跨库复制/移动链路上的字段语义结局。本文是 `docs/plans/2026-11-28-001-refactor-entry-mapping-registry-plan.md` 归位表的"现状"对照基准；行号锚点基于提交 `33a3bda2e5509778df12265f21b66f7354f8fbc3`（审计当日工作树与 HEAD 一致）。

同步上游后的说明：分支随后合入了上游 `e141bbd39`，其中把 MDBX 写入改为原生优先，并把移入、移出 MDBX 改为数据库管理器的校验式可移植传输。本文的行号锚点，以及"移到 MDBX = rebind 同行并镜像""复制到 MDBX 按新条目 id 读 Room 字段行"等描述，只对 `33a3bda2e` 成立。现状差异记在仓库根目录 `docs/residual-review-findings/refactor-entry-mapping-registry.md` 的"同步上游后的变化"一节。

## 行为

语义 × 目标原生库的结局矩阵。记号：P = 通道保留；D(g) = 降级为其他形态；D(s) = 静默丢弃；D(n) = 丢弃但有提示；— = 无模型。

| 语义 | → KeePass KDBX（P-C） | → Monica 本地（P-B） | → MDBX（P-D） | → Bitwarden（P-E） |
|---|---|---|---|---|
| 标题/用户名/密码/备注 | P（Title/UserName/加密 Password/Notes；`KeePassPasswordEntryWriter.kt:179-184`） | P（行复制；密文复用 `PasswordViewModel.kt:3405`） | P（`website`/`username`/`password_plain`/`notes`；`Mdbx2Repository.kt:2461-2469`） | P（加密 name/username/password；`BitwardenSyncService.kt:1767-1788`） |
| URL | P（`URL` :182） | P | P（`website`） | P（uris + match=null，:1942-1944；app → `androidapp://` uri :1946-1951） |
| TOTP | D(g) → KeePass otp 字段并替换旧 otp 字段（`KeePassPasswordEntryWriter.kt:233-243`） | P（`authenticatorKey` 重编码 :3370） | P（`authenticator_key`，`Mdbx2Repository.kt:2477`；editor :90） | P（login `totp` otpauth 载荷 :1783-1785）；绑定的独立 TOTP 条目不克隆（仅 MDBX 克隆，`PasswordBatchMoveSupport.kt:1203-1205`、`PasswordViewModel.kt:4706`） |
| 自定义字段（用户） | **D(s)**：写侧只消费显式传入参数（:232），批量接线不传（`KeePassKdbxService.kt:1812` `customFieldsByEntryId[entry.id].orEmpty()`） | **P**（复制 :3407-3412；空标题/空值字段被静默过滤 :6196；UI 号源字段经 drafts 携带 :3433） | copy：**D(s)**（原生载荷按新条目 id 读 Room 行，`MdbxVaultStore.kt:2088`/`Mdbx2Repository.kt:2480`；复制管道无字段复制）· move/rebind：**P**（同 id，mirror 写出，`PasswordRepository.kt:433+`） | copy：**D(s)**（`loadPasswordCustomFields` 按新 id 读 → 空 :2144/:2230-2239）；原地更新：P |
| monica_* 扩展键 | P 冻结兼容字段（app/email/phone/地址组/卡组 :263-275），但 create 路径丢 passkey 绑定/收藏/排序/图标/SSO 引用/绑定笔记（仅 update overlay `buildMonicaPasswordFields` :83-96 写） | P（列随行；ui-id 链接有拦截 :3453-3458） | P（`passkey_bindings`/`ssh_key_data`/`login_type`，`Mdbx2Repository.kt:2478-2479`）但 `sso_provider` **D(s)**（两个载荷写入器均无该键；仅 editor `encode` :92 写、decode :48 读） | P（cipher 自定义字段 + legacy 别名 :2199-2227）；读侧优先恢复 monica_*（:779-801） |
| 附件 | P 写入 KDBX binaries，失败回滚（`LocalKeePassViewModel.kt:2874-2885`） | P 本地克隆 + 完整性校验 + 回滚（`PasswordBatchMoveSupport.kt:548-571`、:3491-3508） | P 本地克隆，同校验（:550-571）；MDBX 移动迁移镜像（:2966-2974） | **仅目标库会员**（:1206-1217）；非会员 copy：**D(s)**（无克隆、无上传、无提示） |
| 密码历史 | **D(s)**：新建 KDBX 条目无 history；仅 UI 号原库移动硬失败提示（`PasswordViewModel.kt:3426-3428` check 消息）= 该来源 D(n) | **D(s)**（历史行不复制到新 id） | **D(s)**（载荷无 history 通道） | **D(s)**：`prepareCreate` 从新条目（空）本地历史行播种（`BitwardenPasswordHistoryStore.kt:101-115`）；落地后的密码变更才被追踪 |
| 标签 | —（`PasswordEntry` 无标签列，`data/PasswordEntry.kt:33-153`） | — | — | — |
| 自定义图标 | **D(s)** create（仅 WIFI 有 `IRCommunication` 预置图标 :160-169；`MonicaCustomIcon*` update-only :93-95） | P（列保留） | **D(s)**（两个载荷写入器均无图标键） | **D(s)**（cipher 请求无图标） |
| SSH 密钥 | P `MonicaSsh*` + `MonicaLoginType=SSH_KEY`（:204-231） | P（`loginType`+`sshKeyData`） | P（`login_type` + `ssh_key_data`） | P 原生 type-5（`BitwardenSshKeyMapper.create` :20-33）；type-1 兼容分支 `monica_ssh_private_key` 为 TYPE_TEXT（:2217）而 SSH 分支为 TYPE_HIDDEN（:2187-2190）——保护位分歧 |
| WIFI | D(g) → `SSID` + `MonicaWifiData` JSON（:193-203） | P | P（`wifi_metadata`） | **D(s)**：cipher 构建无 WIFI 通道（`monica_login_type` 仅 SSH 早返回分支 :2181-2197 写） |
| SSO | P（`MonicaLoginType=SSO` + `SSO Provider` :277-279） | P（`ssoProvider` 保留） | D(s)（`sso_provider` 缺失于两个原生载荷写入器；editor-only） | **D(s)**：SSO 以普通 login 上传，无 provider 通道 |
| Passkey 绑定（条目上） | **D(s)** create（`MonicaPasskeyBindings` update-only :90） | P | P（`passkey_bindings`） | D(g) → 加密文本字段 `monica_passkey_bindings`（:2212）；`fido2Credentials` 恒空（:1787/:1841）——对比独立 passkey 经 `PasskeyMapper` 走原生 fido2 |
| UUID / 跨库链接 | P(g)：源 id+库+组 派生确定性 UUID（`stablePasswordMoveUuid` :88-95）；同库原生移动复用真实 UUID（:22-25） | **D(s)**：新 Room id，`replicaGroupId=null`（:3559） | 新原生 id；`replicaGroupId` 重新生成（`PasswordRepository.kt:365-368`） | 新 cipher UUID（服务端分配）；无源链接保留 |
| 分类/收藏/排序/归档 | **D(s)** create（MonicaIsFavorite/SortOrder/CategoryId update-only :83-87）；归档强清（`isArchived=false` :366） | P（isFavorite 保留；category=目标） | P 部分——`sort_order`/`category_id`/`is_favorite`/`created_at` 在 Mdbx2 写入器（:2471-2473），`MdbxVaultStore` 写入器缺 `is_favorite`/`created_at`（:2060-2090）——**两个 MDBX 写入器互相不一致** | P `favorite`（:1797）；category/sortOrder D(s) |

移动路径备注：KeePass→Monica 走 `moveKeePassPasswordsToMonicaCategoryAwait`（接线 :1275-1286）；Bitwarden→Monica = P-B + 源 cipher 删除（:1287-1297）；→MDBX 移动 rebind 同行并镜像（:2933-2983，源删除 :2979-2982）；→KeePass 移动 = `movePasswordEntriesToKdbx`（同库原生搬迁保 UUID :2987-3047；跨库 legacy upsert :3049-3069）+ `finalizePasswordsWrittenToKeePassAwait` 重绑定并排队源 cipher 删除（:2854-2915）。

**主要分歧**（按损害排序）：

1. 用户自定义字段仅 Monica 本地目标保留；批量复制到 KeePass/MDBX/Bitwarden 以及任何进入 KDBX 的移动全部静默丢弃。KeePass 写侧只消费从未被批量接线传入的字段列表（`KeePassKdbxService.kt:1812`）；MDBX/Bitwarden 写侧按新条目 id 读 Room 行而复制管道未先物化（`MdbxVaultStore.kt:2088`、`BitwardenSyncService.kt:2144`）。同一语义在移动到 MDBX 时保留（rebind 同 id，`PasswordRepository.kt:433+`）——同源条目四种结局。
2. 历史仅在一个角落有提示，其余全部静默丢失：仅 Monica 原库（UI 号）KeePass 条目移动硬失败（`PasswordViewModel.kt:3426-3428`）；批量复制在所有目标落为空历史（新建 KDBX 无 history、MDBX 载荷无通道、Bitwarden 从空行播种 :101-115、Monica 本地不复制历史行）。
3. 身份类型通道不对称：WIFI 与 SSO 无 Bitwarden 通道（cipher 构建仅在 SSH 早返回分支写 `monica_login_type`，:2181-2197）；`sso_provider` 同时缺失于两个 MDBX 载荷写入器（仅 editor `encode` :92 写）。
4. Passkey 绑定逐目标不同：Bitwarden 存单个加密文本字段（fido2 恒空 :1787）；KDBX create 整体丢弃（update-only :90）；MDBX 保 JSON。
5. 附件三种结局：KDBX binaries + 回滚（`LocalKeePassViewModel.kt:2874-2885`）；本地克隆 + 校验 + 回滚（:548-571）；Bitwarden 会员门禁——非会员复制在调用点静默丢失附件（`PasswordBatchMoveSupport.kt:1206-1217`）。绑定独立 TOTP 仅 MDBX 目标克隆（:1203-1205、:4706）。
6. 仅存于 Room 行的元数据：自定义图标被全部原生写入器丢弃；收藏/排序/归档由 KDBX update 路径与 Mdbx2 载荷写、KDBX create 与 `MdbxVaultStore` 载荷不写；两个 MDBX 载荷写入器键集互相分歧（`MdbxVaultStore` 缺 `monica_entry_id`/`password_group_id`/`monica_password_encoding`/`is_favorite`/`created_at`）；`ssoRefEntryId`/`boundNoteId` 链接仅 Monica 本地复制保留。

## 设计

写侧五条路径（行号锚点基于 `33a3bda2e`）：

- **P-A 批量复制** — `ui/password/PasswordBatchMoveSupport.kt` `buildCopiedEntryForTarget`（:224-441，逐目标接线 :1096-1218；`executePasswordBatchCopy` :488-579）。`entry.copy()` 仅重置绑定列，全部内容列随行；实际存活取决于目标写侧。附件克隆后处理（:548-571）仅 Monica/MDBX 目标；绑定 TOTP 克隆仅 MDBX（:1203-1205）；Bitwarden 附件仅会员上传（:1206-1217）。
- **P-B Monica 本地复制** — `PasswordViewModel.copyPasswordToMonicaLocal`（:3395-3414）→ `buildMonicaLocalCopy`（:3541-3565）+ 密文复用（:3405）+ `copyCustomFieldsForEntryCopy`（:3407-3412 → :6189-6207，过滤空标题/空值 :6196）。Bitwarden 移动变体 `moveBitwardenPasswordToMonicaLocal`（:3484-3539）。UI 号原库移动 `transferOriginalKeePassPasswords`（:3423-3451）：字段经 `store.fields`（:3433/:3438）、明文校验（:3441）、回滚（:3443-3446）。
- **P-C KeePass 写侧** — `keepass/KeePassCrossDatabaseTransfer.kt` `bindPasswordToTarget`（:16-47，确定性 UUID :88-95，同库复用 :22-25；仅清 Bitwarden 绑定）。字段模型：`keepass/KeePassPasswordEntryWriter.kt` `buildEntryFields`（:172-245）与 update-only overlay `buildMonicaPasswordFields`（:83-95）；update 消费 `KeePassFieldRegistry` 谓词（:138-144）；冻结拼写 `KeePassCompatibilityFieldNames.kt:7-68`；`KeePassKdbxService.addOrUpdatePasswordEntries` 消费 `customFieldsByEntryId`（:1812）。
- **P-D MDBX 写侧** — `repository/MdbxVaultStore.kt` `passwordEntryMutation`（:2057-2104）与 `repository/Mdbx2Repository.kt` `passwordMutation`（:2436-2495，实名非 entryMutation）构建 JSON 载荷；`MdbxPasswordContentFields.writeTo/readInto`（:8-50）携 12 内容键；`MdbxPasswordEditorPayload.encode/decode`（:71-140/:32-56）是唯一写/读 `sso_provider`（:92/:48）的通道。移动 rebind：`movePasswordsToMdbxFoldersAwait`（`PasswordViewModel.kt:2933-2983`）保留 Room id。
- **P-E Bitwarden 写侧** — `bitwarden/service/BitwardenSyncService.kt` `passwordEntryToCipherRequest`（:1750-1801）/ `passwordEntryToCipherUpdateRequest`（:1805-1854，实名非 ToUpdateRequest）；`buildPasswordSystemFields`（:2168-2228）SSH 早返回（:2181-2197）与非 SSH `monica_*` 键组；`buildEncryptedPasswordCustomFields`（:2138-2157）默认按条目 id 读用户字段（:2144）；URI 构建（:1925-1956）；`fido2Credentials = emptyList()`（:1787/:1841）；历史播种 `BitwardenPasswordHistoryStore.prepareCreate`（:101-115）。

**复核补充结论（本审计新增验证）**：

1. **legacy MDBX 载荷写入器当前无生产写入路径**：`MdbxRepositoryRouter.repositoryFor` 对 `KOTLIN_MDBX1` 库抛 `MdbxLegacyUnavailableException`（`MdbxRepositoryRouter.kt:282`，应用源码无捕获点）；`repositoryForEntry` 仅对空 `mdbxDatabaseId` 条目返回 legacy 仓储（:287-288），而 `MdbxVaultStore.passwordEntryMutation` 对空 id 直接 no-op（`MdbxVaultStore.kt:2058`）；`MdbxViewModel` 对 `legacyVaultStore` 的直接调用均为文件级 validate/prepare/apply/read 操作，无 upsert 调用。rescue 路径的行携带非空 `mdbxDatabaseId`，经 router 落到 Mdbx2。
2. **移动执行共三条路径**（R8 确认门的接入门面）：(a) `executeMixedPasswordBatchMove` 漏斗（`PasswordBatchMoveMixedSupport.kt`，五个调用点：自身 :182、`PasswordCategoryFolderTransferSupport.kt:436`、`PasswordBatchMoveSupport.kt:1009` 混合选择分支、`PasswordListContent.kt:1780`、`VaultV2Pane.kt:4486/:4571`）；(b) `PasswordBatchMoveSupport` 的 passwords-only 内联移动分支（:1220-1418，`hasMixedSelection` else 臂，直调 `movePasswordEntriesToKdbx`/`movePasswordsToBitwardenFolderAwait`/`movePasswordsToMdbxDatabaseAwait`）；(c) 附件感知拆分移动路径（:902-983，`return@launch` 提前返回）。

## 验证

- 锚点来源：2026-11-28 行为审计（本地证据底稿）+ 当日按本文所列函数实名与两处复核结论对 `33a3bda2e` 工作树的逐条复核。
- 本文为"现状"基线，不记载任何修复；目标结局见计划文档归位表。`sso_provider` 在 Mdbx2 载荷写入器缺失、SSH 兼容分支保护位分歧等条目均以函数实名与行号锚定，可独立复核。
- 后续格式演进时按计划 R12 以"原生写入模型字段清单 ↔ 注册覆盖"对照测试维护本矩阵。
