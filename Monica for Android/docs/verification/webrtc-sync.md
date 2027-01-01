# Android WebRTC 同步复测

用户配置见[使用与部署指南](../webrtc-sync.md)。以下用例只使用合成数据和隔离包。

## 传输层

在 Android 工程目录使用 Rust stable。普通版从仓库根进入 Monica for Android 子目录，F-Droid 直接在仓库根目录执行。

~~~sh
cargo fmt --manifest-path rust-lan-sync/Cargo.toml --check
cargo clippy --locked --manifest-path rust-lan-sync/Cargo.toml --all-targets --all-features -- -D warnings
cargo test --locked --manifest-path rust-lan-sync/Cargo.toml
~~~

常规测试使用真实的 WebRTC DataChannel，检查双端确认、手动交换返回码、分片传输、同一通道内的空闲轮次和后续变更、取消、重连、过期和被改动的邀请。仅中继用例在回环接口启动需要认证的临时 TURN 服务，验证取得中继地址、强制中继传输以及换中继地址后用原配对重连。

另有一项需要启动信令服务的测试，默认标记为 ignored。使用 Python 3.11 或更新版本，在虚拟环境里安装[服务目录](https://github.com/Monica-Pass/Monica/tree/main/tools/rtc-signaling)的 Dockerfile 所指定的 websockets 版本。将 SIGNAL 设为该目录的绝对路径，在要验证的 Android 工程目录执行：

~~~sh
python -B -m unittest discover -s "$SIGNAL" -p test_server.py
python -B "$SIGNAL/test_peers.py" "$PWD/rust-lan-sync"
~~~

脚本临时占用本机 18764、18765 端口，使用随机凭据启动 WebDAV 夹具和 WebSocket 信令服务。检查双向各 195000 字节、重连不重复传输、WebDAV 条件删除以及信令邮箱读后清空。仅测试入口允许回环 HTTP 和 WS，生产入口要求 HTTPS 和 WSS。该测试不验证公网证书、代理或 NAT 穿透。

## 传输优化的对照方法

在同一环境使用相同的双端夹具，分别运行优化前后的原生库。只在测试副本里记录计数和时间，不记录连接码、密钥、SDP 或库内容。

- **信令清理**：让回环 WebDAV 夹具并发处理请求，在确认 DELETE 的 If-Match 匹配后延迟 800 毫秒再删除并响应。记录第一次收到 DELETE 到双方都进入 `rtc_verify` 的时间；确认无须等删除完成即可核对数字，同时在任务结束后检查信令目录为空。这个区间不包括 ICE 和等待用户输入的时间。
- **分片与回执**：双方进入 `rtc_verify` 后清零计数，在双方对第一轮真实内容提交本地回执后取样。统计两端调用 DataChannel 发送的次数，分别对比 WebDAV 和 WebSocket。每端仍须逐字节验证收到的 195000 字节，并检查无变化重连。消息数不是 IP 包数，也不能换算为传输耗时。
- **新旧互通**：两端分别加载旧版与新版 JNI，交换大于 1 MiB、长度不同且非整分片的合成文件，开启续传能力。双向逐字节比较后再确认回执，核对两个会话都正常完成、释放。另用 Rust 续传测试覆盖部分前缀、整文件前缀、篡改及取消。

## Android 设备

两版分别构建隔离的主包和测试包，确认主包内 JNI 与本轮剥离符号后的产物相同。在 takagi.ru.monica.lansync 包下运行以下 instrumentation 用例：

- NearbySyncNavigationTest.webRtcSettingsPairingCancellationAndLock：从数据库与备份进入设置，切换三种模式，测试本机 ICE、保存并生成邀请，取消或锁定后检查邀请消失，返回原页面。
- NearbyAutomaticSyncTest.webRtcPairsThenSyncsWithoutReplacingLanTrust：两套隔离的数据库和同步协调器交换连接码。只确认一端时接收库必须为空；双方确认后传第一条记录，保留原局域网信任。重连传第二条，保持连接自动传第三条，再退到后台检查连接和配置已收起。

升级验证需要用引入 WebRTC 之前的同步代码生成旧版 R8 Release，创建合成记录、加密备份和局域网配对。同包名、同签名覆盖安装新版 R8 Release，检查旧密码与记录、原局域网配对、默认关闭 WebRTC、错误备份密码拒绝、正确恢复、新记录写入与新进程重开。模拟器中的两个端点不能替代两台真机互扫、跨运营商网络和公网 TURN 测试。
