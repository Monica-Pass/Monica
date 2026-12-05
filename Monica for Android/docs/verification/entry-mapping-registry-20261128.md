# 密码库条目字段映射注册中心（2026-11-28）

分支 `refactor/entry-mapping-registry`。首次交付基于 `33a3bda2e`（代码提交 `88d10aa56`、文档提交 `575f22c52`），随后合入上游 `e141bbd39`；除特别注明外，本文的验证结果对应合并后的代码。分歧矩阵的现状基线见 [entry-mapping-divergence-20261128.md](entry-mapping-divergence-20261128.md)（仅对 `33a3bda2e` 成立）；评审后未应用的发现与同步上游后的变化见仓库根目录 `docs/residual-review-findings/refactor-entry-mapping-registry.md`。

## 行为

- **字段映射注册中心（写出的方向）**。`domain/entrymapping/` 用 22 个字段角色统一各库的字段语义，每个角色声明可比类型、多重性与有序性。KeePass、MDBX、Bitwarden 与 Monica 本地四个目标各登记一张写出映射，为每个角色给出明确结局：进入通道（含保护位）、提示，或显式声明的丢弃。注册表在构造时拒绝重复目标、缺失角色与未知角色。读入方向只保留接口 `VaultReadMapping`，没有实现。
- **写侧补通道**。
  - KeePass：批量创建路径补写此前只在更新路径写出的 Monica 字段（Passkey 绑定、收藏、排序、自定义图标、SSO 引用、绑定笔记）。批量复制的自定义字段随条目传入；副本 id 归零时按位置对齐。
  - MDBX：两个载荷写入器共用 `MdbxPasswordPayloadBuilder`，补齐 `sso_provider`、`is_favorite`、`created_at` 等键；`monica_password_encoding` 仍只由 Mdbx2 写入器产出。同步上游后，导入批次与数据库管理器的可移植传输仍经该构建器；编辑保存与批量复制走上游的原生编辑器通道。
  - Bitwarden：新增 `monica_wifi_data` 与两个 SSO 键并支持读回；兼容分支的 SSH 私钥改为隐藏字段。
  - 复制物化：Monica 本地、Bitwarden 等 Room 行目标的新条目在 Room 提交相位内落库后，复制源条目的自定义字段行与密码历史行（`PasswordRepository.insertPasswordEntry` 与 `insertPasswordEntries` 的 `onEntryPersisted` 挂点）；挂点或提交失败时，这些行随 Room 行一并清除。MDBX 目标不经过该相位：批量复制把源条目的自定义字段随草稿交给原生编辑器分批提交，密码历史按提示类结局处理。
- **删源前确认**。移动执行路径（目标为 KeePass、MDBX、Bitwarden 或 Monica 本地）与混合移动漏斗共用 `MappingDegradationGate`。目标映射声明为提示类结局的语义，在删除任何原条目之前弹出批量级确认对话框：按内容类型计数，可展开查看受影响条目，最多 8 行。取消、返回键、点击遮罩与自动锁定都中止整批，各部分按自身流型回滚。确认后重新校验会话与条目新鲜度；中止与删源失败都以“原条目已保留”类文案呈现。没有降级时不弹窗。
  - 触发条件按目标不同：移到 KeePass 只在条目有密码历史时提示；移到 MDBX 在跨库部分含密码历史、自定义图标或已归档的条目时提示（同库改夹不删源，不提示）；移到 Monica 本地不提示。
  - **移到或复制到 Bitwarden 目前每次都提示**：排序与分类在该目标被声明为提示类结局，而它们对每条条目恒出现（见“维护者需裁决的事项”第 2 项）。
  - 涉及 MDBX 的移动走上游的校验式可移植传输：目标写出并读回之后才删源。该传输对无法无损搬运的 KeePass 源条目（带历史、自定义图标、标签等）整条拒绝并保留源。
- **复制汇总**。复制后存在提示类结局时显示应用内汇总提示。通知通道保持仅计数，不携带降级内容。
- **多语言**。提示只引用语义名称与条目标识，不含字段值。新增文案覆盖 22 个资源目录，三条计数文案使用复数资源。

## 同步上游（2026-12-06）

上游在同一时期把 MDBX 写入改为原生优先（Room 只是可重建的投影），并重写了涉及 MDBX 的移动路径。合并时的适配逐条记在残留清单的“同步上游后的变化”一节，要点：

