# MDBX 普通详情延迟诊断与原生接入调整方案 · 1.0.332

> 后续：详情修复、实测对比及 R8 升级结果见 [修复验证报告](mdbx-detail-fix-332.md)。本文件保留修复前诊断，不代表当前实现。

2026-11-29。范围为 Monica Android 普通版与 canonical F-Droid。此次工作是**真实路径诊断和设计**，新增诊断设备测试，没有修改生产读取/保存逻辑、Rust 引擎、文件格式或 KDF，也没有声称延迟已经修复。

## 结论与决策

普通密码详情存在可以独立复现的客户端放大：单条登录带 `password_group_id` 时，为找到同组成员会 disclosure 全库其他登录；普通新建即使只有一个密码也生成该字段。详情还经过用于修改/删除的操作入口，废弃暖连接、重新开库，并在读取账号和密码时重复走完整链路。已调用原生引擎，并不等于 UI 已完成按对象直接读取的接入。

本轮决策：先修正 Android 原生访问边界，无需以 MDBX4 或迁移用户文件作为前提。保留引擎的历史/冲突/删除/恢复机制，将读取、编辑、投影和传输的生命周期分开。单对象原生读取已有可用性能；当前证据不支持把秒级详情延迟归因于 Git 式历史模型本身。

## 1. 实际调用路径

普通详情没有调用 `beginNativePasswordEditor`。`PasswordDetailScreen` 进入时持有的是 KeePass reader，因此 MDBX 通常走下面的 Repository fallback：

```text
PasswordDetailScreen.LaunchedEffect(passwordId)
  PasswordViewModel.getRawPasswordEntryById
    PasswordRepository.getPasswordEntryById  [Room 只查身份]
      Mdbx2Repository.loadNativePassword
        MdbxPasswordActions.load             [新建临时 editor]
          MdbxPasswordEditor.loadForAction
            withVault                        [invalidate 暖句柄、开库、查 deleted、关库]
            MdbxPasswordEditor.load
              recovery journal / Room 全库身份列表
              withNativeReadVault            [前面句柄已丢弃，再开库]
                读取选中对象
                有 group ID → 枚举全库并 disclosure 其他每个 login
              写回 Room 条目和自定义字段
  再次 getRawPasswordEntryById → 获取显示密码
  allPasswordsForUi 观察器可能再次触发原生读取
```

可核对位置（均相对 Android 工程）：

- `app/src/main/java/takagi/ru/monica/ui/screens/PasswordDetailScreen.kt`：初始读取、密码读取循环和全列表观察器。
- `app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt`：`getRawPasswordEntryById` 与 `saveGroupedPasswordContents`。
- `app/src/main/java/takagi/ru/monica/repository/MdbxPasswordActions.kt`：`load` 每次创建临时 editor 并调用 `loadForAction`。
- `app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditor.kt`：`loadForAction`、`load`、全库成员发现和 Room 回写。
- `app/src/main/java/takagi/ru/monica/repository/Mdbx2VaultSessionExecutor.kt`：`withVaultLocked(mutating=false)` 主动失效句柄；`withNativeReadVault` 则已有可复用会话。
- `app/src/main/java/takagi/ru/monica/repository/MdbxNativeBrowser.kt`：每对象执行摘要、授权 disclosure、附件元数据、前后 revision 校验。

普通新建总是生成 group ID；KDBX 对应分支只在多密码时生成。不能直接删旧对象的 group ID，因为未加载成员或其他客户端创建的关系可能仍存在。

KDBX 的 `KeePassMonicaPasswordStore.get` 从当前已认证原生快照按身份取值，检查锁代，不在每次点详情时重新开整库、寻找全部同组对象并写回 Room。其代价发生在受控的库加载/刷新阶段；这不代表 KDBX 冷开库或保存没有成本。本轮没有重新测量 KDBX 的 UI 耗时。

## 2. 证据和假设

按检查前排序的四个假设：

| 假设 | 可证伪预测 | 本轮结果 |
| --- | --- | --- |
| 分组导致全库 disclosure | 保持同一目标，只加无关登录数，grouped 路径对象读取数随 N 增长，非 grouped 不增长 | 已复现；1/101/501 次读取，实际组始终只有 1 个成员 |
| 每对象附带操作放大 | 单次对象读取便宜，但全库对象读取累计占总耗时大头 | 已复现；包括授权/原生 audit、摘要/附件元数据、revision，未拆出各 FFI 子调用独立占比 |
| 同步/恢复/锁等待是必要前提 | 内部库、无网络、无待恢复操作时不应再慢 | 已排除它们是本次复现的必要条件；外部来源和并发同步仍可能额外放大 |
| 冷开库和界面重复读取放大 | 暖 editor 比 action 路径快，真实详情会多次调原生 Repository | 已复现；小库 action 也额外耗时，真实详情反复读取 |

