# Monica 密码详情二维码 / 条形码查看弹窗（独立 Compose 预览）

本目录 `design.monica.details.codesheet` 为密码详情页二维码 / Code 128 条形码查看底部弹窗的独立 Material 3 Expressive 原生 Compose 预览，**尚未接入正式应用**。

## 设计与交互要点

1. **去老旧外描边与去嵌套**
   - 格式选择器改用官方 Material 3 Expressive 连通按钮组（`ToggleButton` + `ButtonGroupDefaults.ConnectedSpaceBetween` + `connectedLeadingButtonShapes()` / `connectedTrailingButtonShapes()`），取代原 `SingleChoiceSegmentedButtonRow` 的外描边分段外观。
   - 标题行配 `MaterialShapes.Clover4Leaf` 图标锚点与关闭按钮（`code_sheet_close`），长标题自然多行折行。
   - 码纸面直接落在弹窗表面（浅色 `surface`，深色 `surfaceContainerLow`），去除外层灰卡套白纸的双重嵌套；深色模式下码纸面仍保持纯白 `#FFFFFF` 与纯黑 `#000000` 模块高对比。
2. **底部锚定与单驱动平滑伸缩**
   - 弹窗直接构建在全屏 edge-to-edge 模态 `Dialog` 的 `Alignment.BottomCenter` 上，配完整遮罩、外部点击、系统返回与下滑手势关闭，避免 `ModalBottomSheet` 动态 `AnchoredDraggableState` 在内容高度帧级变化时产生的底部跳动或错位。
   - 码舞台由单一高度动画（`stageHeightAnim`）配合临界阻尼弹簧（`Spring.DampingRatioNoBouncy`, `stiffness = 460f`）驱动，与纸面宽度及容器底色同步过渡，不存在两个高度动画互相竞争。
   - **干净切换状态机（无裁切、无形变、无重影）**：旧格式先快速淡出至完全透明并卸载 → 纸面平滑收缩/展开至新格式精确尺寸（同时带动整个底部弹窗沿底边平滑上下伸缩）→ 新格式像素级原图淡入；快速反复点击可立即中途反转且不瞬跳。
   - **防错配保存门控**：切换格式或后台生成期间立即禁用保存按钮，仅当当前显示位图与当前选中格式严格一致且已稳定显示时才允许触发保存回调。
   - 开启 `reduceMotion` 或系统关闭动画时全部过渡立即切换。
   - 切换期间纸面中心显示官方 `ContainedLoadingIndicator`，图形形变直接绑定同一个高度进度；不额外等待、不使用假进度，也不叠在可识别码图上。减少动画时不播放形变。
3. **真实 ZXing 矩阵与像素完整性**
   - 仅依赖 `com.google.zxing:core:3.5.3`（无 `journeyapps`）。
   - **QR**：`UTF-8` + `ErrorCorrectionLevel.M` + `MARGIN = 4`，按整数像素倍率绘制正方形位图并以 `ContentScale.None` + `FilterQuality.None` 1:1 渲染，避免分数像素缩放。
   - **Code 128**：保留正式版 `1..80` 可打印 ASCII（`0x20..0x7E`）与 `MARGIN = 20` 规则；窄屏下矩阵宽度超出可用像素宽时呈现简短不可用说明（`code_sheet_error`），不伪造、不截断，且禁用保存。
4. **原有能力边界与适配**
   - 仅保留二维码 / 条形码切换、保存当前有效格式图片（预览回调，不写相册）、底部掩码文本/链接及点击菜单（复制预览回调 / 显示隐藏切换），不新增扫描、编辑、分享、调亮或权限。
   - `Dialog` 窗口内通过 `CompositionLocalProvider` 重新注入宿主 `LocalDensity` 与 `LocalLayoutDirection`，适配 `1.5x` / `2.0x` 字号、320dp 窄屏、RTL、深浅色与系统安全区；主体为单一滚动区（`code_sheet_scroll`），保存按钮始终可达。
   - 敏感值、显隐状态与位图缓存不写入 `savedState`；关闭或宿主离开组合时立即卸载并清空缓存，不做长退出动画滞留。

## 场景夹具

