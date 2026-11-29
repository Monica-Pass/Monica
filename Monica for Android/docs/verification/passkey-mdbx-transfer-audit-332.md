# Passkey 移入 MDBX 核查（1.0.332）

2026-11-29。普通 Android code12 与 canonical F-Droid code39 当前工作区核查，未修改生产代码、数据库格式、MDBX 引擎或 KMP。此为问题确认报告，不是修复验收；未提交、推送、发布或交付 APK。

## 后续更正

独立 Passkey 页面是第三条调用路径，并非本报告调用的旧批量仓库接口；原合成 seed 的 signCount=7 会被页面的 COUNTER_HISTORY 策略拦截，不能据此声称它已通过完整页面迁移。修复及新的可移植 seed 验证另见 `passkey-mdbx-transfer-fix-332.md`。以下保留修复前诊断结果。

## 结论

331 截图中的错误在当前 332 仍可复现。数据库管理页面与密码聚合列表的混合批量移动入口没有使用相同的迁移实现，因此从一个入口成功移动不能证明另一个入口已修复。

| 场景 | 当前 332 实测结果（两版一致） |
| --- | --- |
| 数据库管理：本地独立 Passkey → MDBX，复制和移动 | 均完成 0 项，返回截图相同的英文技术原因；源记录、源修订及可签名私钥保留，目标无新增对象 |
| 密码聚合页混合批量移动的仓库方法（直接调用，非页面验收）：相同本地 Passkey → MDBX 子目录 | 能移动，目标库和目录正确，原生重开后密钥可签名；但六项元数据未写入 MDBX，完整性检查失败 |
| 数据库管理：完整原生 Passkey 的 MDBX → MDBX 移动 | 本次合成案例通过，源对象移除，目标保留密钥、计数、备份标记、完整元数据、未知扩展及超出双精度范围的大整数 |

用户截图没有给出源库和完整操作步骤；本轮证明的是本地独立 Passkey 存在相同错误路径，不能据此认定用户当时必定采用这一来源。没有重装运行 331 APK；331 使用标签源码比对。

## 原因与定位

`app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt` 中 `managerTransferPortable` 从导出快照只匹配密码记录和安全项目，没有匹配独立 Passkey；两者都没有时直接返回：

> This type cannot be converted losslessly. Use a destination with the same database format.

`DatabaseManagerRepository` 的本地浏览却会展示 `passkey:<id>` 并允许选择跨库操作。`DatabaseManagerScreen` 将含 lossless / format 的原因映射成截图中的格式提示。标签 `V1.0.331`（`e99e6ad74233cf08da8f6bb4fdfcb3b313aeb616`）存在相同检查。本次合成数据是可导出的 EC 私钥，拒绝并非由密钥不可导出导致；这是 Android 迁移入口的支持缺口，不能归结为 MDBX 不能存 Passkey。

另一个入口由 `PasswordBatchMoveMixedSupport` → `PasskeyBatchMoveExecutor` → `PasskeyViewModel.updateMdbxDatabaseForPasskeys` → `PasskeyRepository.updateMdbxDatabaseForPasskeys` 写入。它仍调用 `Mdbx2Repository.upsertPasskeys` 的旧 `passkeyMutation`，没有复用 `MdbxPasskeyPayload.known` 的完整字段集合。

实际 MDBX payload 缺少 `use_count`、`created_at`、`last_used_at`、`icon_url`、`is_discoverable`、`is_user_verification_required`。本轮设置非默认值，再调用真实 `loadNativePasskey`，确认使用次数、最后使用时间、可发现标记及用户验证标记均未保留；其中原生解析会为后两项使用 true 默认值。创建时间暂时可能从本机投影回填，不能据此认为原生文件已经保存它。私钥、凭据身份、签名计数及备份标记在本次案例中保持正确，真实 Android 签名及原公钥验签通过。这不等同于所有站点 WebAuthn 登录验收。

