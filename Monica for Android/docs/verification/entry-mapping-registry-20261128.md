# 密码库条目字段映射注册中心（2026-11-28）

分支 `refactor/entry-mapping-registry`，基线提交 `33a3bda2e`，最终代码提交 `88d10aa56`。分歧矩阵的现状基线见 [entry-mapping-divergence-20261128.md](entry-mapping-divergence-20261128.md)；评审后未应用的发现见仓库根目录 `docs/residual-review-findings/refactor-entry-mapping-registry.md`。

## 行为

- **字段映射注册中心（写出的方向）**。`domain/entrymapping/` 用 22 个字段角色统一各库的字段语义，每个角色声明可比类型、多重性与有序性。KeePass、MDBX、Bitwarden 与 Monica 本地四个目标各登记一张写出映射，为每个角色给出明确结局：进入通道（含保护位）、提示，或显式声明的丢弃。注册表在构造时拒绝重复目标、缺失角色与未知角色。读入方向只保留接口 `VaultReadMapping`，没有实现。
- **写侧补通道**。
  - KeePass：批量创建路径补写此前只在更新路径写出的 Monica 字段（Passkey 绑定、收藏、排序、自定义图标、SSO 引用、绑定笔记）。批量复制的自定义字段随条目传入；副本 id 归零时按位置对齐。
  - MDBX：两个载荷写入器共用 `MdbxPasswordPayloadBuilder`，补齐 `sso_provider`、`is_favorite`、`created_at` 等键；`monica_password_encoding` 仍只由 Mdbx2 写入器产出。
  - Bitwarden：新增 `monica_wifi_data` 与两个 SSO 键并支持读回；兼容分支的 SSH 私钥改为隐藏字段。
  - 复制物化：新条目在 Room 提交相位内落库后、镜像读取前，复制源条目的自定义字段行与密码历史行（`PasswordRepository.insertPasswordEntry` 与 `insertPasswordEntries` 的 `onEntryPersisted` 挂点）。挂点或镜像失败时，这些行随 Room 行一并清除。
- **删源前确认**。三条移动执行路径与混合移动漏斗共用 `MappingDegradationGate`。目标映射声明为提示类结局的语义，在删除任何原条目之前弹出批量级确认对话框：按内容类型计数，可展开查看受影响条目，最多 8 行。取消、返回键、点击遮罩与自动锁定都中止整批，各部分按自身流型回滚：复制型清除目标副本，重绑定型恢复移动前的绑定。确认后重新校验会话与条目新鲜度；中止与删源失败都以“原条目已保留”类文案呈现。没有降级时不弹窗。
  - 触发条件按目标不同：移到 KeePass 只在条目有密码历史时提示；移到 MDBX 在条目有密码历史、自定义图标或已归档时提示；移到 Monica 本地不提示。
  - **移到或复制到 Bitwarden 目前每次都提示**：排序与分类在该目标被声明为提示类结局，而它们对每条条目恒出现（见“维护者需裁决的事项”第 2 项）。
- **复制汇总**。复制后存在提示类结局时显示应用内汇总提示。通知通道保持仅计数，不携带降级内容。
- **多语言**。提示只引用语义名称与条目标识，不含字段值。新增文案覆盖 22 个资源目录，三条计数文案使用复数资源。

## 设计

- 注册中心的落点与接口沿 `domain/provider/` 的先例。目标类型是普通接口而非 sealed，JVM 测试因此能登记第五个合成目标来验证“新增目标不改复制/移动代码”。目标枚举、目标路由与按目标选择移动函数的分发仍在注册中心之外，`PasswordBatchDispatchGuardTest` 把这些有意保留的分支点逐一列出。
- 物化挂点只存在于“先 Room 后镜像”的提交路径。放在“先镜像后 Room”的路径会重新引入按新 id 读到空字段的缺陷，`PasswordMaterializationPhaseGuardTest` 以提交顺序与回滚顺序两重守护钉住。
- 降级报告只收录提示类结局；显式声明的丢弃不进报告，也不触发确认门。
- 降级呈现只走应用内表面。批量通知在锁屏可见，因此保持仅计数。

## 验证

本轮只做了 JVM 单元测试、本地构建与远端 CI。**设备回归未执行，维护者将自行手动冒烟**，见“未验证范围”与“建议冒烟清单”。

### 新增测试

26 个测试类共 136 例，全部通过。

