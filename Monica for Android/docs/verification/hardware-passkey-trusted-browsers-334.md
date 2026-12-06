# 物理密钥：信任浏览器与请求失败提示（1.0.334）

> 本文为 PR #200 贡献者提交时的实现与验证记录；其中真机结论来自贡献者，本轮未独立复现。合并前新增的签名与撤销校验、物理密钥专属授权范围、页面设计、防截图设置和 MuMu 回归见 [维护者复核报告](hardware-key-pr200-334.md)。以下正文保留原始记录，不代表当前实现的全部行为。

## 改动范围

- `UsbTransport.open()`：先 `claimInterface(force = true)` 再读取 HID 报告描述符。Android 的 usbhid 会接管设备上的 HID 接口，接口被内核驱动占用时用户态控制传输被拒；原顺序会把可用密钥判为“没有 FIDO 接口”，表现为授权后立即失败且页面没有设备信息。
- `TrustedBrowsers` / `TrustedBrowsersActivity`：在 `assets/passkey_privileged_apps.json` 之外允许用户勾选本机已安装的浏览器。签名指纹与版本由 `PackageManager` 读取并记录，签名变化后该信任失效，可在条目上重新记录；内置白名单条目显示为固定信任。
- `PasskeyBrowserOrigin`：把内置白名单与用户信任列表合并后交给 `CallingAppInfo.getOrigin()`。
- `HardwareRequestFailure`：请求在接触密钥前被拒时区分“请求缺失/歧义”“浏览器未受信任”“来源与凭证域不匹配”“应用未与网站关联”“不支持的选项”，并各自给出提示；`connect()` 不再清除请求校验失败的提示。
- `Setting.TRUSTED_BROWSERS`：设置页与物理密钥页共用同一设置定义，设置搜索可定位。
- 字符串：新增 14 个 key，补齐 `values` 与 19 个本地化目录。

## 验证

- `./gradlew :app:assembleDebug`：通过。
- `./gradlew :app:testDebugUnitTest --tests "takagi.ru.monica.localization.*"`：35 项中 5 项失败。在未修改的 `main` 上为同样的 5 项失败（`no_passwords_description`、`app_report_*` 等既有资源缺失），本改动没有新增失败。
- 真机（Android 14+，Chrome）：物理密钥页能读出 GetInfo，AAGUID、协议、固件、PIN 状态、可发现凭据与内置 UV 显示正确；注册/登录流程能进入 PIN 校验。
- 基于 Firefox 的第三方浏览器：不在内置白名单，提示进入“信任的浏览器”勾选后可继续。
- 未验证：其它浏览器与 OEM 设备、NFC 密钥、Release/R8 构建、非中英语言的翻译质量人工校对。

## 边界

- 用户信任列表只接受本机已安装应用，指纹由系统读取，不提供手工输入；信任绑定签名，版本变化仅作展示与记录。
- 不改变软件通行密钥、加密与存储策略，也不改变内置白名单。
