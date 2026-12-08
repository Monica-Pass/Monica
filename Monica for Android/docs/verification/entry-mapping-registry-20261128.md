# 密码库条目字段映射注册中心（2026-11-28）

2026-12-08 维护者复审另见 [PR #201 追加修复与验证](pr201-transfer-review-334.md)。下文保留原作者各轮记录；早期关于“批量确认后跳过报告”和 lint 基线刷新的结论已被该复审修正，不能作为最终实现的验收依据。

分支 `refactor/entry-mapping-registry`。首次交付基于 `33a3bda2e`，随后合入上游 `e141bbd39`；2026-12-07 的最终回归基于合并后的代码、第二至第四轮修复以及连接设备上发现的第五轮修复。分歧矩阵的现状基线见 [entry-mapping-divergence-20261128.md](entry-mapping-divergence-20261128.md)（仅对 `33a3bda2e` 成立）；评审项与后续处理见仓库根目录 `docs/residual-review-findings/refactor-entry-mapping-registry.md`。

## 行为

- **字段映射注册中心（写出的方向）**。`domain/entrymapping/` 用 22 个字段角色统一各库的字段语义，每个角色声明可比类型、多重性与有序性。KeePass、MDBX、Bitwarden 与 Monica 本地四个目标各登记一张写出映射，为每个角色给出明确结局：进入通道（含保护位）、提示，或显式声明的丢弃。注册表在构造时拒绝重复目标、缺失角色与未知角色。读入方向只保留接口 `VaultReadMapping`，没有实现。
- **写侧补通道**。
  - KeePass：批量创建路径补写此前只在更新路径写出的 Monica 字段（Passkey 绑定、收藏、排序、自定义图标、SSO 引用、绑定笔记）。批量复制的自定义字段随条目传入；副本 id 归零时按位置对齐。
  - MDBX：两个载荷写入器共用 `MdbxPasswordPayloadBuilder`，补齐 `sso_provider`、`is_favorite`、`created_at` 等键；`monica_password_encoding` 仍只由 Mdbx2 写入器产出。导入批次与数据库管理器的可移植传输经该构建器；编辑保存与批量复制走上游的原生编辑器通道。注册中心用 `VaultWriteRoute` 区分这两条通道，编辑器不写 `monica_entry_id`、`room_id`、`category_id` 等构建器专属键。
  - Bitwarden：新增 `monica_wifi_data` 与两个 SSO 键并支持读回；兼容分支的 SSH 私钥改为隐藏字段。
  - 复制物化：Monica 本地、Bitwarden 等 Room 行目标的新条目在 Room 提交相位内落库后，复制源条目的自定义字段行与密码历史行；挂点或提交失败时，这些行随 Room 行一并清除。MDBX 目标不经过该相位：批量复制把源条目的自定义字段随草稿交给原生编辑器分批提交，密码历史按提示类结局处理。
- **删源前确认**。移动执行路径与混合移动漏斗共用 `MappingDegradationGate`。目标映射声明为提示类结局的语义，在删除任何原条目之前弹出批量级确认对话框：按内容类型计数，可展开查看受影响条目，最多 8 行。取消、返回键、点击遮罩与自动锁定都中止整批，各部分按自身流型回滚。确认后重新校验会话与条目新鲜度；中止与删源失败都以“原条目已保留”类文案呈现。没有降级时不弹窗。
  - 触发条件按目标不同：移到 KeePass 只在条目有密码历史时提示；移到 MDBX 在跨库部分含密码历史、自定义图标或已归档的条目时提示（同库改夹不删源，不提示）；移到 Monica 本地通常不提示，但 KDBX 原库历史无法物化时会按源侧实际历史补提示。
  - **Bitwarden 不再每次提示**：排序与分类按上游语义登记为显式丢弃；图标与绑定链接仍为提示类结局。
  - 涉及 MDBX 的移动先做整批只读预检，再弹确认、再写入。无法随迁的绑定 TOTP、Passkey、绑定笔记或 SSO 引用会在确认前拒绝并保留源；传输层在锁内重复预检。部分批次中止会分别显示已删源与未删源数量，不再整批宣称源已保留。
  - 已归档的 MDBX 条目移到 Monica 分类时，在预检与确认后、传输前取消归档；失败或取消时按来源数据库刷新 MDBX 投影，并逐项恢复所有仍未移动来源的归档状态。移到 MDBX 的混合来源批次同样按来源恢复，非 MDBX 来源不会被误当作 MDBX 投影处理。
- **复制汇总**。复制后存在提示类结局时显示应用内汇总提示。通知通道保持仅计数，不携带降级内容。Bitwarden 服务端附件降级已接入现有同步问题报告，只保存标识、标题、角色与目标。
- **并发与取消**。确认门用 Mutex 串行化完整提示生命周期。前向重绑在一个 Room 事务内对归属/分类列做严格 compare-and-set；回滚改为逐行尽力恢复，缺失、已删除、并发冲突或写入失败只记录该行，其他幸存行继续恢复。回滚不完整时呈现专门文案，不再误报“原条目已完整保留”；验证阶段取消或报错时，不完整回滚作为 suppressed 附到主异常，结果面会遍历 suppressed/cause 找到该警告。移动漏斗与 UI 宽捕获优先重抛取消异常。原生提交后立即记录完成 id，后续发布或 journal 最终化失败不会把已移动条目重新归档；已存 receipt、no-op 与丢回包均核对原生 receipt。receipt 无法读取时按“状态不确定”呈现，不再宣称源保留；不确定 id 不参与归档恢复。直接删源与同库管理器移动复用持久化 journal。混合批量漏斗与补充传输不会把回滚不完整或状态不确定警告降成普通失败计数。
- **可移植密文与投影会话**。本地 Room 来源迁移到 MDBX 前，密码、验证器与卡片敏感字段会递归解开多层本地密文并重新包装为单层，避免把安装绑定密文写入原生库；无法解开或超过嵌套上限时拒绝迁移。提交后的投影刷新复用当前请求已认证的 `SecurityManager`，不再新建未认证实例；刷新仍在 `NonCancellable` 中尽力执行，失败不覆盖原生结局。
- **原生预检与计数**。MDBX/KeePass 同格式传输使用原生逐条捕获和原生绑定图预检，不经过会拒绝未知 MDBX 载荷键的 portable 解码；入向绑定检查覆盖 SSO 与 Passkey 引用。安全项目批量移动在同库写入或首个跨库传输前整批预检。同库 MDBX 分批改夹在原生提交与 Room 记账完成后才记录完成 id，取消不会把已移动条目误恢复为归档；同库-only 成功路径会刷新原生投影。跨库传输按来源删除提交里程碑计数，取消携带已完成数与 id；目标已验证且来源已删除后，最终化失败不改变移动结局。原生删源后的最终化失败也保留精确删源计数。提交后的投影重建失败只记录，不覆盖原生结果或阻断剩余批次；数据库管理器直连保留已完成 report，并在取消后按库尽力刷新。归档恢复逐项继续，比较原 ownership 与稳定 MDBX objectId，并排除已删源 id。
- **多语言**。提示只引用语义名称与条目标识，不含字段值。新增文案覆盖 22 个资源目录，计数文案使用复数资源。

## 同步上游与裁决

上游在同一时期把 MDBX 写入改为原生优先（Room 只是可重建的投影），并重写了涉及 MDBX 的移动路径。维护者裁决“决策跟随上游，把该修的都修掉”：保留上游的全新 Room id 与原生优先架构，不恢复旧 rebind，也不实现自动重绑；任何无法证明完整保留的跨库移动都在确认与写入前拒绝并保留源。

- 复制物化挂点只对 Room 提交相位有效；带挂点的原生 MDBX 调用直接失败，不被静默跳过。MDBX 批量复制改走 `PasswordRepository.insertNativeMdbxPasswordCopies`。
- 确认门移到上游可移植传输的调用之前。
- 目标已写出、仅删源失败的传输结果以“原条目已保留”类提示呈现。
- 修正了首次交付的一处缺陷：到 `575f22c52` 为止，MDBX 批量复制没有带上自定义字段，因为副本 id 已归零却被当作源条目去读字段。现已改为显式传入源条目，并由 `PasswordBatchDispatchGuardTest` 钉住。
- 第二轮修复覆盖注册中心写通道、绑定闭包、原生同格式预检、安全项目整批预检、部分成功计数、Bitwarden 显式丢弃与服务端降级 sink、确认门并发、KeePass 字段装载和 256 行上限。第三轮进一步修复回滚 CAS、同库取消计数、同库投影刷新与 MDBX→Monica 归档回归。第四轮补齐原生提交边界与 receipt 对账、状态不确定呈现、跨库取消计数、混合漏斗警告传播、投影刷新取消安全、逐项归档恢复、原 ownership/稳定 objectId 校验与 suppressed 呈现。完整项号见残留评审记录。

## 设计

- 注册中心的落点与接口沿 `domain/provider/` 的先例。目标类型是普通接口而非 sealed，JVM 测试因此能登记第五个合成目标来验证“新增目标不改复制/移动代码”。目标枚举、目标路由与按目标选择移动函数的分发仍在注册中心之外，`PasswordBatchDispatchGuardTest` 把这些有意保留的分支点逐一列出。
- 同一目标可注册多条写通道；默认路由保持既有查询兼容，MDBX 原生编辑器路由独立声明自身键集，不把构建器专属身份键误算为编辑器通道。
- 物化挂点只存在于“先 Room 后镜像”的提交路径。放在“先镜像后 Room”的路径会重新引入按新 id 读到空字段的缺陷，`PasswordMaterializationPhaseGuardTest` 以提交顺序与回滚顺序两重守护钉住。
- 降级报告只收录提示类结局；显式声明的丢弃不进报告，也不触发确认门。源侧无法物化的历史可通过额外的源级 Notice 收录，不改变目标映射的通道声明。
- 前向重绑与回滚使用同一组增量绑定列，但事务语义不同：前向必须整批原子成功；回滚必须逐行隔离，避免单行冲突阻断其他行的恢复。两条路径都不写标题、密码或备注等内容列。
- 涉及 MDBX 的传输规则沿用上游。本主题在传输层增加只读预检、确认门、提交里程碑、类型化提示与安全计数；同库改夹使用原生 MoveEntry，不重建载荷。

## 验证

本轮完成了 JVM 单元测试、本地构建、lint 和选定设备仪器测试。**完整设备回归未执行，维护者将自行手动冒烟**；已执行的设备范围、失败与修复见“设备回归”，正常界面冒烟受测试设备 Keystore 状态阻塞，未宣称完成真机验收。

### 主题定向 JVM 回归

最终主题回归为 **37 个测试类、238 例，0 失败，0 跳过**。

| 范围 | 主要测试类 | 钉住的内容 |
|---|---|---|
| 注册中心核心 | `EntryFieldRoleComparabilityTest`、`EntryFieldMappingRegistryTest`、`MonicaLocalWriteMappingTest`、`DomainVocabularyPurityTest` | 角色可比性元数据；四个目标可查询、第五合成目标可登记；映射覆盖全部角色；领域词汇纯度 |
| KeePass | `KeePassWriteMappingTest`、`KeePassRegistryCoverageTest`、`KeePassWriteMappingSpellingGuardTest`、`KeePassCreateOverlayAlignmentTest`、`KeePassBatchFieldPositionGuardTest` | 声明与权威字段表一致；创建/更新覆盖对齐；副本 id 归零时按位置取字段；尺寸不匹配与重复 id fail fast |
| MDBX | `MdbxWriteMappingTest`、`MdbxRegistryCoverageTest`、`MdbxPasswordEditorWriteMappingTest`、`MdbxPasswordPayloadBuilderTest`、`MdbxPayloadWriterParityTest`、`PasswordRepositoryNativeMdbxRouteTest`、`MdbxPasswordEditorPayloadTest` | 构建器与编辑器路由键集；原生行不进 Room 提交相位；256 行上限；绑定笔记预检；载荷编解码与自有键 |
| Bitwarden | `BitwardenWriteMappingTest`、`BitwardenRegistryCoverageTest`、`BitwardenPasswordSystemFieldsMappingTest`、`BitwardenCipherReadBackMappingTest`、`BitwardenMappingDegradationSinkTest`、`BitwardenSyncIssuesTest` | 系统字段与保护位；Wi-Fi/SSO 写出读回；排序与分类显式丢弃；服务端附件降级记录与迟到结果撤销 |
| 复制物化 | `PasswordMaterializationPhaseGuardTest`、`EntryCopyMaterializationTest`、`EntryMappingConsistencyTest`、`SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest` | 挂点位于 Room 提交相位；失败回滚顺序；复制与移动同语义；合成目标由注册驱动；MDBX 批量复制字段取自源条目 |
| 移动安全 | `MoveGateRollbackTest`、`MappingDegradationSummaryTest`、`MappingDegradationPluralsResolutionTest`、`MdbxMoveSafetyRegressionGuardTest`、`DatabaseManagerTransferPreflightTest`、`PasswordMoveBindingTransactionTest`、`MdbxMoveArchiveRecoveryTest`、`MdbxProjectionRefreshTest`、`MdbxListTransferProgressTest` | 确认门并发；删源前新鲜度；严格前向 CAS 与逐行尽力回滚；不完整回滚呈现与 suppressed 查找；原生预检与绑定闭包；取消完成计数；同库投影刷新；MDBX→Monica 归档顺序与回滚；22 个目录文案解析；原生提交后失败/取消计数；receipt/no-op 守护；全量提交后继续批次；管理器 report 保留；归档 ownership 与稳定 objectId 冲突；状态不确定传播与呈现；投影刷新取消安全；跨库里程碑去重 |

### 本地构建与全量单测

在 `Monica for Android/` 内执行，基线为上游 `e141bbd39`。下列全量对照执行于第四轮结束时；第五轮设备修复后复跑了主题定向 37/238、Debug/测试包构建与 lint，未重跑全量单测。

- `./gradlew :app:assembleDebug`：通过。
- `./gradlew :app:testDebugUnitTest`（全量）：678 个测试类、3833 例，79 失败，10 跳过。
- 基线对照：同一台机器上，上游 `e141bbd39` 的全量结果为 644 个测试类、3606 例，76 失败，10 跳过。逐用例对比，基线的 76 个失败用例在分支上全部复现，没有基线失败消失。
- 分支多出的 3 个失败均属于 `WebDavBackupDirectoryFailureTest`。该类在本机不稳定且与分支无关：基线全量 8 失败、分支全量 11 失败；基线与本分支单独运行同一类时都是 11 失败，失败集合完全相同。分支没有改动任何 WebDAV 或备份相关文件。
- 10 个跳过与基线相同。

失败用例分布（分支 79 例）：

| 类别 | 测试类（失败例数） | 例数 |
|---|---|---|
| 按源码原文断言的守护测试 | `MultiPasswordSaveRegressionGuardTest`（19）、`BiometricUnlockRegressionGuardTest`（4）、`SteamBoundaryGuardTest`（4）、`MdbxAndroidIntegrationGuardTest`（3）、`SteamMarketSensitiveActionGuardTest`（2），以及 `VersionMetadataRegressionGuardTest`、`AppCompilationPerformanceGuardTest`、`MdbxBatchOperationRegressionGuardTest`、`SteamExternalVaultStorageGuardTest`、`SteamLoginImportServiceGuardTest`、`CardWalletSwipeActionsGuardTest`、`LandscapeSafeAreaRegressionGuardTest`、`PasswordBatchAttachmentTransferRegressionGuardTest`、`SelectableTextRegressionGuardTest`、`SettingsVersionDisplayRegressionGuardTest`、`SteamMiniProfileBackgroundGuardTest`、`TotpSwipeSelectionRegressionGuardTest`、`WideMainContentInsetsGuardTest`、`PasswordAccountLabelRegressionGuardTest`、`PasswordEditorIdentityRegressionGuardTest`、`SystemBarContrastRegressionGuardTest`、`PasswordDisplayDeduplicationRegressionTest` 各 1 | 49 |
| 语言资源覆盖（上游新增文案未补齐部分语言目录） | `LocaleResourceCoverageTest`（3）、`ClassicalChineseResourceCoverageTest`（2） | 5 |
| 报错为网络错误或超时 | `WebDavBackupDirectoryFailureTest`（11，单独运行时同样失败）、`BitwardenSendReceiverApiTest`（6）、`BitwardenNotificationConnectionTest`（2） | 19 |
| 测试 JVM 堆上限 | `LocalPasswordKdfTest`（2）：全量运行时 `BitwardenKdfMemoryException` | 2 |
| 其他 | `InstalledIconPackParserTest`（3，纯 JVM 测试未 mock `XmlPullParserFactory`）、`MdbxAutofillReaderTest`（1） | 4 |

这些用例在基线上以相同方式失败，根因未在本主题内逐条定位。`main.yml` 的全量单测步本身是 `continue-on-error`（diagnostic），不是回归门；本主题新增用例全部通过。

### Lint 与 baseline

- `./gradlew :app:updateLintBaselineDebug --offline`：通过。baseline 随上游 AGP 从 lint 8.7.3 更新到 9.3.1，共 3564 条既有问题；本主题改动文件没有新增 baseline 条目。
- `./gradlew :app:lintDebug --offline`：通过。最终以单 worker、4 GiB 堆复跑通过；中途 daemon 异常消失与 3 GiB 堆耗尽均未计为通过，原始日志保留在本地。报告无新增 issue（757 errors、2807 warnings 由 baseline 过滤），`MissingQuantity` 为 0，`entry_mapping_*` 资源没有数量词警告。

### 设备回归（2026-12-07/08）

在 Android 15 / API 35 的 arm64 连接设备上，使用独立测试包 `takagi.ru.monica.autofilllandscapefd334.scrollfix` 和合成数据运行；原有 `takagi.ru.monica` 安装及其真实密码库未修改。测试包通过本地 Gradle init script 追加 application id suffix 构建，未修改仓库构建配置。

| 范围 | 结果 |
|---|---|
| `DatabaseManagerTransferTest` | 14/14 通过 |
| `MdbxManagerSelectionTest` | 4/4 通过 |
| `MdbxListTransferTest` | 3/3 通过 |
| `MultiPasswordMdbxPortabilityTest` 选定 4 例 | 4/4 通过 |
| `MdbxPasswordEditorInstrumentedTest` 12 个方法逐一运行 | 11 例首次通过；1 例首次报 `MDBX editor session expired`，单独复测通过。整类串行调用曾出现进程崩溃；未将复测冒过记为修复。后续测试包已积累合成数据，fixture 的空库前置条件阻止再次整类运行。 |
| `MdbxPasswordDetailPathTimingTest#ordinaryDetailWithoutGroup` | 1/1 通过；真实 `PasswordDetailScreen` 连续 5 次打开合成 MDBX 详情均未退回。 |
| `MdbxMovedEntryDetailInstrumentedTest` | 1/1 通过；本地条目移动至 MDBX 后，真实详情页保持打开并显示目标用户名。 |

设备回归发现并修复了以下问题：

- `DatabaseManagerTransferTest` 仍按旧的两参数 `onSourceCommitted` 签名编译失败；改为在 suspend `onProgress` 中模拟批次间源变更，避免在原生提交锁内使用 `runBlocking` 造成死锁。
- 本地多层密文经可移植迁移到 MDBX 时只解一层，导致安装绑定密文进入原生载荷；迁移前现在递归解开密码、验证器和卡片敏感字段，重新包装为单层，并保留嵌套上限与失败拒绝。
- 旧设备测试仍按移动前 Room id 查找目标行、并保留新写入的 `monica_password_encoding=plaintext-v1` 标记；已按上游新身份模型和旧载荷修复规则更新夹具。
- 提交后的投影刷新新建未认证 `SecurityManager`，在真实设备上触发 `SecureStorageUnavailableException`；现在复用当前 repository 的已认证实例，`MdbxListTransferTest` 全部通过。
- 为上述两项生产修复增加源码守护测试。最终将递归规范化收窄到本地 Room 来源后，复跑 `DatabaseManagerTransferTest` 14/14 与本地多层密文用例 1/1 通过。

正常界面启动冒烟未完成：测试包手动启动时设备显示“安全存储暂不可用”，与仪器测试期间 Keystore 超时/认证状态一致；未清除或替换任何密钥，也未据此宣称完整设备回归通过。2026-12-08 在 XSpace 的新空隔离包中完成正常启动、合成主密码解锁和移动后 MDBX 条目详情打开；用户此前报告的“点密码无反应”未在该隔离实例复现，原测试包因主密码不可确认未重新验证。临时诊断日志与种子数据已从源码和本地证据清理，设备重连后需卸载 XSpace 临时包。

### 远端 CI

- 分支已推送到 `refactor/entry-mapping-registry`。
- 手动触发 `main.yml` 与 `Android-Preview.yml` 均被 GitHub 返回 `422 Actions has been disabled for this repository`；`gh workflow run` 返回 `malformed version`，改用 workflow id 直接调用 dispatch API 后仍为同一 422。
- `GET /repos/aiguozhi123456/Monica/actions/permissions` 返回 `enabled: true`，两条工作流均为 `active`，但 dispatch 持续被拒绝；没有本轮 run id，不能宣称 CI 全绿。
- 需要维护者在仓库 Settings → Actions 检查并恢复手动触发权限后，再触发这两条工作流。本轮未开 PR、未推送 `v*`/`V*` 标签、未创建 Release。

## 需求覆盖

| 需求 | 证据 |
|---|---|
| R1 唯一注册点，读、写两组接口 | `EntryFieldMappingRegistry`、`VaultWriteMapping`、`VaultReadMapping`；`EntryFieldMappingRegistryTest` |
| R2 只实现写出方向 | 生产源码中 `VaultReadMapping` 无实现类 |
| R3 最小可比性元数据 | `EntryFieldRoleComparabilityTest` |
| R4 新增目标不改复制/移动代码 | `SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest` |
| R5 统一扩展语义，不静默丢失，提示不含值 | 四个 `*RegistryCoverageTest`；`MappingDegradationSummaryTest`；`MoveGateRollbackTest` |
| R6 审计分歧逐条归位 | 各映射测试类；现状基线见分歧矩阵审计（仅对 `33a3bda2e` 成立） |
| R7 复制与移动同一语义同结局 | `EntryMappingConsistencyTest`；复制漏斗与各移动路径共用同一报告计算函数 |
| R8 删源前确认，取消保源 | `MoveGateRollbackTest`、`MdbxMoveSafetyRegressionGuardTest`、`PasswordMoveBindingTransactionTest` |
| R9 不追溯改写，普通版与 F-Droid 共用 | 无数据迁移代码；F-Droid 端同步未执行，见“未验证范围” |
| R10 字段级 JVM 测试 | KeePass、MDBX、Bitwarden、Monica 本地四个映射测试类 |
| R11 安全边界不放宽 | 映射中的保护位声明与对照测试；`MdbxPayloadWriterParityTest`；确认后重新校验会话与条目 |
| R12 注册完备 | 四个 `*RegistryCoverageTest`；注册表构造期拒绝缺失角色 |
| R13 保真底线 | `EntryMappingConsistencyTest`。同步上游后，移入或移出 MDBX 不再保留 Room 行 id；无法随迁的绑定关系由预检拒绝并保源 |
| R14 词汇表单一 | `KeePassWriteMappingSpellingGuardTest`、`KeePassRegistryCoverageTest`、`DomainVocabularyPurityTest` |

## 未验证范围

- **完整设备回归未执行，维护者将自行手动冒烟**。本轮已在连接设备上运行选定仪器测试，但未完成正常界面全流程、覆盖升级、锁屏/后台/大字号/深浅主题人工冒烟，也未在真实用户密码库上验证。
- **MDBX 原生路径仅部分行为级验证**。选定设备仪器测试已覆盖原生编辑器、同格式管理器传输、列表迁移、附件与未知字段保留；仍未覆盖全部真实故障注入、跨端往返和覆盖升级。
- **MDBX 详情点击报告未在原测试包闭环**。新增移动后详情仪器测试通过，XSpace 真实 MainActivity 也可打开移动后条目；原测试包的主密码无法确认，且最终复测前设备断开，因此不将用户报告视为已修复或已否定。
- 涉及 MDBX 的可移植传输已在连接设备上验证本地↔MDBX、MDBX↔MDBX、KeePass↔MDBX 的选定场景；未验证全部来源/目标组合、真实远端与完整设备流程。
- 上游的仓库层现在拒绝把 MDBX 行直接重绑到其他库。MDBX 源条目移到 KeePass 或 Bitwarden 的既有路径在新基线上是否可用，未验证。
- F-Droid 端同步未执行（独立仓库）。
- 文言文目录 `values-b+lzh/strings_entry_mapping.xml` 为重写稿，译文未经母语审校；其余新增翻译同样未经母语审校。

## 建议冒烟清单

1. 移动删源前确认弹窗与取消回滚：单条与多条含密码历史的条目移到 KeePass，确认弹窗列出“密码历史”；取消后源保留、目标无副本；确认后删源完成。
2. 移到 MDBX：含密码历史的本地条目先弹确认，确认后目标有该条目、源进回收站；带历史或无法随迁绑定引用的 KeePass 条目在确认前被预检拒绝、源保留；同库改夹不弹窗。
3. 移动或复制到 Bitwarden：普通条目不因本地排序与分类弹出提示；含自定义图标或绑定链接时仍提示。
4. 多目标拆分批量移动（例如 KeePass 原库条目与 Monica 本地条目，目标为两个库）：只出现一个汇总确认；取消后两个目标都没有残留副本，源全部保留。
5. 真实库端到端往返：
   - 含自定义字段的条目批量复制到 MDBX，在原生端确认字段存在。这条路径在本轮重做，优先验证。
   - 含自定义字段的 KeePass 条目批量复制或移动到 MDBX、Bitwarden，在原生端确认字段存在。
   - 含密码历史的条目复制到 Monica 本地与 Bitwarden，确认目标有历史。
   - 含 Wi-Fi 或 SSO 信息的条目上传 Bitwarden 后读回，信息保持；MDBX 条目的 `sso_provider` 写入后能读回。
6. 取消与失败保源：确认窗弹出时锁屏或切后台触发自动锁定，整批中止且源保留；确认后制造删源失败，结果面提示原条目已保留。
7. 复制到有提示类结局的目标后出现汇总提示；英文下单条显示“1 entry carries”；切换俄语、波兰语、阿拉伯语核对数量词形；文言文界面下新文案显示正常。
8. 大字号与深浅主题下的确认对话框：展开条目列表，超过 8 行时显示溢出计数。
9. 批量移动通知只含计数，不含降级内容。
10. 一次复制超过 256 条到 MDBX：确认分批完成，结果计数与实际一致。
11. 带绑定 TOTP、Passkey、绑定笔记或 SSO 引用的条目跨库移动：确认对话框出现前即被预检拒绝，源条目与引用均保留；同库改夹不受影响。
12. 普通条目移动或复制到 Bitwarden：不再因本地排序与分类每次弹出提示；含图标或绑定链接时仍提示。
13. 多来源分批移动中后段失败：结果面分别显示已删源与未删源数量，不再整批宣称源已保留。
14. 单次原生 MDBX 更新或项目批量保存超过 256 行（含删除）：在首次写入前失败，不产生部分提交。
15. 已归档条目移动到 MDBX：确认前保持归档；取消或预检拒绝后归档状态不变，确认并成功后才取消归档。若同库多目标文件夹分批改夹中途失败或取消，已成功文件夹与失败文件夹分别计数，失败条目恢复归档。
16. 已归档 MDBX 条目移到 Monica 分类：确认前保持归档，传输前取消归档，成功后目标为未归档；取消或失败后仍未移动的源条目恢复归档，已删源条目不被重新归档。
17. 并发重绑保护：确认窗打开期间修改条目的归属、归档状态或删除条目，移动应中止而不覆盖新状态；仅编辑标题/密码等内容时，移动不能回退这些内容编辑。若回滚期间某行被并发删除或改绑，其他幸存行仍应恢复，结果面不得宣称全部绑定已恢复。
18. 原生移动提交后制造发布/同步失败、取消或丢回包：已移动或已删源条目不得被重新归档，结果计数不得改称“源全部保留”；receipt 无法核对时应提示状态不确定并阻止盲目重试。随后投影刷新失败不应把成功移动报成失败或跳过剩余批次。回滚恢复不完整时，结果面应提示重新加载并检查条目。

## 维护者备注

- Android Preview Build 按指定手动触发时会把 `preview` 标签强移到当前提交，并在 `aiguozhi123456/Monica` 发布或更新一个 Development Preview 预发布。这是该工作流的既有副作用；本任务没有推送任何 `v*`/`V*` 标签，没有开 PR，也没有由本任务直接创建其他 Release。
- 本地 `main` 已快进到上游 `e141bbd39`，但没有推送到 origin。是否同步由维护者决定。
- 设备回归仅使用独立测试包与合成数据；未清除或覆盖原有 Monica 安装。测试包保留在设备上，维护者可在不需要时自行卸载。
- F-Droid 独立仓库未同步。
