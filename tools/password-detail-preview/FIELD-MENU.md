# 密码 / TOTP 触点操作菜单

独立原生预览：从选择器进入「密码 / TOTP · 触点菜单」，或启动：

```sh
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity --es mode field-menu
```

可选参数：`scenario=multi`、`dark`、`fontScale`、`rtl`、`reduceMotion`、`haptics`。都使用合成条目。默认的原版密码动效入口 `mode=original-detail-motion` 保持可用，独立码图入口 `mode=code-sheet` 保持可用。

点账号/密码行、验证码卡片或其更多按钮，共用同一个 M3 Expressive 弹出菜单。操作放在同一个表面上，组间只用细分隔线；图标直接放在行首。每行触摸区至少 48 dp，大字号可换行，菜单宽度随字号和屏幕安全区调整。按下使用原生涟漪，轻点抬手后才确认打开；TOTP 也支持长按。弹窗从真实触点附近生长，给手指留出间隔，靠近底部时翻到上方，贴边时限制在系统安全区内。键盘或无障碍激活没有触点时使用触发区域中心。系统关闭动画或启用减少动画会跳过进场动效；触觉功能遵从系统设置。按返回、点击外部或将详情退到后台会关闭菜单。

菜单只接受静态动作标签和图标，密码、TOTP 种子、当前或下一个验证码都不进入弹窗。密码的显隐仍沿用原版动效，「显示为二维码/条码」打开现有预览；复制、Send、分享、验证码二维码及编辑只记录预览选择。

正式接入查 `PasswordFieldActionMenu.kt`、`DetailCardComponents.kt`、`PasswordDetailScreen.kt`、`PasswordRelatedContent.kt` 的 `PasswordAuthenticatorCard` 与 `TotpCodeCard.kt` 的输入回调。统一窗口和内容行，保留眼睛/复制按钮自己的行为、专有操作门控和正式的触觉偏好。复制验证码和生成当前码在**执行时**获取时间与现有偏移；HOTP 继续隐藏 Next，迁移 QR 继续沿原审核行为。保留原有复制、码图、分享、Send、编辑、认证、锁定和所有密文保护，不把预览夹具、动作反馈或静态计时移入正式软件。

初版在 MuMu API 35 / x86_64 分批通过 18 项检查，包含左右不同触点、低位向上弹出、取消滚动误触、返回/外点/后台关闭、两倍字 RTL 小屏、菜单显隐和现有码图入口。未验证实体设备振感、正式读写或真实验证码。

紧凑版在同一 MuMu 显示条件下，密码菜单从 288 × 378 dp 缩至 236 × 298 dp，TOTP 从 288 × 320 dp 缩至 236 × 250 dp。5 项相关检查通过：两种菜单保留原动作和 48 dp 点击区，组间只有分隔线，同一行左右触点仍能移动菜单，小屏两倍字 RTL 可向上展开并触达最后一项。两段重新录制的画面保留按下及展开过程。
