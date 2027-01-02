# Android WebRTC 同步使用与部署指南

普通版和 F-Droid 版都可以从 **设置 → 数据库与备份 → 同步 → WebRTC 同步** 进入。两台设备都要装有此功能。手机在同一 Wi-Fi 下也可以直接使用旁边的「附近设备同步」。两种方式分别配对，可同时保留。

## 选择连接方式

| 场景 | 两端选择 | 第一次配对 | 以后如何连接 |
| --- | --- | --- | --- |
| 换机、偶尔互传 | 手动交换连接码 | 交换邀请和返回码 | 连接断开后重新交换临时码 |
| 已有 NAS 或网盘 | WebDAV | 共用一个目录，扫描一次邀请 | 双方解锁时通过目录交换加密连接信息 |
| 有域名和一台服务器 | 自建 WebSocket | 共用服务地址和令牌，扫描一次邀请 | 双方解锁时通过服务重新建立连接 |

WebRTC 默认关闭。Monica 没有预设信令、STUN 或 TURN 地址，无需注册 Monica 账号。三种方式都使用 WebRTC 数据通道，库内容另由 Noise 端到端加密。WebDAV 和 WebSocket 只交换短时有效的加密连接信息。两台设备需要同时联网、解锁并保持 Monica 在前台。锁定、切到后台或取消会结束连接，离线时没有服务器代收库内容。

**跨网前先看网络条件。** 两端可以直接访问彼此时，STUN 和 TURN 都能留空。两端分别使用家庭 Wi-Fi 和移动数据时，建议先按下文配置自己选定的 STUN。若运营商或路由器限制直连，可以再配 TURN。仅部署 WebSocket 或 WebDAV 不能保证穿透 NAT。

## 两端先做的设置

1. 在每台设备的 WebRTC 页面点设置图标或「添加设备」下的任一操作，选择相同的连接方式。按后面的 A、B 或 C 节填写参数，首次点「保存并启用」。进入「已启用，待配对」后，可直接在「添加设备」中显示二维码、扫码或使用配对链接。允许移动数据时关闭「仅 Wi-Fi 同步」。
2. 在「同步数据库」中确认本机要使用的本地库或已可用的 MDBX 库。**首次配对确认后会立即尝试同步所选库。** 换机时可把旧机设为「仅发送」、新机设为「仅接收」。双向使用时，两端都选「双向」。
3. 数据库、方向、自动同步和频率沿用设备同步的共用设置。连接方式和服务地址按手机配置，应用到这台手机的全部 WebRTC 配对。关闭自动同步后仍可手动发起。两端均为仅发送或均为仅接收时，请先调整方向。
4. 初次配对时，当面或通过可信语音通话核对两边的六位数字。完全一致才在**两边**点确认。不同就取消，重新生成邀请。遇到通行密钥限制或删除确认，请先读提示再决定。

### A · 手动交换连接码

1. 手机甲在「添加设备」下点「显示配对二维码」。
2. 手机乙点「扫描配对二维码」，扫描甲的屏幕。乙会显示新的返回码。
3. 甲用同一页面的扫描按钮扫描乙的返回码。两端核对六位数字并确认。
4. 也可以点「复制」，让对方在「配对码」中粘贴完整内容并点连接。邀请和返回码各传一次。临时码约 3 分钟有效，包含敏感连接材料。两端保持前台，远程传递可借助第三台设备或分屏。切到后台导致连接取消时请重新生成。二维码过于密集时优先复制。
5. 双方开启自动同步时，保持连接即可同步后续修改。断线后，两端先选中对方的设备名，甲点「立即同步」，乙扫描甲的新码，甲再扫描乙的返回码。已配对设备使用保存的身份验证这次连接。

### B · WebDAV 辅助连接

1. 在 WebDAV 上新建一个仅供这组设备使用的目录，例如 `https://dav.example.org/remote.php/dav/files/alice/MonicaRTC/`。两端要能在同一目录内读写文件，使用有效的 HTTPS 证书。填写最终目录地址，避免重定向、查询参数和带账号密码的 URL。
2. 选择「WebDAV」→「WebDAV 连接 · HTTPS」，从全量备份、KeePass 或 MDBX 的已有连接中选择，或选择「手动设置」填写独立目录地址、用户名和应用专用密码。复用时使用服务器基础地址，不会采用备份子文件夹或数据库文件路径。两端必须访问同一目录，服务需支持 HTTP Basic 认证或允许相应操作。
3. 设置检查间隔（3～60 秒，默认 5 秒）。这是等待配对或连接信息时查询 WebDAV 的间隔。服务器有频率限制时可调大。保存后，甲显示配对码，乙扫码或粘贴，双方核对六位数字。
4. WebDAV 需要支持 PUT、GET，读取不存在的文件应返回 404。服务返回强 ETag 时，建立通道后客户端用带 If-Match 的 DELETE 清理自己上传的文件。服务缺少 ETag、意外断线或缺少删除权限时可能留下 `monica-rtc-*.bin` 密文。客户端会拒绝过期信息。可只对专用目录中匹配此前缀且已超过一天的文件设置清理规则。

