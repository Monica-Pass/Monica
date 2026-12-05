# Monica Android MDBX 接入复核交接 · 1.0.332

日期：2026-11-28。交接目的：请 MDBX 会话按当前实际源码复核 Monica Android 接入还有哪些不足，给出有证据的优先级和后续建议。本文件汇总已完成工作与已知限制，不替代独立代码审查，不代表 MDBX 4.0 已发布或全部客户端接入完成。

## 工作区与来源

相对于共同工作区根目录，普通 Android 位于 `Monica-main/Monica for Android/`，canonical F-Droid 位于 `.codex-worktrees/monica-fdroid-nearby-steam/`，独立公共实现位于 `mdbx/`。三者都有需要保留的未提交修改。当前 Android 仍为未发布 1.0.332，普通 code12、F-Droid code39；本轮没有提交、推送、标签或发布。

| 仓库 | 交接时分支/HEAD | 说明 |
| --- | --- | --- |
| Monica-main | main / `33a3bda2e5509778df12265f21b66f7354f8fbc3` | 还须审查工作区差异，不能只看 HEAD |
| canonical F-Droid | main / `e3e694d94fae82bd573d985710fb8cf91c5fb436` | origin 已核对为 `https://github.com/Monica-Pass/Monica-Fdroid.git` |
| 独立 MDBX | master / `f004673ef07a04c31702eaf1015e062f29730537` | 公共能力修改仍在工作区，尚未形成发布版本 |

本次文档交接重新核对了 [原生来源清单](../../mdbx-engine/NATIVE_INTEGRATION_332_SOURCE_MANIFEST.json)：公共源码和 canonical `Mdbx-ffi` 各180个输入均存在，逐文件SHA与各自清单一致，普通版与F-Droid清单字节一致。此核对没有重新编译，也不证明已发布 SDK 与当前工作区等价。继续对照 [运行时来源](../../mdbx-engine/MDBX3_RUNTIME_PROVENANCE.json)、补丁和生成绑定，尤其区分构建树的各ABI SO与历史实际APK内SO，不仅比较版本字符串。

先读各仓适用 `AGENTS.md`。普通仓契约位于 `Monica-main/docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md`，接入指南位于 `Monica-main/mdbx/CLIENT_INTEGRATION_GUIDE.zh-CN.md`。此前 `.codex-tasks/20261127-mdbx-product-review/REVIEW.md` 是修复前线索，需要用当前调用链重新判断，不能直接重报为现存问题。

## 当前实现与入口

以下是原生接入报告声明并有对应测试的范围，请逐入口检查是否有遗漏或绕路。源码均相对 Android 工程的 `app/src/main/java/takagi/ru/monica/`。

| 范围 | 当前设计 | 首要入口 |
| --- | --- | --- |
| 密码/账号组/自定义字段 | 授权原生基线、字段差量、事务内修订检查、先提交后投影 | `repository/MdbxPasswordEditor.kt`、`MdbxPasswordEditorPayload.kt`、`PasswordRepository.kt` |
| 安全项目/Passkey/API Token/Steam | 原始payload与原生身份；保留未知字段、嵌套值、精确数字、null/缺失；未来类型/schema只读 | `repository/MdbxNativeSecureEditor.kt`、`MdbxNativePasskeyEditor.kt`、`MdbxNativeSteamEditor.kt`、`SecureItemRepository.kt`、`PasskeyRepository.kt`；另查API Token调用方 |
| 提交与恢复 | 稳定operation ID、调用前持久加密journal、原生receipt、提交后重建投影；不以旧Room回写撤销已提交原生结果 | `repository/MdbxNativeOperation.kt`、`MdbxNativeReference.kt`、`Mdbx2Repository.kt` |
| 附件 | 原生UUID、加密暂存和待上传/删除意图、组合原生事务 | `repository/MdbxNativeAttachmentEditor.kt`、`MdbxAttachmentCekPayload.kt` |
| 复制/移动/批量管理 | 有限同库操作合并提交；复制创建新身份；跨库先核验目标、再校验来源并软删除 | `repository/MdbxNativeTransfer.kt`、`MdbxNativeManagerBatch.kt`、`MdbxManagerSelection.kt` |
| 导入/恢复 | 64对象、128KiB payload加标题预算；完整准备后加密ready manifest；详情页显式继续 | `credentialexchange/MdbxImportResumeStore.kt`，以及导入writer、协调器和详情页调用方 |
| 自动填充/归档恢复 | 读真实原生对象并核修订；原生UUID参与本机隐藏；归档/回收恢复复用全状态投影身份 | `autofill_ng/` MDBX来源/授权解析、`domain/provider/MdbxPasswordProvider.kt`、相关DAO与原生编辑器 |
| WebDAV | 连接与备份设置隔离；密码/密钥文件组合；空目录与失败区分；不可变增量及Blob同步 | `repository/Mdbx2RemoteSyncCoordinator.kt`、WebDAV文件源、MDBX打开/创建页 |

