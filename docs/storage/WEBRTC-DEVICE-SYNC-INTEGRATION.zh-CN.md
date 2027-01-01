# Monica WebRTC 设备同步接入指南 · KMP 与浏览器扩展

**目标：** KMP 和浏览器扩展都能与 Android 互为发起端和响应端，首次配对后立即同步用户选定的库，断开后凭已保存的信任重连。第一轮联调只需两台能直连的设备、隔离测试库和一条合成登录记录，无需搭建服务器。

本文以 [Android 普通版 202cdeaea1](https://github.com/Monica-Pass/Monica/commit/202cdeaea16dfae9cf03e1a69a4afd40b235923d) 和 [F-Droid e0e1d8c04b](https://github.com/Monica-Pass/Monica-Fdroid/commit/e0e1d8c04b03227f32e5f622198021a5a12e7978) 为基线。下文的协议和调用顺序来自 Android 实现；第 1 节是给接收团队的改造建议，第 6 节是待执行的跨端验收。**尚未验证 KMP 或扩展与 Android 互通。**

- [Android 操作与部署指南](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/docs/webrtc-sync.md) · [原生库与设备复测](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/docs/verification/webrtc-sync.md) · [信令示例服务](https://github.com/Monica-Pass/Monica/tree/202cdeaea16dfae9cf03e1a69a4afd40b235923d/tools/rtc-signaling)
- [Rust 完整源码](https://github.com/Monica-Pass/Monica/tree/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync) · [双端调用样例](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/rtc/tests.rs) · [Android 协调器](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DeviceSyncCoordinator.kt) · [真实库适配](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DevicePasswordSyncProvider.kt)

## 1. 两个团队分别从哪里开始

优先复用同一份 `monica-lan-sync` Rust crate。它已经处理信令、WebRTC、Noise、文件收发、增量和副本合并；客户端负责用户授权、会话生命周期、密钥保管和真实库读写。固定上游提交，记录许可证、锁文件、必要补丁及构建来源。只接入浏览器 `RTCPeerConnection`、云备份或 MDBX 读写都不能完成设备同步。

### KMP

以下路径相对 `Monica-KMP`；下文用 `源集:包内路径` 简写 `composeApp/src/<源集>/kotlin/com/monicapass/kmp/<包内路径>`。

1. 在 `commonMain:sync/SyncContracts.kt` 的 `SyncTargetKind`、`SyncTarget` 增加 WebRTC 设备目标，提供 `SyncExecutor`，接入 `DefaultSyncCoordinator` 和 `DefaultSyncStatusStore`。先核对生产注入点，已有契约不代表已挂载。按本地来源库和对端区分 `SyncKey`，同库写入串行。`SyncMode.FOREGROUND/BACKGROUND/SILENT` 是调度方式，不能映射成收发方向。
2. 在共享层实现第 3 节的会话状态机；在 `nativeJvmMain` 或目标平台实现窄接口。Rust 产物为 `rlib`，需用 JNI/FFI 包装 [request_json](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/lib.rs)，不能直接加载为动态库。可参考 `mdbxNative/build-android.py`、`build-native.py` 的目标架构与打包方式；它们本身不提供 RTC。每个目标都要检查实际加载能力，原生调用离开 UI 线程。
3. 将 `commonMain:domain/VaultRepository.kt`、`nativeJvmMain:providers/NativeMdbxWorkspaceSession.kt` 对应的真实来源接到第 4 节。`Mdbx2RemoteSyncCoordinator` 处理云端同步，不能用它上传的文件代替设备变更包。复用 WebDAV 时只借用当前有效连接。补充 `DefaultSyncCoordinatorTest`、`VaultSessionRevocationTest`，覆盖取消、切库和迟到结果。

### 浏览器扩展

以下路径相对独立仓库 `Monica-for-Extension`。首版建议沿用 Native Messaging 本机助手，浏览器负责可信交互，助手运行 Rust。现有 WASM 不包含整套网络和文件运行时；网页的 WebSocket API 也不能直接设置本方案的 Bearer 请求头。

1. 升级 `native/mdbx2-host/vendor/monica-lan-sync`。保留扩展已有的 `json::from_str/from_slice` 公开封装和精确整数解析，Android 的 `exact_json` 是私有模块。核对 `LAN-PROVENANCE.json`、许可证、依赖锁和各平台打包脚本，回归原有 LAN。
2. 在助手 `src/runtime.rs` 的 `host.hello` 和扩展 `src/nearby/native-transport.ts` 增加能力协商。**建议新增** `nearbyWebRtcVersion: 1`，目前的 `nearbyTransportVersion: 2` 只说明原有传输能力。缺少助手或版本过旧时提示安装或升级，保留可用的 LAN 功能。
3. 在助手 `src/nearby.rs` 为 `nearby.call` 单独放行 `rtc_validate`、`rtc_test_ice`、`rtc_start`、`rtc_answer`、`rtc_confirm`、`rtc_next`，复用进度、回执、取消和释放。以受控参数构造请求，助手管理目录和数字句柄，浏览器只拿会话令牌。逐阶段过滤进度，向可信管理页提供必要的码和状态；在助手内保留本轮合并所需的 `peer` 和内容密钥。禁止透传原始 FFI、文件路径或密钥给网页、内容脚本。
4. 沿 `src/background/nearby-owner.ts` 的可信管理页租约接入 `src/nearby/manager-contract.ts`、`manager-client.ts`、`local-coordinator.ts` 和 `src/components/NearbySyncSettings.vue`。现有限制为普通邀请 512、热点邀请 1100、`started.code` 64；为 `MRTC1` 单设有界入口，检查扫码、粘贴、消息、助手和返回值全链路，保留旧限制。RTC 码从 `progress` 读取。
5. 复用 `source-adapter.ts`、`native-journal.ts`、`passkey-consent.ts`；每次 `rtc_next` 轮换快照、接收目录和回执状态。六位核对与 Passkey 授权分开。管理页断连、租约失效、锁定或 worker 退出时取消活动任务，保留待处理记录；不要让临时 popup 独占会话。

## 2. 先打通本机调用

`monica_lan_sync::request_json(&str) -> String` 接收一个 JSON 对象，返回 `{"ok":true,"data":{"handle":17}}` 或 `{"ok":false,"error":"错误码"}`。下文只写请求和解包后的 `data`，这些 JSON **只在本机调用，不发给信令服务器**。传输任务与副本各有独立的 `handle`，不要混用。原生单次请求上限 8 MiB，传输任务最多同时 8 个；桥接层有更小限制时要分批。整数和未知 JSON 字段须无损往返，尤其不要用 JS `Number` 重写 64 位时钟。

区分三个版本：`MRTC1` 是连接码前缀，`protocol: 2` 是设备交换协议，`content_type: "vault"` 与 `vault_content_version: 2` 是内容契约。沿用 `vault_id: "monica-passwords-v1"`，它既不是 MDBX 文件格式版本，也不能用来选择本机数据库。

**每端先生成独立的空配对包。** 参照 [DevicePairingSnapshot](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DevicePairingSnapshot.kt)：安全随机生成 32 字节临时副本密钥，以无填充 Base64URL 编码；`replica_open(path, device_id, key)` 打开全新临时副本，`replica_export(handle, path)` 导出到出站目录下的 `changes.mdbxsync`，取返回的 `content_key`。最后 `replica_close(handle)` 并清理临时副本和临时密钥。此时不读取真实库，也不要把空文件当有效导出包。

首配发起端请求如下。`<...>` 是运行时替换项，路径由受信任的本机代码创建。响应端用自己的 ID、目录和空包，在顶层增加 `invitation`，值为收到的完整邀请。

~~~json
{
  "operation": "rtc_start",
  "protocol": 2,
  "rtc": {
    "mode": "manual", "endpoint": "", "username": "", "password": "",
    "stun": "", "turn": "", "turn_user": "", "turn_password": "",
    "relay_only": false, "poll": 5
  },
  "device": {
    "device_id": "kmp_demo_01", "name": "KMP Demo", "pair_id": "",
    "revision": "pairing-only-v1", "content_type": "vault", "vault_content_version": 2,
    "interval_seconds": 0, "settings_version": 0, "settings_writer": "", "sync_request": 0,
    "sync_mode": "bidirectional", "incremental_sync": 0, "resume_sync": 0
  },
  "vault_id": "monica-passwords-v1",
  "content_key": "<本端空包的 content_key>",
  "outgoing_directory": "<本端空包目录>",
  "incoming_directory": "<本轮独占的空目录>",
  "rtc_continuous": false
}
~~~

- 首配省略 `expected_device_id`、`trusted_key`，不要传空字符串代替省略。`device.revision` 必须为 `pairing-only-v1`。Android 另带的顶层 `name`、`revision` 供共用广播逻辑使用，不能替代 `device` 内的字段。
- `device_id` 要稳定且与 LAN 分开。Android 用 `UUID.nameUUIDFromBytes("rtc:$deviceId".toByteArray())`；其他端无需复制推导算法。非空 `device_id`、`pair_id`、`settings_writer` 匹配 `[A-Za-z0-9_-]{1,64}`；名称最多 64 个字符且无控制符，修订最多 128 字节。
- `interval_seconds` 为 0 或 60～86400。`settings_version`、`sync_request` 为非负有符号 64 位范围内的整数。共享频率按 `(settings_version, settings_writer)` 取较大者，先比版本再按字典序比写入者。详情见 [设备字段](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/peering.rs) 与 [设置合并](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DeviceSyncPreferences.kt)。

## 3. 从第一次扫码到第二次同步

`rtc_start` 返回 `{"handle":17}` 一类结果，各端使用**自己的**句柄。串行轮询 `{"operation":"progress","handle":17}`（例如每 500 ms），读取 `phase` 和可选的 `rtc_code`、`rtc_check`、`peer`。轮询可能重复或跳过中间状态，动作按「会话 + 轮次」去重，不能按句柄终身只执行一次。

| 阶段 | 客户端动作 |
| --- | --- |
| `rtc_connecting` / `rtc_answer` | 有 `rtc_code` 时显示二维码并支持复制。手动模式甲把 `MRTC1:P:…` 给乙；乙用 `rtc_start` 接收后把 `MRTC1:A:…` 给甲。甲在 `rtc_answer` 阶段对**原句柄**调用 `{"operation":"rtc_answer","handle":17,"code":"<完整返回码>"}`。辅助模式只交换一次邀请。 |
| `authenticating` → `rtc_verify` | 首次配对时显示 `rtc_check`，按六位字符串保留前导零。用户经可信渠道比对一致后，两端各自调用 `{"operation":"rtc_confirm","handle":17,"digits":"012345"}`，使用本次实际数字。不同就取消。不能自动确认或只确认一边。 |
| 第一次 `received`：空配对 | 检查 `peer.device_id` 不是自己、内容版本匹配、`peer.revision` 为 `pairing-only-v1`。将对端 ID、名称、`peer.pairing.pair_id`、`peer.pairing.trusted_key` 和 RTC 标记安全持久化，隔离 LAN 信任。保存成功才发本轮成功回执，空包不进真实库。 |
| `confirming` → `rtc_ready` | 等对方回执。`rtc_ready` 表示已建立信任，现在才准备所选库，完成 Passkey 提示并调用下方的 `rtc_next`。不要释放句柄。 |
| `checking` / `transferring` → 内容轮 `received` | 校验对端、库和会话。按 `peer.receive_content` 和本地方向决定是否执行第 4 节。即使本轮仅发送，也要完成回执。收到文件本身不代表已写库。 |
| `confirming` → `completed` 或 `rtc_idle` | 双方均完成该轮后再记成功修订。`rtc_idle` 是可继续的手动连接。只有 `completed`、`failed`、`cancelled` 是终态。 |

**回执：** 每轮 `received` 只调用一次 `{"operation":"acknowledge","handle":17,"success":true}`。持久化或合并失败时发 `success:false`，等待拒绝回执传完；锁定或撤销时立即取消。`confirming` 也可能出现在核对数字之后，不表示已落库。

**下一轮：** 从上面的完整请求重新构造，去掉 `invitation`，将 `operation` 改为 `rtc_next`，加上原 `handle` 和下列字段。下表是替换规则，不是只发差量的接口。

| 字段 | 内容轮取值 |
| --- | --- |
| `expected_device_id`、`device.pair_id`、`trusted_key` | 已持久化的对端 ID、配对 ID、信任密钥；`device.device_id` 仍是本机。原连接继续用已认证的密钥。 |
| `device.revision`、`content_key`、`outgoing_directory` | 本轮导出的修订、内容密钥和目录。仅接收时分别为 `receive-only-v1`、空字符串、JSON `null`。 |
| `incoming_directory` | 本轮新的独占空目录，不复用上轮接收目录。 |
| `device.sync_mode` | `bidirectional`、`send_only` 或 `receive_only`。两端同为仅发送或同为仅接收会报 `sync_direction_conflict`。 |
| `device.incremental_sync`、`device.resume_sync` | 初版可均为 0。具备真实导出和内容密钥才启用增量 1；可信设备且有独立、受控的绝对路径 `resume_root` 才启用续传 1。 |

**断线重连：** 改回 `rtc_start`，不带旧句柄，直接用上述可信设备和内容轮字段。手动模式双方先选定对端，发起端不传邀请，响应端传 `MRTC1:T:…`，再交换 `A` 返回码。WebDAV/WSS 双方都不传邀请，由 Rust 让设备 ID 字典序较小的一端发起。可信重连不重复六位确认；身份不符时停止，不能静默改信任。

**自动同步：** 只有手动模式双方在最初 `rtc_start` 就传 `rtc_continuous:true`，才会进入 `rtc_idle`。按频率继续 `rtc_next`，Android 最短 2 秒；无变化可直接回到空闲。辅助模式每次新建任务，Android 自动调度间隔至少 30 秒。非强制重连可传 `rtc_sent`（上次成功发送的本机修订）和 `rtc_previous`（上次成功接收的对端修订）；双方修订和设置匹配时可直接 `completed`，没有 `received` 或 `peer`，此时只更新在线状态。切库、方向变化或强制同步时应禁用此优化。

**结束：** 取消时调用 `cancel(handle)`，轮询到终态后 `release(handle)`，再回收本任务临时文件。正常完成也需释放。锁定、后台、切库、移除设备或请求被替换时撤销会话，立即隐藏码；每次异步返回、写库和确认前复查当前会话与授权。见 [RTC 控制入口](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/rtc.rs) 和 [同连接多轮交换](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/transport/rtc_session.rs)。

## 4. 内容轮：怎样把一条记录真正写进库

传输层只负责送达。每个来源库维护独立、持久的加密副本和本地 ID 映射，按真实库修订做并发保护。副本密钥用于本机副本，`trusted_key` 用于设备信任，`content_key` 用于本次导出；不要相互代用，也不要把主密码填进 `vault_password`。解密失败时保留原材料并停止，不自动重建空副本。

**发送端**

1. 用 `replica_open` 打开所选来源的副本，重开时使用同一写入者 ID 和副本密钥。`replica_scan_begin(scopes)` 声明本次完整扫描的范围，`replica_scan_batch(entries)` 分批提交，最后 `replica_scan_end(protected_rows)`。把未进入扫描批次的不可读记录按 `local_id` 和已知的 `global_id` 放进 `protected_rows`。整个范围未加载或扫描中断时不要按空库结束扫描，否则缺行可能被视为删除。
2. `replica_export` 传副本句柄、`path` 指向 `changes.mdbxsync`、`skip_nonzero_passkeys:true` 和 `applied_only:true`。取返回的 `revision`、`content_key`、`asset_ids`。Android 在 `pending:true` 时给修订追加 `~pending`。按实际引用准备加密 `assets.monica`，不要直接传整库、备份压缩包或裸附件。
3. 在发送前处理 Passkey 限制与授权，硬件绑定私钥不可当作可导出材料。保留未知字段、保护标志、OTP 参数、历史、附件和关联。无法无损映射的类型明确标为暂不支持，不能把不可读字段改为空字符串后回传。

以下是隔离测试库的一个 `entries[]` 元素，字段按 Android [登录记录校验器](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DevicePasswordShape.kt) 填写。`local_id` 和 `guard` 是本机映射及并发保护值，实际接入要随真实记录生成；首次无全局 ID 可用空串，此后保留绑定。`password_plain` 只在受信任的进程内用于转换，不落明文日志。

~~~json
{
  "local_id": "local:1", "global_id": "", "scope": "local", "guard": "fixture-r1", "deleted": false,
  "data": {
    "entry_type": "login", "login_type": "PASSWORD", "title": "RTC fixture", "folder": "",
    "website": "https://example.invalid", "username": "fixture", "password_plain": "synthetic-only",
    "notes": "round-1", "app_package_name": "", "app_name": "", "authenticator_key": "",
    "ssh_key_data": "", "wifi_metadata": "", "email": "", "phone": "", "address_line": "",
    "city": "", "state": "", "zip_code": "", "country": "", "credit_card_number_plain": "",
    "credit_card_holder": "", "credit_card_expiry": "", "credit_card_cvv_plain": "", "sso_provider": "",
    "is_archived": false, "archived_at": null, "custom_fields": [], "extensions": {}
  }
}
~~~

**接收端**

1. 使用本轮接收目录下的 `changes.mdbxsync` 和 **对端** `peer.pairing.content_key`。重读本地实际状态，调用 `replica_merge_preview`。有删除时让用户选择是否接收；确认后重新扫描和预览。`review_revision` 改变就重新审阅，不能把旧决定套到新记录。
2. `replica_merge` 附最新 `review_revision` 和 `deletion_policy: "include"` 或 `"omit"`。这一步先合并副本。用 `replica_pending(dependency_order:true)` 分页取任务，按 `expected_guard` 校验本地记录，解析关联并写回真实持久层。若用户在此期间编辑，重新核对，不能用旧缓存覆盖。
3. 仅对写入成功的项目调用 `replica_applied_batch(items)`，每项包含 `record_id`、`clock`、`local_id`、`scope`、`guard` 和 `data`。缺依赖、附件或能力的项目保留待处理并报告，可用 `deferred` 跳过本轮已延迟的 ID。完成本轮处理并持久化状态后再发传输回执。回执不等于所有项目都已应用，更不代表两台设备能原子回滚。

对照：[副本 API](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/replica.rs) · [附件封装](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DeviceAssetTransfer.kt) · [其他记录类型](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DeviceVaultShape.kt) · [Passkey 提示](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/DevicePasskeySyncConsent.kt) · [MDBX 跨端存储契约](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md)。

## 5. 三种连接方式与网络配置

默认关闭，由用户主动开启。两端要同时联网、解锁、保持前台并允许当前网络。没有 Monica 账号要求、默认信令地址、预置 STUN/TURN 或离线代收。信令只传临时加密连接信息，资料走 WebRTC 数据通道；TURN 可转发加密流量，信令服务不能替代 TURN。

| `rtc.mode` | 首次邀请和返回 | 配置与约束 |
| --- | --- | --- |
| `manual` | `MRTC1:P:<expires>:<key>:<sealed-offer>` → `MRTC1:A:<sealed-answer>` | 无需服务。已配对时用 `MRTC1:T:<sealed-offer>` → `A`。二维码装不下时提供完整复制与粘贴，不能截断。 |
| `dav` | `MRTC1:P:<expires>:<key>`，返回由目录交换 | `endpoint` 为双方可读写的 HTTPS 目录，`username`、`password` 用于 Basic 认证。`poll` 为 3～60 秒，默认 5，表示等信令时的轮询间隔。复用备份连接时按需获取当前凭据，不另存副本。 |
| `ws` | 与 `dav` 一样只需一次邀请 | 示例 `wss://rtc.example.org/rtc`，`password` 放令牌，由 Rust 添加 `Authorization: Bearer …`，示例服务令牌为 32～256 位 URL 安全字符。 |

- 邀请和返回码均按完整 ASCII 文本处理，上限 32768 字节。初配 `expires` 为 Unix 秒，生成时有效期约 180 秒；密封内容也校验过期时间。检查设备时钟。邀请含临时秘密，不进日志、遥测、云剪贴板或设置备份。
- [rtc 配置](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/app/src/main/java/takagi/ru/monica/lansync/RtcSettings.kt) 只传第 2 节示例中的字段，未知字段会被拒绝。`enabled`、`wifi_only`、`use_backup` 留在平台层。辅助地址不能包含内嵌账号、查询参数或片段，WebDAV 不跟随重定向。先用 `rtc_validate` 携带 `rtc` 做本地校验。
- `stun`、`turn` 各为最多 4 个空白分隔的 UDP 地址，例如 `stun:stun.example.org:3478`、`turn:turn.example.org:3478?transport=udp`。TURN 需 `turn_user`、`turn_password`。`relay_only:true` 必须配置 TURN，不能静默回退直连。用移除信令凭据的手动配置调用 `rtc_test_ice`，轮询并释放返回的任务。通过只说明本机采集到了所需候选，不保证对端公网可达。
- [信令实现](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/rtc/signal.rs)：WebDAV 对 `monica-rtc-<slot>.bin` 做 PUT/GET，404 继续等；有强 ETag 时用 `If-Match` 条件删除。WSS 每连接一个文本请求，写 `{"slot":"<slot>","data":"<密文>"}` 回纯文本 `ok`；读时 `data:null`，回密文或空字符串。示例服务读后移除，最长等 20 秒，消息保留 180 秒。不要将本机调用或库文件发到此端点。
- 调试互通时对照 [通道创建](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/rtc.rs)、[分片](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/rtc/stream.rs) 与 [传输认证](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/rust-lan-sync/src/transport.rs)：有序、协商式 DataChannel，标签 `monica-v1`，ID 0，分片 12 KiB；Noise 套件 `Noise_NNpsk0_25519_ChaChaPoly_BLAKE2s`，prologue 为 `Monica WebRTC device sync v1`。信令封装、密钥派生和回执编码统一交给 Rust。

## 6. 联调与验收

每组都要互换发起端、响应端：**Android ↔ KMP、Android ↔ 扩展、KMP ↔ 扩展**。先让两个团队分别使用同一 Android 基线走通 A，再做两端交叉测试。记录客户端提交、Rust 来源、平台和浏览器、助手版本、网络类型、角色、阶段及去敏结果。Chrome、Edge、Firefox 分开记录。

| 批次 | 操作 | 通过标准 |
| --- | --- | --- |
| A · 手动最小闭环 | 一端只有第 4 节记录，另一端为空。先只确认一边，再确认另一边。重开接收库，把备注改为 `round-2`，断线后反向重连，再不修改重连一次。 | 单边确认时零写入；双确认后不必重新配对即可收到一条。重开仍存在，改动回到原记录，无重复，旧 LAN 配对可用。 |
| B · 辅助连接 | 分别用 HTTPS WebDAV 和 WSS 首配、可信重连、无变化重连；再测手动持续连接的空闲轮和新增记录。 | 首配只扫一次，辅助重连无需码，空闲不误报写入。检查错误令牌、过期邀请、服务不可用、TURN 仅中继和不同网络。 |
| C · 内容与恢复 | 测双向、单向及冲突方向，附件、OTP、保护字段、历史、关联、未知字段、Passkey、删除同意和拒绝、审阅中编辑、断点恢复。 | 重开真实库比对，缺失或不支持的内容可追踪，未应用项不转发，拒绝删除不丢数据。未覆盖的类型或续传能力明确列出。 |
| D · 中断与旧版 | 错码、撤销设备、锁定、切后台、切库、写入失败、进程中断、助手缺失或过旧、管理页断开。 | 敏感内容及时隐藏，迟到结果不能写库或恢复信任。失败不报成功，保留原库和恢复材料，重试不重复创建。 |

常见定位：`invalid_invitation` / `pairing_expired` 先查截断、模式与时钟；`not_ready` 查当前句柄、阶段、配对 ID 和输入；`already_acknowledged` 查重复处理；`session_busy` 查是否过早释放；`local_merge_failed` / `peer_merge_failed` 分别查本端或对端的写入和回执。诊断只记录阶段、固定错误码和数量。

**基线证据边界：** Android 普通版与 F-Droid 已在模拟器用隔离数据库做过配对、重连和锁定等回归；Rust 双端测试覆盖手动、WebDAV、WebSocket 和本地临时 TURN。可从 Android 工程目录执行 `cargo test --locked --manifest-path rust-lan-sync/Cargo.toml`。辅助信令另按[复测指南](https://github.com/Monica-Pass/Monica/blob/202cdeaea16dfae9cf03e1a69a4afd40b235923d/Monica%20for%20Android/docs/verification/webrtc-sync.md)运行 `test_peers.py`，常规测试会跳过这项。以上不能代替三端实测、两台真机互扫或公网运营商、TLS 和实际 TURN 部署验收。