以下为最终分段探针的 3 样本中位数，单位毫秒。每条记录的组成员数始终是 1；次数为每次 editor load 的 disclosure 对象数。

| 总对象数 | 分组标记 | 普通：直接读 / editor / action | FD：直接读 / editor / action | 对象读取次数 |
| --- | --- | --- | --- | --- |
| 1 | 无 | 7.4 / 12.1 / 231.2 | 6.7 / 12.9 / 228.4 | 1 |
| 1 | 有 | 7.3 / 14.3 / 233.8 | 7.1 / 11.8 / 225.8 | 1 |
| 101 | 无 | 12.9 / 19.3 / 248.1 | 12.6 / 27.3 / 240.8 | 1 |
| 101 | 有 | 10.2 / 330.5 / 598.9 | 10.9 / 348.7 / 618.3 | 101 |
| 501 | 无 | 7.3 / 15.1 / 234.5 | 6.7 / 16.8 / 227.4 | 1 |
| 501 | 有 | 11.2 / 2575.0 / 3335.0 | 8.2 / 2461.8 / 3189.2 | 501 |

实际详情组件的最终观察如下。每格只有一次样本，Repository 调用可能重叠，不能把各调用耗时相加作为总延迟。

| 版本 / 501 对象 | 账号内容就绪 | 密码区域就绪 | 就绪前完成的原生 Repository 加载 |
| --- | --- | --- | --- |
| 普通 / 无分组 | 1.00 s | 1.51 s | 3 次 |
| 普通 / 有分组 | 5.04 s | 8.74 s | 3 次 |
| F-Droid / 无分组 | 0.88 s | 1.09 s | 2 次 |
| F-Droid / 有分组 | 2.28 s | 4.78 s | 2 次 |

首轮普通 UI 已观察到有分组账号约 2.30 秒、密码区域约 4.73 秒，但随后该测试在清理合成文件时失败；最终修正夹具后的整批结果使用上表，不隐藏较慢样本。所有原始值及早期分段探针见 JSON。

### 测量口径

- MuMu API35/x86_64、Debug、MULTI 模式，内部合成库；主应用已经解锁，先建立暖原生连接。没有真实用户库、网络、待恢复写入或附件正文。
- 路径探针比较 1/101/501 个对象；无关对象每 50 个批量提交，避免把“对象数”和“每对象一次历史提交”绑在一起。grouped/ungrouped 使用同一库，目标内容仅增加 group ID；分组前失效缓存再预热。每条件 3 个样本，不视为 p95。
- `directTotalMs` 包括 session、一次额外 checkpoint 探针及真正目标读取；`editorTotalMs` 是实际 `load`；`actionTotalMs` 是实际 `loadForAction`。读对象计数由 editor 的现有 reader 注入点统计，不替换原生实现。
- 页面探针通过按钮挂载真正的 `PasswordDetailScreen`、真实 ViewModel/Repository/原生运行时。Repository decorator 只计时，不改返回值。等待真实账号文本及密码显示按钮出现在 Compose semantics，密码仍默认隐藏。初始 Room 只有目标的陈旧投影，原生库有 501 个对象；不是 501 条完整列表或完整 MainActivity 导航性能测试。
- UI 计时包含测试轮询/Compose idle 等成本，是“观察到内容就绪”的上界；每条件一次，不宣称逐帧呈现或统计分位。测试等待上限只用于退出，慢结果仍原样报告，不以宽松上限宣称性能达标。
- 后一轮路径探针增加 action 对照，扫描次数及原生 audit 工作量更多，不能从各轮耗时差直接推导历史长度的独立因果效应。原始首轮和最终样本均保留。

原先 [新建保存路径计时](mdbx-create-latency-332.md) 中毫秒级 `nativeObject` 是管理器单对象接口；未覆盖这里的普通详情入口。因此不能拿旧结果证明普通详情已优化完成。

### 历史机制与额外风险

