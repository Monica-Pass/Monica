# 残留评审发现 — refactor/entry-mapping-registry

2026-12-08 维护者复审与追加修复见 [PR #201 验证报告](../../Monica%20for%20Android/docs/verification/pr201-transfer-review-334.md)。本文件保留原作者的历史发现与后续处理过程；最终确认范围、实际写出保留和 lint 基线以新报告为准。

来源：ce-code-review run `20261130-031605-e1d88c3d`（9 个评审人格 + 跨模型 pass，base `33a3bda2e`，91 文件）。
已应用的 6 项修复见提交 `391ab14ac`（物化挂点失败回滚、deferred 完成保证、附件拆分路径物化、门报告短路、守护断言强化、sink 注释纠正）。
本文件记录**未应用**的设计裁决类残留——均为需要维护者决策的条目，非本轮可直接机械修复项。

## 设计裁决（owner: human）

1. **部分批次结局呈现**（adversarial P2@75 + reliability P2@75 ×2）— 多目标拆分批次在第 1 部分已删源后、第 2 部分确认中止时，结果面仍以"源已保留"整批口径呈现；`deleteMovedKeePassPasswordSources` 部分删源失败同理。建议按"已删/未删"分级呈现。锚点：`PasswordBatchMoveMixedSupport.kt:204`、`PasswordViewModel.kt:3373`。
2. **确认窗全行 rebind 覆盖并发修改**（adversarial P1@75）— 确认门挂起期间用户编辑条目后，确认通过的 rebind 写回预读全行快照会覆盖编辑；`restoreOriginals` 同写快照且自身无回滚保护。建议改增量（ownership/binding 列）写入。锚点：`PasswordViewModel.kt:3106`、`MappingDegradationGate.kt:202`。
3. **Bitwarden 门对每次传输都触发**（adversarial P2@75 + maintainability 残留）— `EntryFieldPresence.modelRoles` 恒含 SORT_ORDER/CATEGORY，而 `BitwardenWriteMapping` 将二者声明为 Notice → 普通 Bitwarden 条目移动/复制也弹确认门/汇总提示。改声明 = 改 R6 归位表锚点，需产品裁决（DeclaredDrop + KTD-1 理由 vs 保持提示）。锚点：`MappingDegradationReport.kt:77`。
4. **BOUND_RELATIONS 声明为 Channel 非 Notice**（adversarial P2@75）— 复制后删源型移动（Bitwarden→Monica 本地等）中 SecureItem/Passkey 的 `boundPasswordId` 反向引用静默悬空，确认门不呈现。U6 KDoc 已记录为"Notice 候选，本轮不修复"；需裁决重绑或入门呈现。锚点：`MonicaLocalWriteMapping.kt:38`。
5. **Monica 本地 PASSWORD_HISTORY 对 KDBX 原库源不触发 Notice**（correctness P2@75 manual）— 声明为 Channel，但 KDBX 原库历史不经 Room 物化、且 Monica 本地目标为零 Notice 目标（短路返回空报告）→ KDBX→Monica 本地复制历史静默丢失无提示。与归位表"维持复制提示"口径需对齐。锚点：`MonicaLocalWriteMapping.kt:26`。
6. **计数字符串未用 plurals**（project-standards P2@75）— `entry_mapping_degradation_dialog_message`/`_overflow`/`entry_mapping_copy_degradation_summary` 为含计数的普通 string，AGENTS.md 要求保留复数语义；需按 `vault_v2_hierarchy_item_count` 先例转换 22 个语言目录（阿语需全复数类别）。锚点：`values/strings_entry_mapping.xml:3`。
7. **Bitwarden 服务端降级 sink 未接线**（correctness P2@75）— `BitwardenSyncService.kt:84` 构造 `CipherUploadProcessor` 未传 `degradationSink`，服务端上传路径的 ATTACHMENT 降级记录为 no-op（代码注释已纠正为如实陈述）。接线需穿透服务构造，另行排期。
8. **类型化移动异常被折叠为失败计数**（reliability P2@75）— `NativeTokenBatchMoveSheet.kt:71` 的 `catch (_: Exception) { failed++ }` 与混合漏斗 Monica 分类的 Result 分支把 `PasswordMoveAbortedSourcesPreservedException`/`PasswordMoveSourceDeleteFailedException` 折叠为计数，不走"源已保留"文案面。

## 结构与健壮性残留

9. **PasswordViewModel 增至 ~6.6k 行**（maintainability P2@75）— 五个私有门助手（confirm/requireRebinding/freshness/finishCategory/collectReport）可迁至 `MappingDegradationGate.kt`（lambda 注入先例已有）。
10. **并发批量移动共享宿主门**（correctness/adversarial/reliability/agent-native 残留）— 两个批量流共享同一 `MappingDegradationGate` 时后者 prompt 覆盖前者；被覆盖方经 DisposableEffect 兜底 complete(false)（中止安全，状态呈现失真）。
11. **部分路径 unarchive 先于确认点**（security 残留）— 个别直连分支在门确认前执行 `unarchivePasswordsAwait`；取消后条目保持未归档而文案称"源已保留"。
12. **`loadPasswordCustomFieldsForTargets` 静默空表回退**（reliability/adversarial 残留）— 尺寸不匹配或目标 id 重复时整批字段静默丢弃（当前调用点 1:1 对齐，属未来防线）。
13. **CancellationException 被宽捕获折叠为通用失败**（reliability 残留）— 移动漏斗的宽 catch/`runCatching` 形状为既有模式，新增的 await 挂起扩大了暴露面。

## main 分支预存测试失败（与本分支无关，CI 全量步 diagnostic-only 掩盖）

14. `MdbxAndroidIntegrationGuardTest.appFacingWordingUsesGenericMdbxBranding` — `SyncBackupScreen.kt` 不再引用 `mdbx_ui_manager_entry_title`（merge-base `33a3bda2` 处即为 0 引用）。
15. `MdbxAndroidIntegrationGuardTest.mdbxFolderIdRoundTripsThroughPayloadProjectIndexAndRoomImport` — `importPasskey` 缺 `mdbxFolderId = payload.optMdbxFolderId()` 恢复（merge-base 处 2/3 处缺失，现状相同）。

全量对照的当前结果与失败分类见 [验证记录](../../Monica%20for%20Android/docs/verification/entry-mapping-registry-20261128.md)；上面的测试失败条目保留为评审当时的基线证据。

## 测试缺口（后续补强方向）

物化挂点抛出的行为级测试（现仅有源码守护）；`vaultWriteTargetFor` 目标映射臂未钉；零 Notice 短路未测（反置会静默清空全部报告）；MDBX ownership-conflict 抛出未钉；KeePass 批量字段装载器（位置对齐/id 重键/有损回退）零覆盖；确认窗并发修改与拆分批次部分提交场景；Bitwarden 常量角色报告策略（普通条目空报告）未钉；DisposableEffect 取消兜底无仪器化覆盖（JVM 范围边界已记录）。

---
运行工件（review.json 与各评审人格的完整 JSON）保存在本地任务目录。

## 后续处理记录（2026-12-06）

- **第 6 条已修复**（提交 `852fbdc87`）：三条计数文案转为复数资源，22 个资源目录按各语言的复数类别补齐（阿语六类，俄语、波兰语四类），调用点改为 `pluralStringResource` 与 `getQuantityString`。静态契约测试与 Robolectric 解析测试（18 种语言逐类别）钉住。
- **文言文文案修正**（同一提交）：`values-b+lzh/strings_entry_mapping.xml` 此前是简体现代汉语，与 `values-zh` 逐字相同，已按既有文言文案的语体与用词重写。译文未经母语审校。
- **守护测试同步**（提交 `88d10aa56`）：`MultiPasswordSaveRegressionGuardTest.mdbxBatchMoveAndCopyUseSingleCommitBatchPaths` 钉住的批量插入调用文本因物化挂点参数而变化，已更新为新调用，并补充“批量路径不得调用逐条插入”的反向断言。此前定向测试没有覆盖 `viewmodel` 包，全量对照时才发现。
- **主题外的既有测试改动**：提交 `6bd14cf23` 让 `DefaultLanguageResourceTest` 跳过 `translatable="false"` 的资源，与 `LocaleResourceCoverageTest` 的排除口径一致。该测试在基线上因版本代号 `version_info_codename` 含 CJK 而失败。请评审时确认这一对齐。
- **lint 归因**：`main.yml` 的 `:app:lintDebug` 在基线提交与上游 `main` 上即失败（基线提交对应上游 run 45932833409，同为 616 errors）。本分支曾引入 2 个 `LocalContextGetResourceValueCall` error，已在提交 `0a8237b4b` 修复；修复后分支与基线的 lint error 条目完全相同。新增 15 条 `MissingQuantity` warning 未处理，说明见验证记录。
- **第 3 条的用户可见后果**：排序与分类对每条条目恒出现且在 Bitwarden 目标被声明为提示类结局，因此当前每次移动或复制到 Bitwarden 都会弹出确认或汇总提示。已写入发行说明，裁决前不建议合入。

## 同步上游后的变化（2026-12-06）

分支合入上游 `e141bbd39`（基线由 `33a3bda2e` 前进 113 个提交，期间上游发布了 1.0.332 与 1.0.333）。上游在同一时期把 MDBX 写入改为原生优先，并重写了涉及 MDBX 的移动路径。本节记录合并时为保住本主题保证所做的适配，以及由此新增的裁决项。

### 合并时的适配

- **复制物化挂点的适用范围收窄到 Room 提交相位**。上游的 `insertPasswordEntry`/`insertPasswordEntries` 对 MDBX 行直接走原生保存：新 id 在原生提交之后才产生，载荷在提交时已定型，挂点无从触达。合并后带挂点的原生 MDBX 调用直接失败，而不是被静默跳过（`PasswordRepositoryNativeMdbxRouteTest`）。
- **MDBX 批量复制改走原生编辑器**。`PasswordRepository.insertNativeMdbxPasswordCopies` 让字段草稿按位取自源条目、随草稿交给原生编辑器提交，Room 投影由原生状态重建；按编辑器的 256 行上限分批。密码历史对 MDBX 仍是提示类结局。
- **修正本分支交付时的缺陷**。到 `575f22c52` 为止，MDBX 批量复制的默认入口把副本（id 已归零）当作源条目去读自定义字段，而物化函数对 `sourceId <= 0` 直接返回，所以批量复制到 MDBX 实际没有带上自定义字段。当时的发行说明与验证记录在这条路径上表述有误。现已改为显式传入源条目，并由 `PasswordBatchDispatchGuardTest` 钉住。
- **确认门重新落位**。`movePasswordsToMdbxFoldersAwait` 的跨库部分与 `moveMdbxPasswordsToMonicaCategoryAwait` 在调用上游的可移植传输之前过门；同库改夹不删源，不过门。
- **删源失败的呈现**。上游的传输在目标写出并读回之后才删源，该段失败原先与“目标写入失败”同为一般异常。现在该段失败带 `PortableTransferSourceRetainedException` 标记，经列表传输映射为本主题的“原条目已保留”提示（`MoveGateRollbackTest`）。

### 新增裁决项（owner: human）

16. **移入/移出 MDBX 不再保留条目标识**（上游设计，目标记录取全新标识）。R13 的“MDBX rebind 保留 Room 行 id”锚点在上游已不成立。直接后果（依据代码阅读，未运行验证）：绑定在密码条目上的独立 TOTP 条目（`boundPasswordId`）在密码移到 MDBX 或从 MDBX 移出之后引用悬空，移动漏斗不为移动重绑这些条目；而 BOUND_RELATIONS 对 MDBX 仍声明为通道、不进确认门——第 4 条的范围因此扩大。需裁决重绑或入门呈现。锚点：`viewmodel/MdbxListTransfer.kt`、`credentialexchange/ImportDestination.kt`（`password(entry)`）。
17. **MDBX 编辑器通道未并入注册中心**。`MdbxWriteMapping` 只声明载荷构建器通道（服务导入批次与可移植传输）；`MdbxPasswordEditorPayload` 现在是编辑保存与批量复制的实际写出口。两条通道的键集不完全相同：编辑器通道不写 `monica_entry_id`、`room_id`、`category_id`。是否并入需裁决。
18. **上游传输“拒绝而非降级”与确认门叠加**。上游的可移植传输对带历史、自定义图标、标签等元数据的 KeePass 源条目整条拒绝并保留源；按注册中心声明，这类条目移到 MDBX 仍会先弹确认，确认之后才被拒绝。结果安全，但提示有误导性。是否在这条路径上过滤必然被拒的源，需裁决。
19. **带绑定笔记的条目复制到 MDBX 会被原生编辑器拒绝**（笔记不在目标库时）。合并前，载荷构建器不校验笔记是否属于目标库，这样的复制会成功并留下悬空的 `bound_note_room_id`；现在整批失败、源保留。属于行为变化，请确认是否符合预期。
20. **原生编辑器每次提交最多 256 行**。批量复制已按此分批；上游自己的批量路径未分批，超出即整批失败。

## 第二轮修复（2026-12-06，决策：跟随上游）

维护者裁决“决策跟随上游，把该修的都修掉”。据此保留上游的全新 Room id 与原生优先架构，不恢复旧 rebind 语义，也不实现自动重绑；安全底线是任何无法证明完整保留的跨库移动必须在确认与写入前拒绝并保留源。

- **第 16 项已修复**：`DatabaseManagerRepository.preflightTransfer` 在确认门前解析完整选择闭包，检查密码出向引用、TOTP/Passkey 入向引用、绑定笔记与 MDBX 原生引用；`transfer()` 锁内复检。不可读 TOTP 仅在选择含密码或 TOTP 时阻断，纯笔记/Passkey 移动不被无关数据阻断。
- **第 17 项已修复**：注册中心增加 `VaultWriteRoute`，MDBX 可移植构建器与原生编辑器分别注册；编辑器 36 个自有键与构建器 37 个键的差异由覆盖测试钉住。
- **第 18 项已修复**：列表移动先批量预检再确认；数据库管理器在取得传输锁后重复同一预检，失败不进入任何写入分支。
- **第 19 项已修复**：带绑定笔记的 MDBX 批量复制在首个 chunk 前验证目标库内原生 NOTE；不满足时整批不启动，源保留。
- **第 20 项已修复**：原生仓库更新与项目批量保存在写入前检查 256 行（含删除）上限；复制路径继续按 256 分批。
- **第 1、8 项已修复**：混合批量结果区分已删源、未删源与删源失败；类型化移动异常与结构化部分成功不再被折叠为通用失败计数。
- **第 2 项已修复**：rebind 与回滚改为 DAO 增量绑定更新，只写归属/分类列，不再用旧整行快照覆盖确认期间的并发编辑；同库 MDBX 改夹走原生 MoveEntry。
- **第 3 项已修复**：Bitwarden 的排序与分类按上游语义改为显式丢弃，不再每次传输都提示；图标与链接仍为提示类结局。
- **第 4 项已在移动侧闭环**：无法随迁的绑定关系由预检拒绝；复制不删源，源库反向引用继续有效，MDBX 复制仍按既有逻辑克隆绑定 TOTP。
- **第 5 项已修复**：KDBX 原库历史复制到 Monica 本地时，即使目标映射的历史角色为通道，也按源侧实际历史补提示类结局。
- **第 7 项已修复**：Bitwarden 服务端降级 sink 已接到现有 `BitwardenSyncIssues`，仅保存标识、标题、角色与目标，并按会话撤销迟到记录。
- **第 10、12、13 项已修复**：确认门用 Mutex 串行化完整提示生命周期；KeePass 字段装载对尺寸不匹配与重复 id fail fast；移动漏斗与 UI 宽捕获优先重抛取消。
- **第 6 项**保持已修复结论；**第 11 项**在第二轮补充复查中重新修复，见下节。
- **第 9 项未做结构迁移**：五个 VM 私有助手的提取属于纯 maintainability 清理，没有行为缺陷；本轮跟随上游结构，避免为迁移而扩大 VM 改动面。
- **复数警告**：本主题新增的 15 条 `MissingQuantity` 已通过 7 个资源目录补齐 `many` 消除；部分批次来源结局的新 plurals 已覆盖全部支持语言。

### 第二轮补充复查（2026-12-06）

- **第 11 项已修复**：Bitwarden 与 MDBX 目标不再在 UI 层预取消归档。MDBX 在只读预检与既有确认门之后才取消归档；失败或取消时在 `NonCancellable` 上下文恢复未移动条目的归档状态，并刷新原生投影。Bitwarden 由 VM 的目标绑定更新统一取消归档。
- **绑定闭包补边**：入向索引纳入密码→密码 SSO 引用与密码→Passkey 绑定；跨库同格式移动不再仅因格式相同就放行绑定关系。
- **原生同格式预检**：MDBX/KeePass 同格式传输改用原生逐条捕获与原生绑定图预检，不再经过会拒绝未知 MDBX 载荷键的有损 portable 解码；KeePass `{REF:` 字段与历史引用在写入前检查。
- **安全项目整批预检**：`transferSecureItemsToMdbx` 在同库写入或首个跨库传输前按来源库预检完整选择，避免前面的条目已移动后才被后面的绑定 TOTP 拒绝。
- **重绑 compare-and-set**：`updatePasswordMoveBindings` 在 Room 事务内比较原绑定（含归档与删除状态）后再写归属/分类列；并发归属、归档或删除变化不会被旧快照覆盖。删源前新鲜度检查同样覆盖删除状态。
- **验证阶段取消回滚**：rebind 后、删源前的验证抛错或取消时，在 `NonCancellable` 上下文尝试恢复原绑定，再重抛取消/错误。
- **同库分批精确计数**：同库 MDBX 改夹按目标文件夹分组提交，部分失败携带已完成数量与 id；VM 将其与跨库结果合并，不再把未完成的同库条目计为成功。
- **删源后失败计数**：原生批量传输在源删除提交回调中立即计数，目标 journal 最终化或后续刷新失败不再被误报为“源全部保留”。

### 第三轮补充复查（2026-12-07）

- **回滚 compare-and-set 改为逐行尽力恢复**：前向重绑仍在一个 Room 事务内严格比较并整批回滚；回滚按行提交，缺失、已删除、并发冲突或写入失败只记录该行，其他幸存行继续恢复。回滚不完整时抛独立类型异常并呈现专门文案，不再误报“原条目已完整保留”；验证阶段取消或报错时，不完整回滚作为 suppressed 附到主异常。
- **同库原生改夹取消计数**：每个原生文件夹组在 `NonCancellable` 上下文内完成提交与 Room 记账，取消异常携带已提交数量与 id；VM 据此只恢复未移动条目的归档状态。
- **同库-only 投影刷新**：同库 MDBX 改夹成功后刷新原生投影，避免 Room 的 `mdbx_native_ref` revision 过期；跨库传输仍由列表传输的统一 `finally` 刷新。
- **MDBX→Monica 分类移动归档回归**：上游 portable transfer 会保留 `isArchived`，旧 rebind 曾显式清除该位。现在 VM 在预检与确认后、传输前取消归档，失败或取消时按来源数据库在 `NonCancellable` 上下文刷新并恢复归档；成功删源的条目不会被错误地重新归档。
- **回归覆盖**：新增 `PasswordMoveBindingTransactionTest` 覆盖严格前向原子性、回滚跳过缺失/冲突行、保留并发内容编辑与已恢复/已删除行；扩展确认门、MDBX 移动与多语言资源测试。第三轮主题定向回归为 35 个测试类、230 例，全部通过。

### 第四轮补充复查（2026-12-07）

- **原生提交边界计数**：同库 MDBX 改夹在 `commitNativeOperation` 返回后立即记录整组完成 id，再执行发布与 Room 记账；跨库 MDBX/KeePass/本地 portable 删源也在提交后立即回报来源里程碑。原生提交与回报位于 `NonCancellable`，后续发布、journal 最终化或取消不会把已删源/已移动条目重新归档。已存 receipt、空 plan no-op 同样回报完成 id；FFI 丢回包时核对原生 receipt，区分明确拒绝/冲突与不确定失败。receipt 无法读取时标记为不确定结果，不再宣称源保留；直接删源与同库管理器移动复用持久化 journal，避免随机 operationId 不可恢复。
- **跨库取消与部分计数**：`MdbxListTransferProgress` 按持久化来源删除里程碑计数，并与报告完成数去重；取消异常携带完成数、删源数与 id。目标已验证且来源已删除的后续最终化失败按移动完成处理，不再误报源仍保留。同库原生组已全部提交、仅 Room 记账失败时通过统一 helper 继续剩余跨库与补充项目，并合并失败计数，不提前终止整批。
- **混合漏斗警告传播**：拆分批次、Monica 分类内联分支、KeePass `Result.failure`、分类文件夹传输与原生令牌补充传输都优先重抛回滚不完整或原生状态不确定警告；警告查找遍历 suppressed 与 cause，结果面使用专门的 22 语言文案，提示范围从“绑定”泛化为“原始条目状态”。
- **投影刷新与归档恢复**：提交后的投影重建在 `NonCancellable` 中尽力执行，失败只记录、不覆盖原生移动结局，也不阻断剩余批次；数据库管理器直连保留已完成的 transfer report，取消后也展示部分结果，并按库尽力刷新。归档恢复逐项继续，缺失、已删除、并发改绑或写入失败分别记录，并按来源数据库汇总。恢复前比较原 KeePass/UUID、MDBX 数据库与稳定原生 objectId、Bitwarden ownership，非 MDBX 来源不会被误归档到已变更的库。已删源 id 不会重新归档；恢复不完整时呈现专门警告，取消路径将其作为 suppressed 保留。
- **行为级回归**：新增原生提交后发布失败/取消、跨库里程碑去重与取消计数、归档恢复跳过失败行、投影刷新失败与取消安全、混合漏斗警告传播测试；补充 receipt/no-op、全量提交后继续批次、管理器 report 保留、非 MDBX ownership、稳定 MDBX objectId 与 suppressed/不确定警告守护。第四轮主题定向回归为 36 个测试类、235 例，0 失败、0 跳过。

### 第五轮补充复查（2026-12-07，连接设备）

- **设备测试编译遗漏**：`DatabaseManagerTransferTest` 仍使用旧的两参数 `onSourceCommitted` 回调，`assembleDebugAndroidTest` 失败。改为在 suspend `onProgress` 中修改来源；最初包在 `runBlocking` 里的改法会在原生提交锁内死锁，已保留失败日志并修正为锁外进度回调。
- **可移植多层密文缺陷**：设备测试证明本地双重加密密码迁移到 MDBX 后仍含一层 `MDK|` 密文。`managerTransferPortable` 现在在写入前递归解开密码、验证器和卡片敏感字段，重新包装为单层；递归上限为 8，无法解开时拒绝迁移。该规范化仅用于本地 Room 来源，避免把 KeePass/MDBX/Bitwarden 的字面密文样文本误当本地多层密文。`MultiPasswordMdbxPortabilityTest.nestedLocalCiphertextMustNotEscapeIntoMdbx` 通过。
- **旧设备测试假设修正**：移动后 Room 行 id 已改变，测试改为按目标库与标题查新行；旧载荷修复夹具移除新写入的 `monica_password_encoding=plaintext-v1` 标记，避免修复器按设计跳过。
- **投影刷新认证会话缺陷**：真实设备上提交后刷新新建未认证 `SecurityManager`，触发 `SecureStorageUnavailableException`，导致目标投影缺失。`MdbxListTransfer.refresh` 改为复用 repository 当前已认证实例；`MdbxListTransferTest` 3/3 通过。
- **设备回归结果**：`DatabaseManagerTransferTest` 14/14、`MdbxManagerSelectionTest` 4/4、`MdbxListTransferTest` 3/3、`MultiPasswordMdbxPortabilityTest` 选定 4/4 通过。`MdbxPasswordEditorInstrumentedTest` 12 个方法逐一运行时 11 例首次通过，1 例首次 session expired、单独复测通过；整类串行调用曾进程崩溃，未将复测冒过记为修复。正常界面冒烟受测试设备 Keystore 状态阻塞，完整设备回归与覆盖升级仍未执行。
- **回归覆盖**：最终主题定向 JVM 回归为 37 个测试类、238 例，0 失败、0 跳过；新增投影刷新会话复用与可移植多层密文守护。

### 第六轮详情点击复查（2026-12-08）

- 用户报告 MDBX 列表点击密码无反应。普通 MDBX 详情与本地条目移动至 MDBX 后的真实 `PasswordDetailScreen` 仪器测试均通过；XSpace 空隔离包中通过 MainActivity 打开移动后条目也正常。原测试包主密码无法确认，最终复测前设备断开，故未在原实例闭环，也未修改生产点击或详情代码。
- 新增 `MdbxMovedEntryDetailInstrumentedTest` 作为移动后详情回归守护；临时点击/手势诊断日志、种子测试和截图已清理。XSpace 临时包需在设备重连后卸载。
