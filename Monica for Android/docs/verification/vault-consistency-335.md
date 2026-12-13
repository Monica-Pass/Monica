# Android 1.0.335 跨库与同步回归

本轮在 MuMu Android 15（API 35，x86_64）独立用户中运行 Debug 仪器测试，使用合成数据、实际 Room、KDBX 文件和模拟 HTTP 服务。每版通过 23 个 JVM 测试类的 230 项测试和 19 个设备测试类的 246 项测试。按类名和方法名去重，未将复测计入总数。

## 关键路径

- 移动计划的单元测试覆盖笔记、验证器、银行卡和证件。未完成目标保存时不会调用来源删除回调。跨库设备测试还覆盖锁库、外部修订改变、第二个附件损坏、取消和未知字段保留。没有执行真实 Bitwarden 云端删除。
- 笔记复制调用列表和混合批量共用的 ViewModel 方法，返回目标 ID 后立即查库，核对正文、Markdown、标签、收藏、文本字段和隐藏字段。
- 迟到回执的单元测试核对新编辑、移动和删除。SSH 设备测试让模拟服务器收到 POST 后断开连接，编辑本地记录并重建同步服务。原行恢复绑定且保留编辑，只收到一次 POST。两个远端 ID 对应同一密文时不导入副本，恢复至一个候选后绑定原行。
- 无法唯一确认的创建保持待确认，不推断远端写入失败。若服务端始终没有返回可确认的密文，条目可能持续待同步。SSH 以外的每种类型未逐一模拟丢回执。
- 旧账号 RSA 资料、签名状态不一致、主密码和 KDF 修改、重认证及丢回执恢复分别由元数据、协议、仓库及界面测试覆盖。创建前检查可隔离异常文件夹和 Send，仍拒绝身份不明的条目。未用官方客户端联调，未进行大库耗时基准测试。
- MDBX 覆盖 WebDAV 下载断线重试、慢传、截断、取消、条件写入、上传回执未知不重发、限流退避和自动同步调度。未使用真实坚果云重跑，本次不涉及存储格式迁移。

## 初次失败与复测

普通版早期 SSH 测试清理因测试库的待确认行触发外键约束，已按依赖顺序清理夹具并复测。模拟器原 454×454 窗口下，密码历史和 JSON 界面共三项操作无法完成。改为 1080×2200 后保留原断言，相关套件全部通过。普通版账号管理仓库与界面测试在最后补充 SSH 歧义处理前已通过。未做正式签名 Release 覆盖升级或小屏适配验收。

## 本版最终安装包 SHA-256

- 应用 `0d67b5e4ad51974580f30506ded5e75ea90035b4a62fab73164f9e16a438660e`
- 仪器测试 `3ed1a5ad75e6fecc1752c9a606b19c1561beba3db6321a30145c11a6e88cc651`

## 设备测试分布

- `BitwardenAttachmentTransferTest` 5 项
- `BitwardenAccountManagementRepositoryInstrumentedTest` 14 项
- `BitwardenAccountManagementUiInstrumentedTest` 12 项
- `BitwardenAuthenticatedRepositoryInstrumentedTest` 10 项
- `BitwardenCipherDocumentInstrumentedTest` 38 项
- `BitwardenOrganizationSyncTest` 3 项
- `BitwardenPasswordHistoryStoreInstrumentedTest` 22 项
- `BitwardenSshNativeSyncInstrumentedTest` 5 项
- `BitwardenTransportAuthInstrumentedTest` 13 项
- `BitwardenJsonTransferInstrumentedTest` 17 项
- `BankBranchSyncInstrumentedTest` 3 项
- `DatabaseTransferInstrumentedTest` 18 项
- `LocalBitwardenMoveIssue189Test` 8 项
- `BitwardenFolderTransferInstrumentedTest` 3 项
- `CrossVaultPortabilityTest` 45 项
- `DatabaseManagerTransferTest` 14 项
- `MdbxAutoSyncSchedulingTest` 1 项
- `MdbxWebDavTransferTimingTest` 10 项
- `Pr201TransferSafetyTest` 5 项