只读核对打包引擎的对应源码：`guarded_write_facade.rs::get_vault_revision` 读取 vault ID 和 branch heads；`CommitInventoryRepo::checkpoint` 与 `SyncDeltaInventoryRepo::checkpoint` 查 inventory 的末条锚点，不从头回放全部历史。`object_facade.rs::get_object_summary` 查询当前对象摘要，disclosure 经过授权服务。单个 checkpoint 的实测也远低于全库扫描耗时。没有据此排除超大历史、多分支、特殊策略或磁盘拥塞的问题。

另外发现同类边界混用：`MdbxNativeSecureEditor.load` 和 `MdbxNativePasskeyEditor.load` 直接进入 `withMutatingVault`、执行恢复并更新 Room；外部来源有 pending/failed publication 时，REQUIRED 路径会先发布文件。它们没有本轮密码分组扫描的实测结论，列为源码已确认的后续整改点，不能声称已逐类型复现秒级延迟。

## 3. 原生接入的目标边界

原生接入应满足：原库对象及原生 revision 是唯一事实来源；列表、详情、编辑和系统入口都以 `(sourceIdentity, vaultId, objectId)` 定位对象；保存通过引擎事务写原生对象。Room 可以保留兼容导航映射和可重建索引，但不能要求先导入/回写 Room 才能展示一个原生对象。

```mermaid
flowchart LR
  L[列表摘要与原生 ID] --> D[详情读取选中对象]
  D --> S[页面内已授权快照]
  S --> E[用户进入编辑]
  E --> W[带预期 revision 的原生事务]
  W --> U[更新当前页面与受影响索引]
  W --> Q[持久待同步状态]
  Q --> T[后台外部发布或增量传输]
```

“像 KDBX 一样直接读写”可以做到同一原生源、稳定对象身份和受控会话的直接访问；不应绕过 MDBX 引擎直接写 SQLite 表，那会漏掉加密、提交、关系、冲突与回执。SAF/WebDAV 文档通常也不提供可供 SQLite 随机访问/WAL 使用的本地文件：保留工作副本有其必要性，但工作副本到外部位置的发布不能成为查看当前本地内容的前置条件。

## 4. P0：切断普通详情的额外工作

**读取层**：增加专用的只读详情读取入口，复用 `withNativeReadVault` 并使用具体 ENTRY scope。身份解析后，在同一会话中完成 summary/deleted/type/version 检查和一次授权 disclosure；不先调用 `loadForAction`，不建立可保存 editor，不做全库 Room 查询/成员扫描/条目回写。复用现有授权、原生 revision 与 source lease 检查；真正失效/过期时允许重新认证，不能为速度延长策略期限。

**页面层**：一次返回完整选中对象的展示快照（账号、受保护值、自定义字段和原生版本），供当前页面使用。初次读取、密码显示循环以及元数据观察器不能分别重跑同一读取。只订阅当前对象的实际版本变化；一次投影刷新不代表原生内容改变。请求被替换、返回、后台或锁定时取消并撤销快照，迟到结果再次核代后才能发布；释放 JVM 对象引用不等于保证 String 内存立即擦除。

**展示与编辑分开**：查看时不做原生写操作的恢复发布；编辑/删除/移动才获取独立写基线和 operation journal。存在尚未确认的保存结果时，读取原库当前已提交状态，并保留原操作意图和“同步/恢复待完成”状态；不能清 journal、重放不明写操作或把外部尚未发布冒充已同步。涉及同一对象的不确定写操作仍可阻止后续修改，不扩大成全库详情不可看。

**其他内容按需加载**：附件正文、完整历史、远端状态不在首个可用内容的等待链上。附件元数据可保留为第二阶段，但编辑删除附件前必须取得完整清单。原生 disclosure 自带的审计写入仍保留；“只读详情”指不修改业务对象/投影、不发起恢复与传输，不保证数据库字节完全不变。

这一步直接覆盖已有单成员 group 数据，不依赖去掉 group ID，也不把未加载的同组成员当作不存在。选中条目先可用，同组状态另行准备。当前已知 API 足以完成单对象读取，不需要格式升级。

## 5. P1：分组与列表采用明确的完整性状态

不能用陈旧 Room `passwordGroupId` 推断原生组已完整，也不能把全库 disclosure 简单挪到每次启动/切库。