| `codeScenario` | 字段标签 | 示例内容（无秘密合成值） | 预期表现 |
| --- | --- | --- | --- |
| `normal` | 内容 | `MONICA-DEMO-2026` | QR 正方形与 Code 128 横条均可清晰渲染并平滑切换 |
| `long-title` | 链接 | `https://monica.demo/pass/2026` | 长标题多行折行不裁切，QR 与 Code 128 正常切换 |
| `unicode` | 内容 | `莫妮卡合成演示码-2026-访客通道` | QR 正常；切至条形码时平滑过渡为简短不可用提示并禁用保存 |
| `wide` | 内容 | 80 位无连续数字 ASCII（含 quiet zone） | QR 正常；窄屏/常规手机切至条形码时触发宽度不足提示并禁用保存 |

## 启动参数与稳定 `testTagsAsResourceId`

直接启动（或从 Chooser `chooser_code_sheet` 进入）：

- `mode`：`code-sheet`（兼容 `code_sheet`）
- `code`：`qr` | `barcode`（默认 `qr`；关闭后点击重开默认回到 `qr`）
- `codeScenario`：`normal` | `long-title` | `unicode` | `wide`（默认 `normal`）
- `autoOpen`：`Boolean`（默认 `true`）
- 公共环境参数：`dark`、`fontScale`、`rtl`、`reduceMotion`

示例命令：

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode code-sheet --es code qr --es codeScenario normal
```

稳定标签（均开启 `testTagsAsResourceId = true`）：

- 核心标签：`code_sheet`、`code_sheet_scroll`、`code_sheet_qr`、`code_sheet_barcode`、`code_sheet_image`（有效码纸面实际范围）、`code_sheet_save`、`code_sheet_value`、`code_sheet_reopen`、`code_sheet_result`
- 附加标签：`code_sheet_close`、`code_sheet_menu`、`code_sheet_copy`、`code_sheet_reveal`、`code_sheet_error`、`code_sheet_loading`、`code_sheet_host`、`code_sheet_scenario_<key>`、`chooser_code_sheet`

## 后续正式接入位置

- `PasswordContentBlockUi.kt`：把 `PasswordContentBlockDetail` 的弹窗外壳与内容排列迁移过来，保留现有内容块取值、掩码与字段菜单。
- `PasswordQrBarcodePreview.kt`：接入格式按钮组、连续高度舞台，以及当前格式与保存按钮的状态绑定；沿用真实保存回调。
- `BarcodePreviewCard.kt`：复用本预览的纯白纸面、足够留白、整数像素显示；不要给码图本身做伸缩变形。
- `FieldBarcodeSupport.kt` / `PasswordFieldActionMenu.kt`：本次只读，编码约束保持不变。

条码图标采用 Google Material Symbols Rounded 官方 `barcode` 图形，按原 SVG 坐标等比移植为 ImageVector。来源为 google/material-design-icons 的 symbols/web/barcode/materialsymbolsrounded/barcode_24px.svg；Apache-2.0 全文见 `third-party/MaterialSymbols-LICENSE.txt`。

## 验证与限制

实际预览使用 MuMu API 35 / x86_64，17 组布局与解码检查通过，包括深浅色、2 倍字体、320dp、RTL、长标题及两类不可用状态；16 组交互检查通过，包括保存格式、显隐、复制回调、三种关闭方式、错误状态恢复及关闭动画。加入形状衔接组件后，重新构建并通过二维码、条形码、2倍字体中文不可用态、减少动画4组定向检查，并重新录制深浅色切换。另通过矮窗口保存按钮可达与3个既有预览模式启动检查。生成有效码的截图通过独立 ZXing 解码。保存与复制仅更新宿主演示结果，没有真实导出或剪贴板写入。

深浅色录像均观察到多个中间高度，底边固定，两个终态实际高度相差 116dp。录像和截图只保存在本地证据目录，不入库。设备屏幕录制含可变时间戳，抽帧用于检查几何连续性，不作为帧率或卡顿性能基准。坐标脚本尝试在过渡中反向点击时没有击中移动中的按钮，该项不算实测通过；中途取消与反转的处理目前仅经源码检查。

首次 512MiB 构建在 dex 合并阶段堆耗尽，保留诊断后停止该次自有构建；复用缓存以 2GiB 构建通过。UIAutomator 曾恢复错误方向，并曾被另一个 Steam 测试页面抢占，受影响批次不计通过；之后完整交互批次通过。
