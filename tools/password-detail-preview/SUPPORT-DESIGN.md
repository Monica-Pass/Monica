# Monica Android「支持作者」页面设计说明

## 设计方向与核心判断

本页服务于正在使用开源密码管理器 Monica 的用户，定位是**克制、诚实、无压迫感的自愿支持页**，而非营销落地页或付费墙。

- **配色系统（青瓷与暖杏 / Celadon Vault & Warm Honey）**：以清润低饱和青瓷色调（浅色 `#0D6660` / 深色 `#8AD5CD`）建立安全软件的沉静结构，将克制的暖杏色（浅色 `#985A14` / 深色 `#F4BC7A`）仅用于自愿致谢徽章、建议码状态与 Plus 标识，不复用旧预览方案配色。
- **标志性视觉焦点（扫码支持工作台）**：顶部致谢区以官方 `MaterialShapes` 几何徽章（`Cookie7Sided` ↔ `Sunny`）响应「自由打赏」开关做一次性弹簧形变，不设循环动效；主卡为双收款码白底安全区托盘，保持 `Color.White` 纯白底色与 `14dp`–`16dp` 留白边距，按源图固有比例 `ContentScale.Fit` 完整呈现，不裁切、深色模式不反色。
- **清晰信息层级**：
  1. **顶部栏与致谢区**：返回按钮、「支持作者」和一段简短致谢，说明应用免费开源、打赏自愿。
  2. **扫码支持主卡**：「扫码支持」和默认关闭的「自由打赏」开关共用卡片标题区，下方首屏直接展示两张完整的微信、支付宝原始收款码（`R.drawable.support_preview_qr` 与 `R.drawable.support_preview_qr_free`）。首屏去掉模式标记、渠道说明、开关说明和分隔线，也不额外放放大或保存按钮。点码图本身打开大图，保留「保存收款码」。返回后保持当前金额模式。
  3. **线上支持平台**：Material 3 Expressive 分组卡片保留独立 `MaterialShapes` 徽章、矢量图标和跳转标记。每行只显示渠道名；PayPal 使用仓库现有徽章中的双 P 矢量标志。
  4. **Monica Plus 状态卡**：置于自愿支持方式之后，默认展示「未激活」。确认框正文仅为「我已完成打赏，确认激活 Monica Plus。」，保留取消与确认。独立预览不会改变状态。
- **预览边界诚实反馈**：日常页面不夹带工程调试文案；仅在点击平台链接、保存收款码或确认 Plus 时给出明确的本地预览反馈，不发起外部 `Intent`、不联网、不写剪贴板、不写相册。
- **动效与无障碍**：使用 `MotionScheme.expressive()` 驱动离散形变与色彩过渡，同时尊重 `reduceMotion` extra 与系统 `ANIMATOR_DURATION_SCALE == 0`；全部可交互控件满足 `>= 48dp` 触控区并兼容 `1.5x` 字体缩放、`320dp` 窄屏与 RTL。

## 真实支持平台链接

接入生产应用时对应以下真实地址（当前预览仅在本地弹窗展示，不触发跳转）：

| 平台 | 正式图标 | 真实地址 |
| --- | --- | --- |
| Ko-fi | `Icons.Rounded.LocalCafe` | https://ko-fi.com/joyinjoester |
| 爱发电（Afdian） | `Icons.Rounded.Bolt` | https://afdian.com/a/JoyinJoester/plan |
| PayPal | `PayPalBrandIcon`（源形状为 `image/badges/paypal-support.svg`） | https://www.paypal.com/ncp/payment/BHSYWK73CA8FW |
| Liberapay · EUR | `Icons.Rounded.Euro` | https://liberapay.com/JoyinJoester |

## 独立预览 Activity 与启动参数

- Activity：`design.monica.details.support.SupportPreviewActivity`（独立 `exported="true"`，无 launcher filter）
- 从预览模块启动：`adb shell am start -n design.monica.details.preview20261208/design.monica.details.support.SupportPreviewActivity`
- 支持的 Intent Extras：
  - `dark` (`Boolean`，默认 `false`)：浅色 / 深色主题
  - `fontScale` (`Float`，默认 `1.0f`，范围 `0.6f..2.2f`)：字体缩放
  - `rtl` (`Boolean`，默认 `false`)：从右到左布局方向
  - `reduceMotion` (`Boolean`，默认 `false`)：关闭页面动效（同时自动尊重系统动画缩放为 0）
  - `language` (`String`，默认 `"zh"`，可选 `"en"`)：本 Activity 独立 locale 切换
  - `densityDpi` (`Int`，默认 `480`，范围 `120..960`)：密度覆盖（例如在 1080px 宽设备用 `540` 模拟 `320dp` 窄屏）

## 稳定 `testTag`（已开启 `testTagsAsResourceId = true`）

- 页面主框架：`support_screen_root`、`support_top_bar`、`support_back_button`、`support_scroll_content`、`support_hero_section`、`support_snackbar_host`
- 扫码支持主卡：`support_qr_card`、`support_qr_image_button`、`support_free_amount_switch`
- 放大收款码弹窗：`support_qr_zoom_dialog`、`support_qr_zoom_image`、`support_qr_zoom_save_button`、`support_qr_zoom_close_button`、`support_qr_zoom_dismiss_button`、`support_qr_zoom_feedback`
- 线上支持平台与详情弹窗：`support_platforms_group`、`support_platform_kofi`、`support_platform_afdian`、`support_platform_paypal`、`support_platform_liberapay`、`support_link_sheet`、`support_link_sheet_url`、`support_link_sheet_close_button`
- Monica Plus 与二次确认：`support_plus_card`、`support_plus_status_badge`、`support_plus_activate_button`、`support_plus_confirm_dialog`、`support_plus_confirm_cancel`、`support_plus_confirm_proceed`

## 紧凑版验证

MuMu 原生预览覆盖浅色、深色、1.5 倍字号、320dp 窄屏、英文 RTL、自由金额及放大态。七个画面均从实际截图解码出与对应源图一致的两张收款码。另验证切换金额、点图放大、保存预览反馈、返回后保留选择、PayPal 确认面板和 Plus 确认／取消；正式支付、相册写入与激活未接入。
