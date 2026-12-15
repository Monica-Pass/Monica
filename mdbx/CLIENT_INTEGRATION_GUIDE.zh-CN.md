# 在 Monica 接入 MDBX

[English](CLIENT_INTEGRATION_GUIDE.md) · [跨端字段与存储契约](../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md) · [新客户端从建库到重开](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/CLIENT_INTEGRATION_GUIDE.zh-CN.md) · [上游 Android 示例](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/android/README.zh-CN.md)

在现有应用里改功能，先从下表进入。开发独立客户端，按上游通用指南选择只读、读写、同步或完整管理能力。共同的数据语义见跨端契约。

## 从任务找代码

| 任务 | 代码入口 | 核对重点 |
| --- | --- | --- |
| 选库与升级 | [MdbxRepositoryRouter](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxRepositoryRouter.kt).repositoryFor → [Mdbx2Repository](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt) | 应用记录 ID 指定来源；RUST_MDBX2 走 Rust，KOTLIN_MDBX1 在此拒绝常规操作，交由管理页升级。 |
| 列表、详情与自动填充 | [Mdbx2VaultSessionExecutor](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2VaultSessionExecutor.kt) → `withNativeReadVault` / `withAutofillReadVault` | 先查摘要，按条目授权读取正文。自动填充有独立请求范围；借用的句柄不能带出回调。 |
| 改密码或自定义字段 | [MdbxPasswordEditor](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditor.kt) → [MdbxPasswordEditorPayload](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditorPayload.kt) | 从 begin、load 跟到 saveChecked。基于原始对象编辑，保留未知成员、字段保护位和关联。 |
| 批量操作 | [MdbxNativeManagerBatch](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeManagerBatch.kt) / [MdbxNativeTreeTransfer](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeTreeTransfer.kt) → [MdbxNativeOperation](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeOperation.kt) | 先核对具体分支。整树复制、单库移动和跨库转移的提交边界不同。 |
| 历史与差异 | [MdbxManagerScreen](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/ui/screens/MdbxManagerScreen.kt) → [MdbxViewModel](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/viewmodel/MdbxViewModel.kt) → `listDeltaHistory` / `listCommitDiff` | 跟进 showDeltaHistory、showCommitDiff 和缓存失效。 |
| 同步与发布 | [Mdbx2RemoteSyncCoordinator](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2RemoteSyncCoordinator.kt) / [Mdbx2SyncEngine](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2SyncEngine.kt) / [MdbxExternalPublicationQueue](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxExternalPublicationQueue.kt) | 区分增量同步与外部工作副本发布，失败后核对回执和待发布状态。 |

## 先证明接口可用

