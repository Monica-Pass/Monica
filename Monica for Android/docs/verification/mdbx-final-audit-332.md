MDBX Android / canonical F-Droid 最终扩大审查 · 1.0.332 · 2026-11-28

结论：主要业务已原生接入，但不能宣布“所有入口可靠性已收尾”。本轮合并为六类剩余缺陷，其中三类 P1 建议作为收尾阻塞项，另三类 P2 应修复或明确保留。不是推翻已通过的编辑器、附件、完整备份及候选重试工作，也不是要求等待 MDBX 4.0 才能修。

本轮范围：普通 Android、canonical F-Droid、实际 Android vendored Rust；排除 KMP。沿界面、ViewModel、Repository、执行器及 FFI 读取源码，并核对既有计时证据；未修改生产代码，未新增构建或设备复现，未使用子代理，未接触真实库。下面的缺陷均为当前源码可定位的静态调用链结论，触发步骤是后续回归要求，不冒充本轮运行结果。

| 编号 | 优先级 | 剩余问题 | 直接影响 |
| --- | --- | --- | --- |
| F01 | P1 | 多个管理操作缺少新意图的最终会话授权 | 操作等待/读取期间锁定或后台后，旧请求仍可能开始新的原生写入 |
| F02 | P1 | 整目录跨库移动没有目标整树完成核验 | 目标子项被改变后仍可能删除源树；保留源库的条件不完整 |
| F03 | P1 | ZIP/KDBX 转换导出沿用不完整的 payload 映射 | 支持读取的原生账号可能导出空凭据、漏自定义字段或丢目录 |
| F04 | P2 | 目录创建/递归复制没有稳定的可恢复操作身份 | 本地已提交但发布报错后重试，可能重复建目录和部分子项 |
| F05 | P2 | 复制完成确认仍可在 SourceLease 之外清 journal | 来源改变后可能清除原操作恢复关联并误报完成 |
| F06 | P2 | 自动填充单对象无法检查仍被当作扫描完整 | 没读到已有匹配账号时，仍可能直接进入新建 |

**F01：会话授权覆盖不完整**

`ui/screens/MdbxNativeManagerScreen.kt:134` 只在启动 mutate 时检查授权；其任务运行在 rememberCoroutineScope。生命周期观察器 86 行清空界面状态，但没有取消该 scope 中已经启动的写任务。`ui/screens/DatabaseManagerScreen.kt:86,119` 也没有把前后台代次绑定到新写意图。不能把“界面消失”理解成“排队写入必然取消”。

`repository/Mdbx2Repository.kt:1277` 的 createFolder，以及 1310/1327/1341/1357 行目录改名、移动、删除、恢复直接调用 executeWriteOperation。`deleteNativeObject:271`、`renameNativeObject:1164`、`managerMove:1087` 没有最终业务授权回调；`managerDeleteVerifiedSource:1094`、`managerDeleteTree:1111`、`managerDeleteSelection:1130` 只有耗时读取前的 isUnlocked 检查。读取完附件、整树之后，只剩 native revision/source guard，未重新核对 lockGeneration、foregroundGeneration、dataReadGeneration。

范围还包括历史管理旁路：`viewmodel/MdbxViewModel.kt:2985,3036,3167,3192,3277` 用 viewModelScope 发起撤销提交、创建/删除/恢复快照和解决冲突；`requireCapability:2613` 只核能力。对应 `Mdbx2Repository.kt:2129,2152,2165,2171,2400` 没有应用会话最终授权。Rust 的快照授权仍存在，不能称为没有引擎权限检查；问题是 Android 锁定/后台代次没有传达给已打开的句柄。

`Mdbx2ReadSessionCache.kt:24` 的 canRetain 控制复用与保留，不是写授权；在用句柄不会因为 clear idle cache 就被当场撤销。`Mdbx2VaultSessionExecutor.kt:413` 还会先恢复旧的外部发布，这能显著拉长前置检查与新操作之间的窗口。`MdbxSourceLease.kt:24` 只检查协程取消和来源，`MdbxNativeOperation.kt:17` 不会补上应用锁代。对直接 executeWriteOperation 的目录路径，连提交前这次 source check 都没有，只有执行器前后校验。

最小修复：新用户意图在进入等待前捕获会话代次，等待/大读取后、进入 native 前再次验证，复用已有 mdbxAttachmentAuthorization 或等价共享机制。所有管理操作列清单统一覆盖；不要把前台限制粗暴加到执行器全部操作，后台同步以及已提交内容的外部发布仍需按各自授权/恢复契约处理。已经进入 native 的调用不能靠取消假定回滚。