- 复制物化挂点只对 Room 提交相位有效；带挂点的原生 MDBX 调用直接失败，不被静默跳过。MDBX 批量复制改走 `PasswordRepository.insertNativeMdbxPasswordCopies`。
- 确认门移到上游可移植传输的调用之前。
- 目标已写出、仅删源失败的传输结果以“原条目已保留”类提示呈现。
- **修正了首次交付的一处缺陷**。到 `575f22c52` 为止，MDBX 批量复制没有带上自定义字段：副本的 id 已归零，却被当作源条目去读字段，物化函数因此直接返回。首次交付的发行说明与本文上一版在这条路径上表述有误。现已改为显式传入源条目，并由 `PasswordBatchDispatchGuardTest` 钉住。

## 设计

- 注册中心的落点与接口沿 `domain/provider/` 的先例。目标类型是普通接口而非 sealed，JVM 测试因此能登记第五个合成目标来验证“新增目标不改复制/移动代码”。目标枚举、目标路由与按目标选择移动函数的分发仍在注册中心之外，`PasswordBatchDispatchGuardTest` 把这些有意保留的分支点逐一列出。
- 物化挂点只存在于“先 Room 后镜像”的提交路径。放在“先镜像后 Room”的路径会重新引入按新 id 读到空字段的缺陷，`PasswordMaterializationPhaseGuardTest` 以提交顺序与回滚顺序两重守护钉住。原生 MDBX 行不经该路径，`PasswordRepositoryNativeMdbxRouteTest` 钉住“带挂点即失败、不写 Room 行”。
- 降级报告只收录提示类结局；显式声明的丢弃不进报告，也不触发确认门。
- 降级呈现只走应用内表面。批量通知在锁屏可见，因此保持仅计数。
- 涉及 MDBX 的传输规则沿用上游。本主题不改变上游的传输，只在它之前加确认门、在它之后补类型化提示。

## 验证

本轮只做了 JVM 单元测试、本地构建与远端 CI。**设备回归未执行，维护者将自行手动冒烟**，见“未验证范围”与“建议冒烟清单”。

### 新增测试

27 个测试类共 144 例，全部通过。

| 范围 | 测试类 | 例数 | 钉住的内容 |
|---|---|---|---|
| 注册中心核心 | `EntryFieldRoleComparabilityTest`、`EntryFieldMappingRegistryTest`、`MonicaLocalWriteMappingTest`、`DomainVocabularyPurityTest` | 15 | 角色的可比性元数据；四个目标可查询、第五合成目标可登记；Monica 本地映射覆盖全部角色；`domain/entrymapping/` 的生产源码不出现格式拼写 |
| KeePass | `KeePassWriteMappingTest`、`KeePassRegistryCoverageTest`、`KeePassWriteMappingSpellingGuardTest`、`KeePassCreateOverlayAlignmentTest`、`KeePassBatchFieldPositionGuardTest` | 20 | 声明与 `KeePassFieldRegistry` 一致；声明里的字段拼写在权威文件中可解析；创建路径与更新路径写出的覆盖字段对齐；副本 id 归零时按位置取字段 |
| MDBX | `MdbxWriteMappingTest`、`MdbxRegistryCoverageTest`、`MdbxPasswordPayloadBuilderTest`、`MdbxPayloadWriterParityTest`、`PasswordRepositoryNativeMdbxRouteTest` | 32 | 声明通道与共享载荷构建器的键集一致；两个写入器都委托构建器；legacy 写入器不产出 `monica_password_encoding`；原生 MDBX 行不进 Room 提交相位、带挂点即失败、复制按编辑器行数上限分批、Room 行仍走挂点 |
| Bitwarden | `BitwardenWriteMappingTest`、`BitwardenRegistryCoverageTest`、`BitwardenPasswordSystemFieldsMappingTest`、`BitwardenCipherReadBackMappingTest`、`BitwardenMappingDegradationSinkTest` | 28 | 声明通道与实际产出的系统字段一致；保护位；Wi-Fi 与 SSO 键的写出和读回；附件被跳过时的降级记录接口 |
| 复制物化 | `PasswordMaterializationPhaseGuardTest`、`EntryCopyMaterializationTest`、`EntryMappingConsistencyTest`、`SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest` | 22 | 挂点位于 Room 提交相位内且早于镜像读取；失败时的回滚顺序；复制与移动共用同一映射；合成目标的降级派生只由注册驱动；MDBX 批量复制的字段取自源条目 |
| 删源前确认 | `MoveGateRollbackTest`、`MappingDegradationSummaryTest`、`MappingDegradationPluralsResolutionTest` | 27 | 空降级不弹窗；取消与各种 dismissal 同路回滚；再核验中止与删源失败浮现在结果面；基于传输的 MDBX 移动先过门再传输；通知仅计数；摘要不含字段值；22 个目录的文案与复数契约；18 种语言逐复数类别解析 |