Room schema88的迁移与原生引用已有验证。`commitRoomThenMirror` / `commitMirrorThenRoom` 仍存在于非原生兼容分支；应检查 MDBX 可编辑入口是否都在到达它们前正确分流，不能仅凭函数仍存在判定新路径失败。旧 MDBX1 迁移保持独立。

同库管理批次当前限制为128对象、128KiB payload、8MiB累计附件、64附件、256命令。已有100对象复制一次提交、100对象同库移动一次提交、无变化零提交的设备证据。这不涵盖所有高层操作，也不等同于大库性能验收。

## 可用证据及适用范围

| 报告 | 结果摘要 | 不能扩大到的结论 |
| --- | --- | --- |
| [原生接入设计/覆盖表](mdbx-native-integration-332-design.md)、[报告](mdbx-native-integration-332.md)、[结果JSON](mdbx-native-integration-332.json) | 公共host950通过/1既有ignored；两版各279JVM、116不同设备方法；真实force-stop/新PID恢复；旧331→332→最终332实际R8覆盖升级、旧记录/新写/冷读、MDBX系统填充、便携导出恢复 | 普通109项组合宿主600秒超时，设备随后109/0/0，不能称驱动整批成功；运行限MuMu35/x86_64；三ABI构建不等于ARM运行；合成provider精确URI授权不等于系统DocumentsUI已修复 |
| [WebDAV报告](mdbx-webdav-fixes-332.md)、[结果JSON](mdbx-webdav-fixes-332.json) | 两版各271JVM、42不同设备方法；真实坚果云HTTPS独立合成双副本，附件、并发改名、后台期间二次编辑到达对端；冲突重开列目录12→9次 | F-Droid3项限流后同包复测；不是长期性能基准；这是原生接入扩大修改之前的批次，不证明最新SDK/当前全部源码已重跑真实云场景 |
| [全量备份统一](full-backup-unify-332.md) | 两版各40JVM、61不同设备方法；文件夹/WebDAV/普通版OneDrive复用页面和恢复控制器，合并/替换/取消/锁定等 | 范围为Monica本地全量备份；外部MDBX整库原生身份、因果历史、Blob与远端增量不能据此视为已完整备份；OneDrive未用真实账号验收，F-Droid不含OneDrive |
| [生成历史](generator-history-332.md) | 自动保存生成器和推荐密码，紧凑Sheet；两版各39JVM/10不同设备方法；实际R8升级/冷启动/全量文件夹备份恢复 | 全局生成历史不属于所选数据库便携导出的范围，历史记录不等于密码库已更新 |
| [历史分类与日志](history-filter-log-audit-332.md)、[结果JSON](history-filter-log-audit-332.json) | 两版各45JVM/16不同设备方法；可见分类；修正敏感字段、带分隔符秘密、异常消息日志缺口；检查内存/文件/诊断/Logcat；改密确认、取消不写入 | 此最后一轮仅Debug，没有重跑R8；通用保存/改密用例主要是Local合成账号，不能替代MDBX原生目标的更新验证；原生接入任务的MDBX填入测试也不能自动证明MDBX改密写回完整 |

不要把以上测试数相加成同一套覆盖率；它们有重叠、不同源码快照和运行条件。详细方法名、APK哈希、输入快照、失败与复测在各JSON及本地任务目录。

## 已知限制，优先复核