回归：持有库锁让创建/改名/删除/快照恢复排队，再锁定或 Home，释放锁后要求新增业务 commit 为零；在附件核验/树枚举中途撤销授权，再检查源未删、journal 保留。覆盖锁定后快速重新解锁的代次变化。当前没有本轮设备复现，不声称已发生越权写入。

**F02：整目录移动没有把目标核验带到删除源树之前**

真实入口 `DatabaseManagerRepository.transfer:149`。平面 MDBX 条目选择走 `MdbxManagerSelection.kt:26`，在移动时调用 batch.verify 再删源；单对象路径 `DatabaseManagerRepository.kt:252` 也调用 managerVerifyCopy。

目录分支不同：`DatabaseManagerRepository.kt:229` 新建目标目录，239 行递归所有孩子且固定传 copy=true；每个子项按“复制”完成，跳过 254 行的移动核验，并在 258 行清理对应复制 journal。最后 242 行调用 removeCopiedFolder，278 行仅检查源 revision 后交给 managerDeleteTree。没有持久目标树映射，也没有在最终删除源树前核验目标全部对象、附件、目录 profile。

触发：目录有多个孩子，先复制的孩子在后续孩子复制期间被目标端修改、删除，或者外部合并改变它；源库没有变化。最终源 revision 检查仍通过，源树会被软删除，目标却不再是刚确认要移动的完整内容。这里缺的是删除前本应完成的核验，不要求跨库实现不存在的分布式原子事务；即使补上核验，核验后任意第三方写入的残余竞态也必须另行界定。

最小修复：为整棵树保留 operationId、源摘要、目标 ID 映射和分步进度；发布/合并完成后逐项核验目标整树，失败则保留源树与恢复记录。最小保守替代是暂时禁止整树跨库“移动”，只开放明确标注的复制。源库软删除和历史仍提供恢复可能，未证明永久数据丢失。

回归：两个孩子，复制第一个后用第二 writer 修改/删除目标第一个；最后必须拒绝删除源树。另覆盖目标 SAF 合并改变内容、附件缺失、恢复进程、目标来源切换。既有 `DatabaseManagerTransferTest.kt:179` 证明两目录正常移动，未覆盖这些失败窗口。

**F03：转换导出与原生读取的支持范围不一致**

实际路径：`DataExportImportViewModel` → `DatabaseArchiveExporter.kt:44` 或 `DatabaseKdbxExporter.kt:51` → `DatabaseExportSnapshotLoader`。专用 MDBX 完整备份不经过这条路径。

`transfer/DatabaseExportSnapshot.kt:162` 读取原生 payload，165 行仅按 entryType 过滤 login/password，166–189 行手写读取顶层 snake_case 字段，既不检查 schema，也不解析 data.entry 包装。Rust `object_facade.rs:404,1329` 返回 payload JSON，没有替 Android 展平包装。

三个可定位例子：

- 已有 `MdbxAutofillReaderTest.kt:75` 使用受支持的 `{"data":{"entry":{"id":123,"username":"MDK|native","password":"secret","loginType":0,"appPackageName":"app.test","isArchived":false},"customFields":[]}}`。导出器却在根对象读取 username/password，缺失值变成空字符串，再构造正常 PasswordEntry；ZIP/KDBX writer 仍计为已导出条目。标题可见、凭据为空，不能接受静默成功。
- 原生密码字段读取 `MdbxPasswordEditorPayload.kt:58` 支持 customFields/label/isProtected；转换导出 169–172 行只读 custom_fields/title/is_protected，可能漏掉全部字段，或把保护属性变为 false。
- 导出分类 `DatabaseExportSnapshot.kt:164` 依赖 payload 的 mdbx_folder_id，未使用原生 `MdbxStoredVaultEntry.folderId`。CLI/第三方对象即使实际位于某目录，只要没有 Monica 冗余提示字段，导出就可能掉到根目录。

最小修复：复用有版本与编码语义的原生转换器；用真实 collectionId 和原生目录树定位目录；保留受支持的字段别名及保护位。不能转换的 schema、未知类型、关系或字段应给出明确的不完整结果/拒绝，不能用默认空值替代内容再报成功。这里不要求 KDBX 无损承载 MDBX 任意扩展，但必须识别并告知无法表达的内容。

