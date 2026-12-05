# 残留评审发现 — refactor/entry-mapping-registry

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

全量对照后的完整情况：同一台机器上，基线提交的全量单测为 3468 例 57 失败，分支为 3609 例 55 失败，分支没有新增失败用例。失败清单与分类见 `Monica for Android/docs/verification/entry-mapping-registry-20261128.md`。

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
