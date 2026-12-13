# Bitwarden & Steam 统一登录批准底部弹窗 — 原生 M3 Expressive 设计说明

本目录为独立预览工程（`tools/password-detail-preview`）内的纯原生 Jetpack Compose + Material 3 Expressive 界面实现，不接入正式 Monica 生产路由、网络或数据存储，所有数据与交互均为本地合成模拟，不请求网络、相机或剪贴板权限。

## 入口与文件清单

- **独立预览 Activity**：`design.monica.details.approvaldesign.ApprovalPreviewActivity`
  - 已在 `preview/src/main/AndroidManifest.xml` 注册为 `android:exported="true"`，`windowSoftInputMode="stateHidden|adjustResize"`。
- **代码文件**（均位于 `preview/src/main/java/design/monica/details/approvaldesign/`）：
  - `ApprovalDesignModels.kt`：纯 UI 状态模型（`BitwardenApprovalUiState`、`SteamApprovalUiState`、`ApprovalSheetStep`、`ApprovalOutcomeUi`）、测试标签常量（`ApprovalTestTags`）、合成场景夹具（`ApprovalDesignFixtures`）及时间格式化工具。
  - `ApprovalDesignTheme.kt` 复用 `MonicaTheme`，提供 `MotionScheme.expressive()`、`MaterialShapes`、`Morph`、`LoadingIndicator` 和按压形变。
  - `BitwardenApprovalContent.kt` 展示请求列表、账号、服务器、设备、IP、时间和完整指纹短语，并处理核对、过期、空列表、错误及不可用状态的界面。
  - `SteamApprovalContent.kt`：Steam 列表、核对与二维码确认纯 UI 阶段（账号/SteamID 状态、官方连接式 `ToggleButton` 切换“待批准 / 二维码确认”、设备/位置/IP/时间/客户端 ID 详情、二维码输入与示例填入、二次确认页、不可批准状态；严格不包含指纹短语）。
  - `ApprovalBottomSheet.kt`：可复用的纯 UI 底部弹窗入口（`BitwardenLoginApprovalBottomSheet`、`SteamLoginApprovalBottomSheet`）、统一底部锚定弹层壳 `UnifiedApprovalSheetShell` 与通用模拟结果阶段 `ApprovalOutcomeStage`。
  - `ApprovalAccountScreen.kt`：仅呈现当前服务的账号信息和登录批准入口，分别对应 Bitwarden 账号管理与 Steam 账号详情中相关的部分。
  - `ApprovalPreviewActivity.kt`：通过启动参数选择服务与模拟场景。预览默认跟随系统深浅色和字号，不读写 Monica 用户设置。用 `--ez openSheet false` 可从账号页开始预览。

## 核心设计与交互特点

1. **统一底部锚定弹层、完整进出场动效与单一尺寸控制器**
   - 列表、核对、Steam 模式切换（待批准 / 二维码确认）、二维码二次确认与结果均在同一底部弹窗内流转，弹层底边锚定屏幕底部，顶部圆角 `28.dp`。
   - **完整空间进出场（保留 Dialog 窗口直至退场完成）**：`BitwardenLoginApprovalBottomSheet` / `SteamLoginApprovalBottomSheet` 接受 `visible: Boolean` 控制显示状态。打开时从底部完整滑入并同步淡入遮罩（`MotionScheme.expressive().defaultSpatialSpec()`）；点击关闭按钮、遮罩、系统返回（列表页）、结果页“完成”或下拉手势超过阈值时，先在保持 `Dialog` 挂载的状态下沿当前拖拽偏移平滑滑出至屏幕底部，退场完成后再卸载窗口，且每次打开会话最多触发一次 `onDismiss`（防重复回调）。
   - `AnimatedContent` 内的 `SizeTransform` 负责各阶段的高度变化。刷新时在原按钮内显示加载图形。
   - 对话框独立窗口内完整透传 `LocalContext`、`LocalResources`、`LocalConfiguration`、`LocalDensity`、`LocalLayoutDirection`，并开启 `testTagsAsResourceId = true` 方便 ADB / UIAutomator 验收。
2. **紧凑层级、纯色无多余描边与完整信息首屏可达**
   - 仅拖动手柄固定在顶部。服务名、标题和操作跟随内容上滑，左侧图形按滚动距离变形。回拉时沿原路径恢复。
   - 指纹短语在一块纯色背景上连续排版。`FlowRow` 按连字符划分换行位置，读屏保留原始完整字符串。倒计时收在右侧，勾选后四叶形指纹变为带盾牌的太阳形徽章。详情在大字号下转为单列。
   - 直接复用生产 `MonicaTheme` 配色，以 `surfaceContainerLow`、`surfaceContainerLowest`/`surfaceContainer` 与 `surfaceContainerHigh` 构建纯色层级，无多余描边；分组项保留外侧大圆角、内侧小圆角与按压弹性形变及官方 `ripple()` 跟随手指。
   - 按钮采用 `ButtonDefaults.shapes()`，Steam 模式切换采用 `ButtonGroupDefaults` 连接式 `ToggleButton`。