### C · Docker 部署自己的 WebSocket 信令服务

准备一台运行 Docker Engine 和 Docker Compose v2 的 Linux 服务器、一个指向该服务器的域名以及 OpenSSL。下文用 `rtc.example.org` 举例。确认域名的 A 记录指向服务器公网地址，发布 AAAA 记录时也要保证 IPv6 可达。让 TCP 80 和 443 能到达这台服务器。已有反向代理占用这两个端口时见本节末尾。

从 [Monica 仓库的服务目录](https://github.com/Monica-Pass/Monica/tree/main/tools/rtc-signaling) 取得 `compose.yaml`、`Caddyfile`、`Dockerfile`、`.dockerignore` 和 `server.py`，保留在同一目录。也可以运行以下命令仅检出服务目录。

```sh
git clone --depth 1 --filter=blob:none --sparse https://github.com/Monica-Pass/Monica.git monica-rtc
cd monica-rtc
git sparse-checkout set tools/rtc-signaling
cd tools/rtc-signaling
```

首次部署时，先把下面的示例域名改成自己的域名。以下命令在当前目录新建权限受限的 `.env`，文件已存在时会停止，避免意外更换令牌。

```sh
(
  set -euC
  umask 077
  token=$(openssl rand -hex 32)
  printf 'RTC_DOMAIN=%s\nRTC_TOKEN=%s\n' 'rtc.example.org' "$token" > .env
)
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Caddy 自动申请和续期证书。确认 `signal` 和 `caddy` 都在运行。用下面的命令检查域名、证书、路径和认证，正常应返回 `401`，因为这次检查故意省略了令牌。证书签发期间可稍等再试。

```sh
curl -sS -o /dev/null -w '%{http_code}\n' https://rtc.example.org/rtc
docker compose logs --tail=30 caddy signal
```

在「连接方式」页面点「粘贴自部署配置」，可一次填入多行配置。每行一个 `KEY=value`，必填 `RTC_ENDPOINT`（完整的 `wss://` 地址）和 `RTC_TOKEN`。上述部署也可以用 `RTC_DOMAIN` 生成默认的 `/rtc` 地址。可选 `STUN`、`TURN`、`TURN_USER`、`TURN_PASSWORD`（也可写 `TURN_PASS`）。导入会替换本次编辑的服务器和中继参数。核对地址后再保存。配对和连接状态以首页显示为准，ICE 测试仅检查本机网络候选地址。

也可以在两台手机上选择「自建 WebSocket」，地址填 `wss://rtc.example.org/rtc`，在受保护的编辑器中打开 `.env`，将 `RTC_TOKEN=` 右侧的值填到「访问令牌」。只填值，应用会加上 Bearer 前缀。保存后甲显示邀请，乙扫码或粘贴，两端核对六位数字并确认。添加第三台设备时，依次配对需要直接同步的设备组合。

- 示例服务要求 32～256 位令牌，字符范围为英文字母、数字、下划线和短横线。使用其他兼容服务时可依其要求留空。更换令牌后运行 `docker compose up -d --force-recreate signal`，并在各台手机更新令牌。
- 服务将加密消息暂存在内存，读取后移除，最长约 180 秒。重启后重新发起连接。服务端能看到请求来源、时间和流量。反向代理请避免记录认证头。
- 已有 HTTPS 反向代理时，可只启动 `signal`。在 Compose 的 `signal` 服务下增加 `ports: ["127.0.0.1:8765:8765"]`，用 `docker compose up -d --build signal` 启动。让同一主机上的代理将 `/rtc` 转发至 `http://127.0.0.1:8765/rtc`，保留 Authorization 和 WebSocket Upgrade 头，读取超时设为至少 40 秒。
- 更新前保留 `.env`，在仓库内执行 `git pull --ff-only` 后重新构建服务。停止服务使用 `docker compose down`，保留证书卷。

## 可选的 STUN 和 TURN

STUN 帮助设备发现自己的公网映射地址。TURN 在双方无法直连时转发加密流量，可能产生带宽费用。可以使用自己信任的服务提供商，也可以在有公网 IPv4 的 Linux 主机上部署 coturn。信令和中继可在同一主机上运行。

| 手机中的字段 | 填写示例或行为 |
| --- | --- |
| STUN | `stun:turn.example.org:3478`，留空即关闭 |
| TURN | `turn:turn.example.org:3478?transport=udp`，留空即只尝试直连 |
| TURN 用户名和密码 | 使用 TURN 服务发给你的凭据，与信令令牌分开 |
| 仅通过 TURN 中继 | 关闭时允许直连和中继，开启时仅收集中继候选，适合验证 TURN 是否可用 |

每栏最多 4 个地址，用空格隔开。当前支持 UDP，地址使用单个冒号，省略双斜杠。使用公共 STUN 时由你自行填写服务商地址。服务器可见设备的网络地址。

保存前可以点「测试连接」。地址都留空时只检查本机能否取得 ICE 候选地址；填写 STUN 或 TURN 后，会分别检查能否取得映射地址或中继地址。开启仅中继时跳过 STUN。测试不会访问 WebDAV、WebSocket 或密码库。成功表示取得了相应类型的候选地址，不保证每个地址可用，也不保证两台设备能跨网连接。

以 Debian 或 Ubuntu 的专用主机为例，安装 `coturn`，用 `openssl rand -hex 24` 生成一个独立密码。在 `/etc/turnserver.conf` 填入以下内容，替换域名和密码。已有 coturn 时先核对现有配置，保留其他用户和服务。

```ini
listening-port=3478
fingerprint
lt-cred-mech
realm=turn.example.org
user=monica:REPLACE_WITH_RANDOM_PASSWORD
min-port=49160
max-port=49260
no-cli
no-tcp
no-tls
no-dtls
no-multicast-peers
deny-peer-ip=10.0.0.0-10.255.255.255
deny-peer-ip=172.16.0.0-172.31.255.255
deny-peer-ip=192.168.0.0-192.168.255.255
deny-peer-ip=169.254.0.0-169.254.255.255
deny-peer-ip=fc00::-fdff:ffff:ffff:ffff:ffff:ffff:ffff:ffff
deny-peer-ip=fe80::-febf:ffff:ffff:ffff:ffff:ffff:ffff:ffff
```

让配置文件仅对管理员和 coturn 服务账户可读。在云防火墙和主机防火墙放行 UDP 3478、49160～49260。服务器经一对一 NAT 接入时，还需配置 `external-ip=公网地址/内网地址` 并保持端口映射一致。执行 `sudo systemctl enable --now coturn` 和 `sudo systemctl restart coturn`，用 `sudo systemctl status coturn` 检查。两端都填写 TURN 信息并打开「仅通过 TURN 中继」，试传一条测试记录，成功后可按需关闭强制中继。

## 怎样确认同步成功

先创建一个不含真实密码的测试条目，查看两端已配对设备的最近成功时间，再在接收端打开条目核对。配对成功后若仍显示首次同步未完成，先检查数据库、同步方向、附件可读性和待确认的通行密钥或删除提示。通行密钥的可迁移范围遵循原有设备限制。

- **二维码无效或过期**。检查两边的系统时间和连接方式。首次配对用「添加设备」中的操作，重连选设备名。邀请与返回码用途不同，过期后从发起端重新开始。
- **WebDAV 连接失败**。检查 HTTPS 证书链、目录权限和应用专用密码。原连接删除或解绑后，请重新选择连接。两端要能访问同一文件路径。独立目录先在服务端创建。频繁限流时调大检查间隔。
- **WebSocket 连不上**。确认域名、`/rtc` 路径、令牌和反向代理配置。客户端要求受信任的证书，私有自签证书可能无法使用。
- **能扫码但一直等待**。检查对方是否仍在前台解锁，以及「仅 Wi-Fi 同步」是否与当前网络匹配。两边都关闭自动同步时，在双方分别选中对方并点「立即同步」。跨网时检查 STUN，再用强制中继排查 TURN。仅支持 TCP 的网络可能无法建立通道。
- **停用或移除设备**。点「取消」结束当前连接。要停止后续连接，在 WebRTC 的设置中关闭顶部开关并保存。要撤销信任，在已配对设备中移除对方。局域网的配对需要在「附近设备同步」中单独管理。