建议引入有界、会话内的原生关系索引，值只保留对象身份、关系及版本，不缓存全库密码。索引由已经发生的合法原生读取产生；已有导入/列表读取可以顺带收集，不能再增加一次全库扫描。区分 `Unknown / Partial / Complete`，并绑定源身份、vault、原生内容版本、授权策略与锁代。仅当枚举完整、所有必要对象可读且开始/结束版本一致时，才能标为 Complete；未知 schema、受限对象或中途变更保持 Partial。

使用规则：

- 当前对象立即显示；其他成员未解析时明确表示仍在加载或受限，不能显示“只有一条”的确定结论。
- Complete 且版本相符时，按已知成员 ID 有界读取；解析结果再次验证 group ID、对象版本和授权，不遍历无关 login。
- Partial 时可分批准备，用户离开即取消；不让后台任务垄断原生连接。不能开启并行数百个 disclosure 来掩盖 O(N)。
- 组级替换、删除成员和跨库搬运必须先取得完整关系及修订基线；未完整时只允许已证明安全的选中对象操作。出现未知成员不能静默丢弃。
- 本机提交、同步导入、源替换、删除/恢复、凭据/策略改变和锁定均触发精确失效或保守重建。只有内存时间戳/文件 mtime 不足以证明原生版本未变；不能用过期关系索引授权写入。
- 新建单密码可不创建新的 group ID；保留所有已有 group ID。后续首次添加第二个密码时，在同一原生事务内建立关系；这只减少未来无意义分组，不能冒充已有库问题的完整修复。

当前 FFI summary 不包含 `password_group_id`，它在加密 payload 中，所以“直接加一个 WHERE groupId”不是现成接口。长期需要原生的分页关系查询或受授权的派生关系索引时，应先作为兼容的 SDK 能力评估：由引擎维护索引与对象版本的一致性，支持旧文件/旧 writer 使索引失效重建，不将敏感关系直接塞进明文扩展。接口名称与数据布局尚未实施，不能把设计中的能力当作当前 MDBX API。

## 6. P2：统一原生存储接口与同步职责

从普通密码详情开始，将笔记/卡片/OTP、Passkey、附件和自动填充逐项迁入相同的原生身份和会话规则；使用现有各类型 payload adapter 保留语义，不统一扁平化成 Room 密码。旧 Room ID 只做导航兼容映射，新对象使用原生 UUID。逐入口替换，最后移除冗余投影写入，而不是一次全仓迁移。

本地保存仍需要一个有预期 revision 的持久原生事务：对象更新、必要历史/删除语义及可恢复 operation receipt 一并建立，不能把崩溃恢复必需信息全部“异步补写”。原生事务成功后立即更新当前显示及受影响索引；将 SAF 发布/WebDAV 增量传输、同步重试和冲突呈现交给独立协调器。网络 IO 不持有交互读取所需的长锁；不可避免的本地事务锁只覆盖有界工作。

保留历史机制的具体用途是多端并发、删除传播、冲突和恢复。没有证据支持删除它来加速详情。用户不需要为了普通保存理解分支/提交，UI 可以继续只呈现已保存在本机、待同步、同步失败与冲突；客户端减少重复组装/投影，与引擎保留正确历史并不矛盾。

## 7. MDBX4 的决策门槛与兼容要求

SDK/API 版本、物理 `schema_version`、文件 `format_version` 是不同概念。当前原生接口已经可以直接读取单个对象；先升级文件格式不会自动消除 Android 里的全库循环、重复开库和观察器重入。

仅当完成 P0/P1 后，真实代表数据仍在原生单对象读取、批量查询或本地事务中出现无法用兼容 API/可重建索引解决的瓶颈，才形成 MDBX4 的迁移 ADR。需要同时给出旧文件读取、未知字段往返、旧 writer 行为、失败恢复和性能证据，不能以“换一代应该快”作为迁移依据。

本方案的强制兼容条件：

- UUID、原生类型、Collection、revision、墓碑/历史、附件与跨对象引用保持语义；已知字段编辑从原 payload patch，保留未知字段和嵌套元数据。
- 普通未知扩展与未知关键扩展分开；不会因普通扩展字段存在就一律拒写。确实无法无损写回或未知 critical extension 时保留只读边界。
- GLITTER/TIGA 的资源授权、scope、期限与逐库/主应用锁定继续生效；部分不可读组不降级为可覆盖完整组。缓存不授予编辑权限。
- 同路径换文件、相同 UUID 的其他库、同步导入的新 revision、锁后迟到结果都不能命中旧内容或旧编辑基线。
- 不直接改引擎 schema，不清用户库、不重建密钥，不自动删除旧 group ID，不把新投影回写成新的原生事实。