| 范围 | 测试类 | 例数 | 钉住的内容 |
|---|---|---|---|
| 注册中心核心 | `EntryFieldRoleComparabilityTest`、`EntryFieldMappingRegistryTest`、`MonicaLocalWriteMappingTest`、`DomainVocabularyPurityTest` | 15 | 角色的可比性元数据；四个目标可查询、第五合成目标可登记；Monica 本地映射覆盖全部角色；`domain/entrymapping/` 的生产源码不出现格式拼写 |
| KeePass | `KeePassWriteMappingTest`、`KeePassRegistryCoverageTest`、`KeePassWriteMappingSpellingGuardTest`、`KeePassCreateOverlayAlignmentTest`、`KeePassBatchFieldPositionGuardTest` | 20 | 声明与 `KeePassFieldRegistry` 一致；声明里的字段拼写在权威文件中可解析；创建路径与更新路径写出的覆盖字段对齐；副本 id 归零时按位置取字段 |
| MDBX | `MdbxWriteMappingTest`、`MdbxRegistryCoverageTest`、`MdbxPasswordPayloadBuilderTest`、`MdbxPayloadWriterParityTest` | 26 | 声明通道与共享载荷构建器的键集一致；两个写入器都委托构建器；legacy 写入器不产出 `monica_password_encoding` |
| Bitwarden | `BitwardenWriteMappingTest`、`BitwardenRegistryCoverageTest`、`BitwardenPasswordSystemFieldsMappingTest`、`BitwardenCipherReadBackMappingTest`、`BitwardenMappingDegradationSinkTest` | 28 | 声明通道与实际产出的系统字段一致；保护位；Wi-Fi 与 SSO 键的写出和读回；附件被跳过时的降级记录接口 |
| 复制物化 | `PasswordMaterializationPhaseGuardTest`、`EntryCopyMaterializationTest`、`EntryMappingConsistencyTest`、`SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest` | 21 | 挂点位于 Room 提交相位内且早于镜像读取；失败时的回滚顺序；复制与移动共用同一映射；MDBX 重绑定保留条目 id；合成目标的降级派生只由注册驱动 |
| 删源前确认 | `MoveGateRollbackTest`、`MappingDegradationSummaryTest`、`MappingDegradationPluralsResolutionTest` | 26 | 空降级不弹窗；取消与各种 dismissal 同路回滚；再核验中止与删源失败浮现在结果面；通知仅计数；摘要不含字段值；22 个目录的文案与复数契约；18 种语言逐复数类别解析 |

### 本地构建与全量单测

在 `Monica for Android/` 内执行，结果对应提交 `88d10aa56`。

- `./gradlew :app:assembleDebug`：通过。
- `./gradlew :app:testDebugUnitTest`（全量）：649 个测试类、3609 例，55 失败，10 跳过。
- 基线对照：同一台机器、同样检出方式下，基线提交 `33a3bda2e` 的全量结果为 623 个测试类、3468 例，57 失败，10 跳过。逐用例对比，**分支没有新增失败用例**；基线上另有 2 例在分支上通过。
- 10 个跳过与基线相同（LAN 同步与 Steam 库存用例的既有跳过）。

55 个失败用例的分布（26 个测试类）：

| 类别 | 测试类（失败例数） | 例数 |
|---|---|---|
| 按源码原文断言的守护测试 | `MultiPasswordSaveRegressionGuardTest`（9）、`SteamBoundaryGuardTest`（4）、`BiometricUnlockRegressionGuardTest`（3）、`MdbxAndroidIntegrationGuardTest`（2）、`SteamMarketSensitiveActionGuardTest`（2），以及 `VersionMetadataRegressionGuardTest`、`AppCompilationPerformanceGuardTest`、`PasskeyRemarkAndNavigationGuardTest`、`SteamExternalVaultStorageGuardTest`、`SteamLoginImportServiceGuardTest`、`LandscapeSafeAreaRegressionGuardTest`、`NoteBitwardenAutoSyncGuardTest`、`SelectableTextRegressionGuardTest`、`SettingsVersionDisplayRegressionGuardTest`、`SteamMiniProfileBackgroundGuardTest`、`TotpSwipeSelectionRegressionGuardTest`、`WideMainContentInsetsGuardTest`、`PasswordAccountLabelRegressionGuardTest`、`PasswordEditorIdentityRegressionGuardTest`、`VaultV2SecurityWiringGuardTest` 各 1 | 35 |
| 报错为网络错误或超时 | `BitwardenSendReceiverApiTest`（6）、`WebDavBackupDirectoryFailureTest`（5）、`BitwardenNotificationConnectionTest`（2） | 13 |
| 测试 JVM 堆上限 | `LocalPasswordKdfTest`（2）：全量运行时 `BitwardenKdfMemoryException`，单独运行通过；基线全量运行同样失败 | 2 |
| 其他 | `InstalledIconPackParserTest`（3，纯 JVM 测试未 mock `XmlPullParserFactory`）、`BitwardenAccountRegistrationTest`（1）、`AddPasswordGeneratorPreferencesTest`（1） | 5 |