### 本地构建与全量单测

在 `Monica for Android/` 内执行，基线为上游 `e141bbd39`。

- `./gradlew :app:assembleDebug`：通过。
- `./gradlew :app:testDebugUnitTest`（全量）：671 个测试类、3755 例，77 失败，10 跳过。
- 基线对照：同一台机器上，上游 `e141bbd39` 的全量结果为 644 个测试类、3606 例，76 失败，10 跳过。逐用例对比，基线的 76 个失败用例在分支上以相同原因失败；分支没有新增失败用例，相对基线多出的 149 例全部通过。
- 分支多出的 1 个失败是 `WebDavBackupDirectoryFailureTest.subfolderOffMissingAddressFailsWithoutCreatingIt`。该类在本机不稳定且与分支无关：基线全量 8 失败、分支全量 9 失败，而在基线与分支上**单独各运行一次都是 11 失败，失败集合相同**，这一例在基线的单独运行中同样失败。分支没有改动任何 WebDAV 或备份相关文件。
- 全量运行之后只改了一处文档注释。最终树上重跑了本主题的测试类，全部通过。
- 10 个跳过与基线相同。

失败用例的分布（基线 76 例，分支多出上述 1 例）：

| 类别 | 测试类（失败例数） | 例数 |
|---|---|---|
| 按源码原文断言的守护测试 | `MultiPasswordSaveRegressionGuardTest`（19）、`BiometricUnlockRegressionGuardTest`（4）、`SteamBoundaryGuardTest`（4）、`MdbxAndroidIntegrationGuardTest`（3）、`SteamMarketSensitiveActionGuardTest`（2），以及 `VersionMetadataRegressionGuardTest`、`AppCompilationPerformanceGuardTest`、`MdbxBatchOperationRegressionGuardTest`、`SteamExternalVaultStorageGuardTest`、`SteamLoginImportServiceGuardTest`、`CardWalletSwipeActionsGuardTest`、`LandscapeSafeAreaRegressionGuardTest`、`PasswordBatchAttachmentTransferRegressionGuardTest`、`SelectableTextRegressionGuardTest`、`SettingsVersionDisplayRegressionGuardTest`、`SteamMiniProfileBackgroundGuardTest`、`TotpSwipeSelectionRegressionGuardTest`、`WideMainContentInsetsGuardTest`、`PasswordAccountLabelRegressionGuardTest`、`PasswordEditorIdentityRegressionGuardTest`、`SystemBarContrastRegressionGuardTest`、`PasswordDisplayDeduplicationRegressionTest` 各 1 | 49 |
| 语言资源覆盖（上游新增文案未补齐部分语言目录） | `LocaleResourceCoverageTest`（3）、`ClassicalChineseResourceCoverageTest`（2） | 5 |
| 报错为网络错误或超时 | `WebDavBackupDirectoryFailureTest`（8，单独运行时不稳定）、`BitwardenSendReceiverApiTest`（6）、`BitwardenNotificationConnectionTest`（2） | 16 |
| 测试 JVM 堆上限 | `LocalPasswordKdfTest`（2）：全量运行时 `BitwardenKdfMemoryException` | 2 |
| 其他 | `InstalledIconPackParserTest`（3，纯 JVM 测试未 mock `XmlPullParserFactory`）、`MdbxAutofillReaderTest`（1） | 4 |

这些用例在基线上以相同方式失败，根因未在本主题内逐条定位。其中 `MultiPasswordSaveRegressionGuardTest.mdbxBatchMoveAndCopyUseSingleCommitBatchPaths` 的首个断言钉着上游已删除的 `updateMdbxDatabaseForPasswords` 实现；本分支在该测试里的断言已随合并同步到新的调用形态，但整个用例在基线与分支上同样失败。