3. **显式安全语义（绝不隐藏在设计中）**
   - **关闭不是拒绝**：关闭按钮、遮罩、下拉手势或列表返回均仅关闭弹窗。再次从账号页进入时回到列表，不沿用上次核对结果或二维码输入。
   - **Bitwarden 指纹核对约束**：
     - 完整展示 5 词英文指纹短语，不词中断行，大字号按连字符自然换行不截断。
     - “确认指纹短语一致”复选框默认 `false`，在切换请求、刷新列表、内容变化或倒计时过期时立即重置为 `false`。
     - “批准登录”仅在非忙碌、未过期且已勾选确认时启用；“拒绝”在非忙碌且未过期时可直接操作，不要求勾选。
   - **Steam 登录批准与二维码语义**：
     - 不出现任何指纹短语或误导性复选框。
     - 完整展示账号、设备、位置、IP、时间与 `clientId`；二维码支持文本输入/示例填入并经过显式确认页再执行模拟批准/拒绝；不可批准状态（`canApproveLogins = false`）明确展示原因并禁用批准/刷新/二维码操作。
   - **无障碍与动效降级**：
     - 弹层内容区支持 `verticalScroll` 与 `imePadding`，`>= 1.35x` 大字号或窄屏下批准/拒绝按钮自动纵向堆叠，保证所有操作可达。
     - `reduceMotion = true` 或系统 `ANIMATOR_DURATION_SCALE <= 0` 时跳过弹窗位移、阶段尺寸动画和徽章形变。
   - **模拟结果可回列表**：批准/拒绝后在同弹窗内收缩展示模拟结果，支持点击“返回列表”继续审阅或“完成”平滑关闭弹窗。

## ADB 启动参数（Intent Extras）

支持类型化（`--es` / `--ez` / `--ef`）或字符串值：

| Extra | 可选值 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `service` | `bitwarden` \| `steam` | `bitwarden` | 初始服务 |
| `scenario` | `list` \| `review` \| `expired` \| `empty` \| `error` \| `unavailable` \| `qr` | `list` | 初始模拟场景 |
| `dark` | `true` \| `false` | 跟随系统 | 深色主题 |
| `fontScale` | `0.8` .. `2.2` | 跟随系统 | 字体缩放倍率 |
| `reduceMotion` | `true` \| `false` | `false` | 减少动画（同时尊重系统动画缩放） |
| `openSheet` | `true` \| `false` | `true` | 启动后是否立即打开底部弹窗 |

独立预览启动示例

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.approvaldesign.ApprovalPreviewActivity \
  --es service bitwarden --es scenario review --ez dark false --ef fontScale 1.0 --ez reduceMotion false
```

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.approvaldesign.ApprovalPreviewActivity \
  --es service steam --es scenario qr --ez dark true --ef fontScale 1.5 --ez reduceMotion true
```

## 关键 `testTag`（已开启 `testTagsAsResourceId`）

- 账号页：`approval_host_root`、`approval_host_open_sheet`
- 弹层通用：`approval_sheet`、`approval_sheet_scroll`、`approval_sheet_title`、`approval_sheet_back`、`approval_sheet_refresh`、`approval_sheet_close`、`approval_sheet_scrim`
- Bitwarden：`approval_bw_account`、`approval_bw_request_<id>`、`approval_bw_phrase_stage`、`approval_bw_phrase_text`、`approval_bw_match_checkbox`、`approval_bw_approve`、`approval_bw_deny`、`approval_bw_expired_banner`、`approval_bw_error`、`approval_bw_retry`、`approval_bw_empty`
- Steam：`approval_steam_account`、`approval_steam_tab_pending`、`approval_steam_tab_qr`、`approval_steam_request_<id>`、`approval_steam_approve`、`approval_steam_deny`、`approval_steam_qr_input`、`approval_steam_qr_sample`、`approval_steam_qr_approve_entry`、`approval_steam_qr_reject_entry`、`approval_steam_qr_confirm_submit`、`approval_steam_qr_confirm_cancel`、`approval_steam_unavailable`、`approval_steam_error`、`approval_steam_retry`、`approval_steam_empty`
- 结果：`approval_outcome_stage`、`approval_outcome_back_to_list`、`approval_outcome_done`