这些用例在基线上以相同方式失败，根因未在本主题内逐条定位。评审前分支曾有一个自身引入的失败：`MultiPasswordSaveRegressionGuardTest.mdbxBatchMoveAndCopyUseSingleCommitBatchPaths` 钉住的批量插入调用文本因物化挂点参数而变化，已在 `88d10aa56` 同步更新并补充“批量路径不得调用逐条插入”的反向断言。

### 远端 CI

仓库 `aiguozhi123456/Monica`，提交 `88d10aa56`，均为 `workflow_dispatch` 手动触发。

| 工作流 | Run | 结论 | 实际执行到的检查 |
|---|---|---|---|
| Android Preview Build | [47550088634](https://github.com/aiguozhi123456/Monica/actions/runs/47550088634) | 通过 | Rust JNI 双 ABI 构建、MDBX3 运行时来源校验、签名密钥校验、Release（R8）构建、JNI 打包校验、预发布发布 |
| Android CI debug | [47550027968](https://github.com/aiguozhi123456/Monica/actions/runs/47550027968) | **失败于 `Run lint`** | lint；其后的 lansync 子集、全量单测（diagnostic）与 `assembleDebug` 未执行 |

Android CI debug 的 lint 步失败不是本分支引入的：

- `:app:lintDebug` 报 616 errors。基线提交 `33a3bda2e` 自己的 CI 运行（Monica-Pass/Monica run 45932833409）同样是 616 errors 并在同一步失败；上游 `main` 自 2026-10-30 起该工作流没有一次成功。
- 逐条对比两份 lint 报告：修复后的分支与基线的 error 条目完全相同。本分支曾引入 2 个 `LocalContextGetResourceValueCall` error（`VaultV2Pane.kt` 失败分支的 Toast 用 `context.getString` 读新文案），已在 `0a8237b4b` 改为组合期 `stringResource`。
- warning 由 1955 变为 1967：新增 15 条 `MissingQuantity`（es、fr、it、pt、pt-rBR 的三条复数资源未定义 `many`），移除 3 条 `PluralsCandidate`；其余差异是依赖版本可用性提示随时间变化。`MissingQuantity` 不阻断构建，仓库既有的唯一复数资源在 fr、es、pt 也有 4 条同类警告。新增的 15 条属本分支引入，未处理，见“维护者需裁决的事项”第 5 项。

因此该工作流的 lansync 子集、全量单测与 `assembleDebug` 没有远端证据，由上文本地全量单测与 `assembleDebug` 承担。`main.yml` 的全量单测步本身是 `continue-on-error`（diagnostic），不是回归门。

### 需求覆盖

| 需求 | 证据 |
|---|---|
| R1 唯一注册点，读、写两组接口 | `EntryFieldMappingRegistry`、`VaultWriteMapping`、`VaultReadMapping`；`EntryFieldMappingRegistryTest` |
| R2 只实现写出方向 | 生产源码中 `VaultReadMapping` 无实现类 |
| R3 最小可比性元数据 | `EntryFieldRoleComparabilityTest` |
| R4 新增目标不改复制/移动代码 | `SyntheticTargetDispatchTest`、`PasswordBatchDispatchGuardTest`（注册中心之外保留的分发点已逐一列出） |
| R5 统一扩展语义，不静默丢失，提示不含值 | 四个 `*RegistryCoverageTest`；`MappingDegradationSummaryTest`；`MoveGateRollbackTest`（通知仅计数） |
| R6 审计分歧逐条归位 | 上表各测试类；现状基线见分歧矩阵审计 |
| R7 复制与移动同一语义同结局 | `EntryMappingConsistencyTest`；复制漏斗与三条移动路径共用同一报告计算函数 |
| R8 删源前确认，取消保源 | `MoveGateRollbackTest`（16 例） |
| R9 不追溯改写，普通版与 F-Droid 共用 | 无数据迁移代码；F-Droid 端同步未执行，见“未验证范围” |
| R10 字段级 JVM 测试 | KeePass、MDBX、Bitwarden、Monica 本地四个映射测试类 |
| R11 安全边界不放宽 | 映射中的保护位声明与对照测试；`MdbxPayloadWriterParityTest`；确认后重新校验会话与条目（`MoveGateRollbackTest`） |
| R12 注册完备 | 四个 `*RegistryCoverageTest`；注册表构造期拒绝缺失角色 |
| R13 保真底线 | `EntryMappingConsistencyTest`（MDBX 重绑定保留 id、Monica 本地自定义字段为保护通道、KeePass 确定性 UUID） |
| R14 词汇表单一 | `KeePassWriteMappingSpellingGuardTest`、`KeePassRegistryCoverageTest`、`DomainVocabularyPurityTest` |

### 未验证范围

- **设备回归未执行，维护者将自行手动冒烟**。未在任何设备或模拟器上运行本分支，包括覆盖升级验证。
- F-Droid 端同步未执行（独立仓库）。
- 文言文目录 `values-b+lzh/strings_entry_mapping.xml` 为本轮重写，译文未经母语审校。
- 其余新增翻译未经母语审校。

### 建议冒烟清单

1. 移动删源前确认弹窗与取消回滚：单条与多条含密码历史的条目移到 KeePass 或 MDBX，确认弹窗列出“密码历史”；取消后源保留、目标无副本；确认后删源完成。含自定义图标或已归档的条目移到 MDBX 同样验证。
2. 移动或复制到 Bitwarden：确认每次都出现提示这一现状是否符合预期（见裁决事项第 2 项）。
3. 多目标拆分批量移动（例如 KeePass 原库条目与 Monica 本地条目，目标为两个库）：只出现一个汇总确认；取消后两个目标都没有残留副本，源全部保留。
4. 真实库端到端往返：
   - 含自定义字段的 KeePass 条目批量复制或移动到 MDBX、Bitwarden，在原生端确认字段存在。
   - 含密码历史的条目复制到 Monica 本地与 Bitwarden，确认目标有历史。
   - 含 Wi-Fi 或 SSO 信息的条目上传 Bitwarden 后读回，信息保持。
   - MDBX 条目的 `sso_provider` 写入后能读回。
5. 取消与失败保源：确认窗弹出时锁屏或切后台触发自动锁定，整批中止且源保留；确认后制造删源失败，结果面提示原条目已保留。
6. 复制到有提示类结局的目标后出现汇总提示；英文下单条显示“1 entry carries”；切换俄语、波兰语、阿拉伯语核对数量词形；文言文界面下新文案显示正常。
7. 大字号与深浅主题下的确认对话框：展开条目列表，超过 8 行时显示溢出计数。
8. 批量移动通知只含计数，不含降级内容。

### 维护者需裁决的事项

1. **Android CI debug 无法转绿**。lint 的 616 个 error 是仓库存量，集中在与本主题无关的页面。本分支的 lint error 增量为零，但要让该工作流通过需要仓库级处理：集中修复，或更新 `lint-baseline.xml`。两者都超出本主题范围，未执行。
2. **移到或复制到 Bitwarden 每次都提示**。排序与分类被声明为提示类结局，且对每条条目恒出现。改为显式声明的丢弃会改变计划归位表里 Bitwarden 一列的锚点，需要产品裁决。
3. 评审遗留的设计裁决共 7 项（拆分批次的部分结局呈现、确认窗期间的并发编辑覆盖、绑定关系悬空引用、KeePass 原库历史到 Monica 本地无提示、Bitwarden 服务端降级记录未接线等），逐条见 `docs/residual-review-findings/refactor-entry-mapping-registry.md`。
4. **主题外的既有测试改动**：`6bd14cf23` 让 `DefaultLanguageResourceTest` 跳过 `translatable="false"` 的资源，与 `LocaleResourceCoverageTest` 的排除口径一致。该测试在基线上因版本代号 `version_info_codename` 含 CJK 而失败；请评审时确认这一对齐。
5. **新增 15 条 `MissingQuantity` lint warning**。给默认目录与上述五个语言目录补 `many` 即可消除，但法语、葡萄牙语、文言文的资源守护要求翻译目录的数量类别与默认目录一致，默认目录也得带上用不到的 `many`。未处理。
6. **Android Preview Build 的副作用**：按指定触发的该工作流会把 `preview` 标签强移到当前提交，并在 `aiguozhi123456/Monica` 发布或更新一个 Development Preview 预发布。本轮它指向 `88d10aa56`。未推送任何 `v*`/`V*` 标签，未创建其他 Release，未开 PR。