### 远端 CI

仓库 `aiguozhi123456/Monica`，合并提交 `e73a7316b`，均为 `workflow_dispatch` 手动触发。

| 工作流 | Run | 结论 | 实际执行到的检查 |
|---|---|---|---|
| Android Preview Build | [47564633855](https://github.com/aiguozhi123456/Monica/actions/runs/47564633855) | 通过 | Rust JNI 双 ABI 构建、MDBX3 运行时来源校验、签名密钥校验、Release（R8）构建、JNI 打包校验、预发布发布 |
| Android CI debug | [47564629667](https://github.com/aiguozhi123456/Monica/actions/runs/47564629667) | **失败于 `Run lint`** | lint；其后的 lansync 子集、全量单测（diagnostic）与 `assembleDebug` 未执行 |

Android CI debug 的 lint 步失败不是本分支引入的：

- 远端 lint 报 651 errors，与本地对新基线 `e141bbd39` 和对本分支各自运行 lint 得到的 error 数相同；逐条对比两份本地报告，error 条目完全相同（见“lint 对照”）。上游 `main` 最新一次该工作流的运行 [47489137595](https://github.com/Monica-Pass/Monica/actions/runs/47489137595)（提交 `7b8de72d2`）同样失败。
- warning 数远端为 2024，本地为 2003；两份本地报告之间唯一有差异的类别是 `MissingQuantity`，由本分支引入 15 条。远端与本地的 warning 差异没有逐条对比。

因此该工作流的 lansync 子集、全量单测与 `assembleDebug` 没有远端证据，由上文本地全量单测与 `assembleDebug` 承担。`main.yml` 的全量单测步本身是 `continue-on-error`（diagnostic），不是回归门。

### lint 对照

同一台机器上分别对合并后的分支与上游 `e141bbd39` 运行 `./gradlew :app:lintDebug`：

| 树 | errors | warnings |
|---|---|---|
| 上游 `e141bbd39` | 651 | 1988 |
| 合并后的分支 | 651 | 2003 |

- 逐条对比 error（按规则 id、消息与文件，忽略行号）：两边完全相同，本分支没有新增或减少任何一条 error。
- warning 多出 15 条，全部是 `MissingQuantity`（es、fr、it、pt、pt-rBR 的三条复数资源未定义 `many`；上游基线已有 4 条同类警告）。`MissingQuantity` 不阻断构建，见“维护者需裁决的事项”第 5 项。

### 需求覆盖

| 需求 | 证据 |
|---|---|
| R1 唯一注册点，读、写两组接口 | `EntryFieldMappingRegistry`、`VaultWriteMapping`、`VaultReadMapping`；`EntryFieldMappingRegistryTest` |
| R2 只实现写出方向 | 生产源码中 `VaultReadMapping` 无实现类 |
| R3 最小可比性元数据 | `EntryFieldRoleComparabilityTest` |
| R4 新增目标不改复制/移动代码 | `SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest`（注册中心之外保留的分发点已逐一列出） |
| R5 统一扩展语义，不静默丢失，提示不含值 | 四个 `*RegistryCoverageTest`；`MappingDegradationSummaryTest`；`MoveGateRollbackTest`（通知仅计数） |
| R6 审计分歧逐条归位 | 上表各测试类；现状基线见分歧矩阵审计（仅对 `33a3bda2e` 成立） |
| R7 复制与移动同一语义同结局 | `EntryMappingConsistencyTest`；复制漏斗与各移动路径共用同一报告计算函数 |
| R8 删源前确认，取消保源 | `MoveGateRollbackTest`（17 例） |
| R9 不追溯改写，普通版与 F-Droid 共用 | 无数据迁移代码；F-Droid 端同步未执行，见“未验证范围” |
| R10 字段级 JVM 测试 | KeePass、MDBX、Bitwarden、Monica 本地四个映射测试类 |
| R11 安全边界不放宽 | 映射中的保护位声明与对照测试；`MdbxPayloadWriterParityTest`；确认后重新校验会话与条目（`MoveGateRollbackTest`） |
| R12 注册完备 | 四个 `*RegistryCoverageTest`；注册表构造期拒绝缺失角色 |
| R13 保真底线 | `EntryMappingConsistencyTest`（Monica 本地自定义字段为保护通道、MDBX 载荷标识通道、KeePass 确定性 UUID）。同步上游后，移入或移出 MDBX 不再保留 Room 行 id，这条锚点已由上游推翻，见裁决事项第 3 项 |
| R14 词汇表单一 | `KeePassWriteMappingSpellingGuardTest`、`KeePassRegistryCoverageTest`、`DomainVocabularyPurityTest` |

### 未验证范围

- **设备回归未执行，维护者将自行手动冒烟**。未在任何设备或模拟器上运行本分支，包括覆盖升级验证。
- **MDBX 原生路径没有行为级验证**。`insertNativeMdbxPasswordCopies` 经上游的原生编辑器提交，需要 MDBX 运行时；JVM 测试只钉住路由与参数契约（不写 Room 行、带挂点即失败、分批上限），字段是否随草稿正确写到原生库未经运行验证。
- 涉及 MDBX 的移动依赖上游的可移植传输。本主题只加了确认门与类型化提示，没有验证传输本身。
- 上游的仓库层现在拒绝把 MDBX 行直接重绑到其他库。MDBX 源条目移到 KeePass 或 Bitwarden 的既有路径在新基线上是否可用，未验证。
- F-Droid 端同步未执行（独立仓库）。
- 文言文目录 `values-b+lzh/strings_entry_mapping.xml` 为重写稿，译文未经母语审校；其余新增翻译同样未经母语审校。

### 建议冒烟清单

1. 移动删源前确认弹窗与取消回滚：单条与多条含密码历史的条目移到 KeePass，确认弹窗列出“密码历史”；取消后源保留、目标无副本；确认后删源完成。
2. 移到 MDBX：含密码历史的本地条目先弹确认，确认后目标有该条目、源进回收站；带历史的 KeePass 条目在确认后被上游传输拒绝、源保留；同库改夹不弹窗。
3. 移动或复制到 Bitwarden：确认每次都出现提示这一现状是否符合预期（见裁决事项第 2 项）。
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

### 维护者需裁决的事项

1. **Android CI debug 无法转绿**。lint 的 error 是仓库存量，集中在与本主题无关的页面：上游 `e141bbd39` 自身是 651 个 error（旧基线为 616），逐条对比本分支没有新增任何一条，上游 `main` 最新一次该工作流的运行（[47489137595](https://github.com/Monica-Pass/Monica/actions/runs/47489137595)）同样以失败结束。要让该工作流通过需要仓库级处理：集中修复，或更新 `lint-baseline.xml`。两者都超出本主题范围，未执行。
2. **移到或复制到 Bitwarden 每次都提示**。排序与分类被声明为提示类结局，且对每条条目恒出现。改为显式声明的丢弃会改变计划归位表里 Bitwarden 一列的锚点，需要产品裁决。
3. **评审遗留的设计裁决**。原有 7 项（拆分批次的部分结局呈现、确认窗期间的并发编辑覆盖、绑定关系悬空引用、KeePass 原库历史到 Monica 本地无提示、Bitwarden 服务端降级记录未接线等），加上同步上游新增的 5 项，逐条见 `docs/residual-review-findings/refactor-entry-mapping-registry.md`。新增的第 16 项（移入或移出 MDBX 后绑定在密码上的 TOTP 引用悬空，且不进确认门）关系到数据完整性，建议优先裁决。
4. **主题外的既有测试改动**：`6bd14cf23` 让 `DefaultLanguageResourceTest` 跳过 `translatable="false"` 的资源，与 `LocaleResourceCoverageTest` 的排除口径一致。请评审时确认这一对齐。
5. **新增 15 条 `MissingQuantity` lint warning**。给默认目录与五个语言目录补 `many` 即可消除，但法语、葡萄牙语、文言文的资源守护要求翻译目录的数量类别与默认目录一致，默认目录也得带上用不到的 `many`。未处理。
6. **Android Preview Build 的副作用**：按指定触发的该工作流会把 `preview` 标签强移到当前提交，并在 `aiguozhi123456/Monica` 发布或更新一个 Development Preview 预发布。本轮它指向合并提交 `e73a7316b`，预发布为 Development Preview (build.202612052019)。未推送任何 `v*`/`V*` 标签，未创建其他 Release，未开 PR。
7. **本地 `main` 已快进到上游 `e141bbd39`，但没有推送到 origin**。推 `main` 会触发 fork 上的 CI 与预览发布流水线，是否同步由维护者决定。