回归：上述已支持包装 payload、camelCase 自定义字段/保护位、无 mdbx_folder_id 的真实子目录分别导出 ZIP/KDBX并独立恢复比较；未知版本负向用例必须显式失败或清楚报告损失。当前为静态确认，没有新增导出包实测。

**F04：目录创建和递归复制失败后无法幂等续办**

`Mdbx2Repository.kt:1280` 每次生成新 folderId，1282 行生成新 operationId；未保存稳定 journal。native 创建成功后，执行器在 finally 发布外部文档，发布失败会把异常抛回 UI（`Mdbx2VaultSessionExecutor.kt:428`），原生创建不会因此回滚。下一次同名创建先恢复旧发布，再生成第二组 ID。界面已经把名称对话框关闭，只报告操作失败，没有恢复原创建意图的路径。

递归目录复制 `DatabaseManagerRepository.kt:229,239` 也没有整树意图；第二个孩子失败后，目标的空目录/前几个孩子保留。重新复制会再次建目录，旧的子项 journal 也会因新目标目录导致 requestHash 改变而转成新操作。这不是平面单对象复制/普通密码新建已经修复的稳定 ID 路径。

最小修复：一个用户创建意图持久化 folderId/operationId/来源/基线，结果未知时先查 receipt 并恢复发布，不把它当新建；整树分批保存进度和目标映射，可允许多次 bounded commit，但必须能恢复同一任务。不要按目录名字做全局去重，用户可能有意创建同名目录。

回归：native 创建之后注入一次 SAF 发布失败，再重试并独立重开外部库，目录数和业务 commit 不重复增长；整树第二个孩子失败后重启恢复，已完成孩子不重建。

**F05：复制完成确认可绕过来源绑定**

`Mdbx2Repository.kt:1079` 的 managerCompleteCopy 在 journal 锁内只匹配 objectId，直接 complete。`MdbxManagerSelection.kt:32` 的批量完成路径只比较目标 IDs，同样不进入目标库的 session。`MdbxOperationJournal.kt:89` 仅在 MdbxSourceLease.active 非空时核验来源；这两个入口正常就是无 lease。

因此复制/目标核验已返回、完成确认尚未发生期间，同一个 databaseId 的来源配置若改变，旧 journal 仍可能被删除。平面复制有传输前授权与写入保护，但不能因此宣称最后确认也已经核来源。单份 managerCompleteCopy 还用于 API token 转移和目录子项复制。

最小修复：完成确认走目标来源绑定的 session，核对 source/vaultId/operationId/receipt，恢复必要发布并最终核验后再清理。不能只给 journal.complete 加一个可空 check 或以 objectId 相同替代来源证明。这里确认的是恢复关联可能丢失，不宣称已复制对象因此被删除，也不外推为所有复制有问题。

回归：copy 返回后、complete 前替换目标 DAO 来源，要求 journal 字节保留且调用失败；对 manager 与 manager-batch 分别测，正常来源确认可清理。既有 `MdbxGapClosureTest` 的来源切换测试位于有 lease 的完成链，不能替代这里的覆盖。

**F06：单对象自动填充检查不完整未向上传播**

沿用上一轮未关闭问题，当前源码仍存在。`MdbxAutofillReader.kt:119` 把未来 schema 与正常过滤一起返回 null，123–128 行授权限制/对象不再对应原摘要也返回 null；parse 在 267 行把非取消解析错误归为 null。snapshot 68–88 行只收集非 null，却仍返回无 incomplete 标记的快照。`AutofillPasswordSource.kt:158` 仅整库 snapshot 为 null 才标记 unavailableMdbx。

结果：活动 login 因不支持版本、无法解析或读取变化而无法判定是否匹配，保存页仍可能理解为“完整扫描且没有匹配”并进入新建。整库失败/扫描异常的候选重试 UI 已修复，不重开该旧问题；这是更细粒度状态丢失。

最小修复：区分正常排除（明确非密码、归档、已删除）与活动 login 无法检查；只传非敏感的库级不完整状态，保留已加载候选，提供重试/用户明确新建。不要绕过 native 授权或强解未来格式。

回归：同库正常候选加一个未来版/拒绝披露/解析失败/修订变化 login；正常候选仍可选，扫描不完整可见，不自动把结果当完整零匹配。取消、锁定不发布迟到候选。

**已经有证据的进展与这次未新增缺陷的区域**