1. **公共SDK收敛与第三方可用性。** 原生公共修改和Android固定清单已对齐，但仍未发布；核查独立MDBX、Android vendored、KMP overlay、CLI实际依赖与能力标识是否一致。不能因180个输入当前匹配就宣称KMP/CLI已迁移或仅靠公开发行包即可复现。检查guarded写入、组合附件事务、receipt和完整备份能力是否需要重复补丁。
2. **每个实际写入口。** 除主编辑器，还查自动填充“推荐强密码→保存/更新原MDBX项目”、输入法/系统Passkey使用后更新、API Token、Steam生命周期、排序/收藏/归档/批量、旧数据迁移、后台任务是否仍从Room重建payload或取得未经授权的新修订。给出调用链与具体保留/覆盖结果。
3. **完整原生备份与跨库边界。** 用户是否能得到独立可恢复的MDBX整库包，是否包含所需Blob、历史/快照引用、密钥材料边界及同步元数据；确认`.mdbx`、本地附件与远端`.mdbx.sync`职责。迁移文字提示不等于一键完整备份。便携ZIP/KDBX和本地全量备份的范围不要混用。
4. **中断和结果未知。** 当前测试覆盖原生已提交/投影失败以及导入首批64行后force-stop；ready manifest之前的不完整草稿保留但不自动恢复。检查所有阶段能否识别状态、提示用户、显式继续，是否可能重复创建或覆盖后续编辑。不是掉电、磁盘满或文件系统故障验收。
5. **跨库与引用。** 跨库无法原子回滚；目标形成新历史起点，来源完整历史不搬运，复杂引用无法证明无损时拒绝。核对移动/复制、Collection归属、tombstone、共享Passkey材料和部分成功提示是否与承诺一致，不能为了完成转换静默丢字段。
6. **提交、历史和成本。** 复杂文件夹递归仍逐层提交，没有通用历史折叠UI；4097行测试是正确性证据，尚无全面性能/写入放大基准。按你先前建议分别计量业务commit、对象版本、快照和恢复备份；无变化/幂等/投影刷新不应制造业务提交，也不能为减少数量重写已同步因果历史。KMP逐次写前完整备份是旧审查线索，须复核当前实现。
7. **远端与附件规模。** 附件恢复仍先完整下载/核验远端对象，未新增HTTP Range；仍依赖目录发现，没有远端目录版本缓存。查断连/限流/并发删除、远端新段、旧游标校验及大附件成本，别把一次12→9列举当作性能问题已解决。
8. **验收缺口。** 最新原生接入与最后日志修改没有联合重跑真实云；缺物理OEM/ARM运行、掉电/盘满和独立第三方客户端往返。检查原生数据的未来schema、未知类型、精确数字、附件/历史/引用在Android与真正独立客户端之间的往返，而非只验证Room或同一Adapter自往返。

这些条目是已知限制或待证实问题清单，不是预判每一项均有缺陷。已经修好的旧问题应明确关闭；没有证据的项标为待验证。

## 期望输出

请在指定MDBX会话继续完成独立复核，并形成一份可定位的审查报告：

- 按P0/P1/P2列出现存问题，给出文件/行、入口、触发条件、数据后果和证据；区分静态发现、实际复现、已知产品限制及测试缺口。
- 明确旧审查哪些问题已关闭、哪些只解决了一部分；不要只重复“还需更多测试”。
- 给出最小修复方向、对应回归及应收进公共SDK还是Android Adapter；列出第三方可用与4.0前真正必要的阻塞项。
- 优先审查和必要的合成复现。本次用户授权是检查不足；不要据此直接发布4.0、替换格式/加密或执行大规模重构。

不要使用子代理，不索取睡着用户的日志，不操作真实密码库。保留工作区已有修改与失败证据。需要构建时遵守D盘、共享缓存与增量构建约定；Rust target、APK和大产物直接落D盘，不全量复制仓库。优先现有MuMu，结束保留运行、原用户和数据盘；不要清应用真实数据。提交/推送/发布/APK交付仍不在本次授权中。

本次交接只新增文档和精简来源核对记录，没有重新构建或执行设备测试。交接开始C/D剩余约52.23/125.34GiB；上一任务已回收221,335,896字节过期Debug APK，保留唯一Release/映射/恢复材料。公共MuMu原用户0/10/11/12/16保留、当前用户0且运行中；再次使用前重查实时状态。