## 验证与失败保留

复用已有 MuMu 实例 0 / API35 / x86_64，以专用 Android 用户运行合成 EC 密钥及真实 Rust MDBX 文件。仅通过 ADB/instrumentation，无子代理、无桌面鼠标操作、无真实用户库或真实账号。测试调用 UI 对应仓库路径，没有宣称真实点击整个迁移页面。

沿用上一轮已验证主 APK，构建任务通过临时 Gradle init 将本轮诊断加入 androidTest source set；没有改仓库 Gradle 或主源码。安装后以设备 APK SHA256 对照文件。新增测试仅存本地明确标识的诊断目录，不作为已经修好的绿色回归提交。

| 最终诊断 | 普通版 | F-Droid |
| --- | --- | --- |
| 测试包构建 | 44.88 s，成功 | 39.05 s，成功 |
| 设备方法 | 3 项：2 通过、1 失败 | 3 项：2 通过、1 失败 |
| instrumentation 时间 | 2.836 s | 2.412 s |
| 失败原因 | 专用入口缺少上述六项元数据 | 同左 |

其中数据库管理方法的通过表示成功复现“拒绝并保留源”，不表示缺口已修复。另一通过方法先为源库建立完整原生字段，再执行真实 MDBX → MDBX 移动，用于区分“写入源库时已经遗漏”和“原生跨库搬运丢失”；它不是对专用入口缺失字段的绕过验收。

初次临时 source set 使用 java 目录导致诊断类未编入，设备 ClassNotFound 保留；改为 Kotlin source set 后，两版第一轮各 1/3，两个方法首先在缺少 use_count 处失败。最终诊断保留严格元数据失败断言，将签名检查前置，并独立准备完整 MDBX 原生源；不是删除失败断言使结果变绿。所有前序失败、诊断修订和日志保留。日志仅记录字段名、状态及断言，不输出私钥或完整凭据 payload。

本轮开始记录的两版各 5 个生产文件哈希均未改变。另核对旧写入器及原生传输实现，两版 7 个相关文件文本一致，其中 1 个仅换行不同。原有未提交变更均保留。仅核查及文档变更，无新的 JVM 全量测试或 R8 Release 构建；未覆盖全部 Passkey 类型、硬件不可导出私钥、绑定记录、故障注入、真实站点及用户 OEM 环境。

## 后续修复边界

先补齐迁移写入的完整字段和目标原生重读校验，再为数据库管理入口接入独立 Passkey 的复制 / 移动。不可直接移除无损保护或把硬件私钥别名当成可携带私钥；密钥不可导出、引用不能迁移或目标验证失败时保留源。目标完整落盘并验证后才能删除源，跨库不承诺原子事务。

继续遵守 MDBX 向前兼容约束：未知扩展、未知字段和大整数保持原值，不能由 Room 投影重建原生对象丢失信息；同格式原生迁移保留相应身份 / 修订 / 关系校验。修复应复用客户端现有完整原生 Passkey 编码，不要求为这两个已确认缺口修改 MDBX 文件格式或 Rust 引擎。

## 证据与清理

机器可读摘要及包哈希见同名 JSON。原始日志、临时诊断源码及 331 比较记录在本地任务 `20261129-passkey-mdbx-transfer-audit`；用户截图保留原位置，不入库。

已恢复原 Android 用户 0，并仅移除本任务用户 14。首次紧接切换移除失败，确认当前用户后重试成功；原 0/10/11/12/16、配置、数据盘均保留，MuMu 继续运行。主 APK 只引用上一任务，不复制；两版诊断测试 APK 仅保留当前各一份于 D 盘，旧测试包使用同一输出槽覆盖，前序哈希与失败日志保留。没有新建仓库副本或清空缓存，没有额外已核实无用 APK / mapping 待回收。近期构建目录和恢复证据按保护规则保留，最终磁盘记录见本地 storage.json。