1. [MDBX3_RUNTIME_PROVENANCE.json](../Monica%20for%20Android/mdbx-engine/MDBX3_RUNTIME_PROVENANCE.json) → [源码清单](../Monica%20for%20Android/mdbx-engine/NATIVE_INTEGRATION_332_SOURCE_MANIFEST.json) → [build.gradle](../Monica%20for%20Android/mdbx-engine/build.gradle) → [mdbx_ffi.kt](../Monica%20for%20Android/mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt)。记录基础提交、补丁、绑定哈希和目标 ABI 的原生库哈希。普通版与 F-Droid 分别核对。
2. [Mdbx2NativeRuntime](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2NativeRuntime.kt).ensureLoaded() 加载后，在测试中核对 `mdbxRuntimeManifest()` 和 `mdbxBuildCapabilityManifest()`。MDBX3 是运行库，MDBX-2 是文件格式。仅看到 commit-history 或相同的 UniFFI contract 版本还不能证明新方法可调用。
3. 以下对照基于 [Monica b788e48](https://github.com/Monica-Pass/Monica/tree/b788e48b2d68c73299985048491ea35850a11bbb/Monica%20for%20Android) 和 [MDBX a026c02](https://github.com/Monica-Pass/Mdbx/tree/a026c0269e9305621d46c2ba13a4afcb58a196f6) 的源码。上游文档固定在 8933dc8。每次换版都要重新比较双向差异，再实测加载和调用。

| 能力 | 此版 Monica Kotlin 绑定 |
| --- | --- |
| 原始历史与预览 | `listCommitHistory`, `listCommitHistoryV2`, `listCommitDiff` |
| 仅上游有，接入前需移植导出并重生成绑定 | `listHistoryActivity`, `listHistoryGroups`, `describeCommit`, `listObjectHistory`, `compareEntryRevisions`, `restoreEntryContent`, `executeGroupedWriteOperation`, `groupedOperationId` 均缺失 |
| 下游已有，替换原生库时必须保留 | `getVaultRevision`, `executeGuardedNativeOperationReported`, `executeGuardedExternalNativeOperationReported`, `restoreCompleteBackup` |

下列命令在 `Monica for Android/` 执行。第一条应找到声明，第二条在上述基线无匹配。若结果变化，检查签名、DTO 和实际打包的库。

```powershell
rg -n 'fun .?(getVaultRevision|executeGuardedNativeOperationReported|listCommitHistory|restoreCompleteBackup).?\(' mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt
rg -n 'fun .?(listHistoryActivity|listHistoryGroups|describeCommit|listObjectHistory|compareEntryRevisions|restoreEntryContent|executeGroupedWriteOperation|groupedOperationId).?\(' mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt
```

在 Windows 上，若绑定的 SHA-256 不符，先用 `git ls-files --eol mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt` 检查换行。上述基线的清单记录 LF 版本。分别比较提交原文与工作区字节，确认是否仅有 CRLF 差异；仍不一致时先查明来源。原生库始终按原始二进制字节校验。

## 打开已有库

先用 `inspectVaultMigration` 预检，未初始化、格式超前或遇到未知关键扩展时停止写入。升级前取得确认，使用引擎创建迁移前备份，验证数据库及另行保存的外部 Blob，再通过应用的升级流程迁移并重开。普通 `openVault` 可能在口令校验前执行维护，不能用来在原件上探测或做只读预览。单文件备份、快照与 `exportCompleteBackup` 的覆盖范围不同。

应用记录 `databaseId`、库身份 `vault.info().vaultId`、库内 `collectionId` 和 `objectId` 不能互换。保留原生 ID 与文件夹映射。仅开放 Sky、Multi、Power；遇到 Glitter 保留原库并提示不支持。认证或密钥异常走恢复流程，保留密文和配置。切库预览只读；锁定、后台、取消和切库立即撤销展示，迟到结果再次检查授权。

## 例：编辑一个密码，保存时进程中断

1. 在编辑会话中留存来源、条目基线和原始 JSON。按类型和业务版本选择 Adapter。保留未知成员、精确数字、缺失与 null 的区别；不支持无损编辑时只读。Room 投影受 `requireRoomMirrorAllowed` 限制。
2. 跟进 `saveChecked` 的 `withMutatingVault`、会话检查和来源租约。先取 `getVaultRevision()`，再读构建命令所需的数据并复核基线。已有 [MdbxOperationJournal](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxOperationJournal.kt) 记录时先恢复。新请求在调用原生代码前持久化操作 ID、请求和命令摘要、目标与修订信息，标记已进入原生调用边界。
3. 通过 `commitNativeOperation` 提交。按返回类型处理，不能用异常文案推断提交结果。通用的 `executeWriteOperation` 没有预期修订参数，不能替代这里的保护。

| 结果 | 后续动作 |
| --- | --- |
| `Committed` | 从原库读回，再更新投影。外部工作副本完成处理后，`journal.finish` 在原来源核对 `getOperationReceipt`，重新投影并复核授权，再完成日志 |
| `NotApplied` 或 `RevisionConflict` | 让原有日志逻辑处理已明确拒绝的请求。冲突时重新加载、比较并确认，不能用旧表单覆盖新修订 |
| `Unknown`、崩溃或回执暂不可见 | 保留已进入原生调用的记录。核对同一来源和库身份；有回执就读回。无回执时，仅在原请求、修订、目标和命令都匹配时沿原操作 ID 重试，否则停止并保留恢复路径 |
| 本地已提交，发布失败 | 保留待发布状态，按原流程补发布并核对远端修订。不能把本地成功当成已同步，也不能重新创建对象 |

## 批量、历史和恢复

- 同一库中，能装入一个原子批次的操作尽量一次提交。先核对条数、字节数和附件限额。必须全成全败时超限就拒绝；允许分批时持久记录每批身份、进度和回执。整树转移可能逐节点提交。跨库移动先验证目标的对象、附件及引用，再按来源修订处理原件，允许报告部分成功。
- `listDeltaHistory` 用 `listCommitHistory` 每页至多 100 条、累计至多 120 条。做「更早记录」时要让游标经过仓储、ViewModel 和页面，按提交 ID 去重。单沿分支 HEAD 的父链回溯可能遗漏其他对象版本。活动归组不改变提交身份或回滚边界。
- `listCommitDiff` 的预览可能含敏感正文，不能放进日志、常驻列表或保存状态。当前实现用现有目录计算路径，不能据此断定历史位置。字段名、截断预览和完整历史版本的证据不同；缺失时明确标注不可用。
- 例：`password_plain` 存在时即使是空字符串也优先，缺失时才走旧 `password` 解码。仅恢复后者可能不会改变页面上的密码。`custom_fields` 和 `customFields` 也要验证别名。接入上游恢复前，确认字段映射、设备授权、当前条目 head 与应用修订保护；恢复后重开核对用户看到的值、未选字段、位置与附件。
- 分段同步按跨端契约成对保存 checkpoint，核实引用 Blob 后再确认。缺段、认证失败与修订冲突不能当成功。普通版与 F-Droid 分别核对来源能力，F-Droid 不提供 OneDrive。

## 按改动验收

在普通版 Android 工程根目录，使用 JDK 17 和合成数据。设备命令限连接一台专用测试设备，x86_64 需要额外加 `-PincludeX86TestAbi`。

```powershell
./gradlew.bat :app:testDebugUnitTest --tests '*MdbxPasswordEditorPayloadTest'
./gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=takagi.ru.monica.repository.MdbxPasswordEditorInstrumentedTest'
```

| 现有入口 | 按需补测的情景 |
| --- | --- |
| [Mdbx2MigrationInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2MigrationInstrumentedTest.kt), [MdbxCompleteBackupTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxCompleteBackupTest.kt) | 拒绝升级、备份失败、恢复后重开并读取外部附件 |
| [MdbxPasswordEditorPayloadTest](../Monica%20for%20Android/app/src/test/java/takagi/ru/monica/repository/MdbxPasswordEditorPayloadTest.kt), [MdbxPasswordEditorInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxPasswordEditorInstrumentedTest.kt), [Mdbx2UnknownTypeInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2UnknownTypeInstrumentedTest.kt) | 密码别名共存、显式清空、未知大整数往返、锁定后迟到结果、并发编辑 |
| [MdbxProcessRecoveryInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxProcessRecoveryInstrumentedTest.kt), [Mdbx2ExternalPublicationInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2ExternalPublicationInstrumentedTest.kt) | 提交后进程退出、发布失败重试，重开确认对象只创建一次 |
| [Mdbx2RepositoryInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2RepositoryInstrumentedTest.kt), [Mdbx2ConflictResolutionInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2ConflictResolutionInstrumentedTest.kt) | 超过 120 条历史、文件夹改名后的历史路径、恢复前 head 变化 |

右列是验收目标。分别记录实际变体、源码和补丁、ABI、已运行测试及未验证场景。绑定编译不能证明设备加载或页面操作成功。