- 密码、SecureItem、Passkey 的 Repository 原生分流位于旧 Room 补偿之前；Steam/API token 主要保存路径已有稳定意图、receipt 和最终授权。不能因仍存在旧补偿 helper 就说原生接入没有完成。Steam/部分 journal 有意保留最后 receipt 到下一次不同请求，不作为泄漏或失败项。
- 通用对象编辑器和普通附件写入、FAILED/PENDING 外部发布恢复、post-commit pending、LAN 复合操作、当前/历史/快照 blob 完整备份沿用此前限定验收。此次新增缺陷是其他入口漏用已有保护，不撤销已有测试结论。
- 导入采用有界批次和原生 receipt，onCommitted 表示本地已提交，不表示已发布到 SAF/云。没有把批量多 commit 本身列为错误。
- 远程增量同步先上传引用 blob 再发布段，完成时核 commit inventory；此次未形成额外确定缺陷。跨远端配置切换的完整流程及真实云并发未新增实测，不能凭阅读声称全面通过。
- 全应用本地备份与专用 MDBX 完整备份是不同范围。`PasswordEntryDao.getLocalBackupEntries` 明确排除 MDBX，SecureItem 的本地备份也过滤原生所有权；WebDAV/文件夹/普通版 OneDrive 本地备份入口未调用 exportCompleteBackup。不能宣传它自动包含整份 MDBX；这是产品范围限制。F-Droid 不承诺 OneDrive。

**新建耗时证据复核**

已核对两版 mdbx-create-latency-332 报告及结构化结果相同、计时测试源 SHA、4 份最终设备日志 SHA/成功结果、每端 8 个不同方法以及复用主 APK SHA。只复核已产生证据，没有重新运行计时。原始失败和初版探针保留，使用补齐同 writer 对照的最终数据。

| 合成条件：MULTI、额外 500 对象和 500 次独立提交 | 普通版 | F-Droid |
| --- | --- | --- |
| 原生提交 | 5.9–7.6 ms | 5.7–8.6 ms |
| 同一管理器内部连续新建 | 39.6–43.2 ms | 40.2–45.0 ms |
| 强制丢弃句柄后内部新建 | 149.4 ms | 154.0 ms |
| 同一 writer 外部连续新建 | 115.1–123.1 ms | 110.1–115.0 ms |
| 两个 executor 交替发布后的外部管理器新建（含强制丢句柄样本） | 876.7–996.8 ms | 896.4–1010.2 ms |

普通密码页与管理器直接提交原生 CreateEntry；Room 是后续投影。外部 SAF 库先写工作副本，再 portable backup/回读校验/必要合并，所以“已原生接入”不等于“每次只写一个文件”。这里接近一秒的成本主要在提交后合并；不能把它泛化为每次保存，更不能据此确认用户手机正在走该路径。

这是 MuMu API35/x86_64/Debug 的 Repository 调用耗时，不是完整 UI 点击到绘制时间，不是 p95，没有物理 ARM/OEM、大附件、大库或真实云性能承诺。跨页面 executor 重建是否导致不必要合并只是下一步优化假设，当前未证明，不列已确认缺陷。具体过程参见同目录 mdbx-create-latency-332.md。

**收尾验收边界**

先关闭 F01–F03 的确定风险，再补 F04–F06 的失败重试/状态传播；每项都给普通版和 F-Droid 的故障注入与正向对照。修复应集中复用现有授权、journal 和原生转换边界，避免继续让各页面自己实现恢复逻辑。无需先改磁盘格式或启动 4.0 重构。

保留限制：管理器附件 16 MiB 合计与普通附件 64 MiB 不一致；跨对象关系/未知引用拒绝复制；prepared/unknown 操作需要保守恢复；未知字段字节保留不代表所有未来 schema 都能编辑、自动填充或转换导出。4.0 必须兼容在途 journal/receipt/类型编码，不能仅替换 .so 后假定完成升级。

最终修复后仍需当前源码对应的 R8/安装升级验证。已核候选 UI 重试是 Debug，旧 R8 证据不能覆盖后改 UI；ARM64 真机、OEM、盘满/掉电、真实外部 provider/云并发仍未在本轮覆盖。可以有边界地宣布主要原生接入完成，不能宣布无不足、全部平台安全和性能已验证。

本轮仅新增审查文档和本地核验记录；无提交、推送、发布或 APK 交付。磁盘与清理状态记录在本地任务 storage.json，无新增 APK/映射/构建/设备夹具可回收，已有近期/未知状态恢复与诊断材料保留。