## 8. 实施验收矩阵

以下是后续生产重构的验收要求，**不是本轮已通过项**：

| 维度 | 必须检查 |
| --- | --- |
| 工作量 | 1/100/500/5000/10000 个无关对象；选中详情读取数恒定，不枚举无关 payload；关系完整时只读组内成员 |
| 历史 | 固定对象数改变历史长度，再固定历史批次改变对象数；分别记录 native open、lock wait、query、decode、projection、首个内容时间 |
| UI | 真实列表点击进入、编辑返回、连续开关、列表刷新；选中对象只加载一次；元数据回写无重入，加载中无旧密码残留 |
| 分组 | 无组、旧单成员组、多成员、跨 Collection、未知/受限成员、远端新增/删除/移动，完整性和写入保护正确 |
| 授权 | 开始前锁、读取中锁/后台/取消、超时、源替换、GLITTER/逐条策略、自动填充独立认证 |
| 原生正确性 | 未知扩展、未识别 type/version、重复字段、附件/历史/引用、Passkey 不丢失；原文件独立重开核对 |
| 同步与恢复 | pending/failed 外部发布、慢文档 provider、并发本地提交/远端导入、恢复 journal；本地读取不等待网络，不误报同步成功 |
| 发行验证 | 两版分别编译/设备测试；涉及存储生产改动时按 AGENTS 执行旧 Release 合成数据 → 同签名实际 R8 覆盖升级、备份恢复和冷启动 |

性能门槛首先采用可确定的操作预算（详情不全库扫描、不重复开库、不写 Room），再在固定设备、足够样本和 Release 构建上记录首个可用内容 p50/p95。此次少量 Debug 样本不能定义所有手机的毫秒承诺。

## 9. 本轮验证与保留边界

两版各 5 个不同诊断设备方法通过（3 个真实原生路径规模对照、2 个真实详情组件对照）。这些测试通过表示复现与数据读取断言完成，**不表示性能已达标**。普通最终路径 runner 27.200 秒、UI 14.789 秒，FD 分别 26.421 秒、10.300 秒。

普通首次主/测试包构建 90.784 秒，随后新增 UI 和 action 探针、校正测试控件定位、修正夹具清理，测试包分别 70.402/39.132/64.346 秒；FD 主/测试包联合 105.140 秒。首次 UI 2 项中 1 项因 teardown 与在途读取竞态失败，原始日志保留，最终普通 2/2 与 FD 2/2 通过。生产源码未变，没有把 Debug 新装算作 R8 覆盖升级验收，也未新增无关 JVM 测试。

两个新增测试文件在两版同字节，7 个关键生产文件与本任务开始时哈希一致。原生引擎源码仅只读核对，没有修改 KMP。原用户与数据保留，只清理本任务自有测试用户；首次立即删除用户未成功，核实已停止后重试成功，MuMu 保持运行。

实际 APK 原生哈希核对发现一个既有来源记录缺口：普通 x86_64 与 provenance 一致；FD 实际为 c5acfb6d…，旧 provenance 记录为 65a533f0…。已独立读取前一轮自动同步验证 APK，确认同样是 c5acfb6d…，本轮 Gradle 原生构建任务为 UP-TO-DATE，未更换引擎。结果 JSON 记录两者完整哈希。本轮确认实际加载的产物和前轮一致，不能声称 FD 已与历史 provenance 完全一致，也没有直接把旧清单改成新哈希来覆盖历史验收范围；来源清单追溯是独立待补项。

FD 首轮 UI 另有 1/2 失败：未经过 MainActivity 启动门控的独立夹具，在主线程创建 ViewModel 前未完成安全存储准备；另一个 grouped 用例已经通过并观察到约 4.92 秒密码区域就绪。夹具补上实际 SecureStorageStartup.prepareWithRetry 前提后，两版重新打测试包（普通 100.621 秒、FD 50.305 秒），最终分别完整 2/2。没有放宽生产安全门控、删除断言或增加等待上限；各次 UI 样本都保留，不能说首次整批全绿。

源文件、诊断测试、构建与安装 SHA256、原始计时和失败记录均留存；计时日志只含数量、阶段、毫秒，不输出密码/payload。结果文件见 [结构化采样与验证记录](mdbx-detail-latency-332-results.json)。没有使用子代理、没有给其他会话发消息；没有提交、推送、发布或交付 APK。
