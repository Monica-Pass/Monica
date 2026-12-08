# Monica 底部搜索与搜索结果设计（独立 Compose 预览）

本目录新增 `design.monica.details.settings` 包，作为 Monica Android 底部搜索与搜索结果的 Material 3 Expressive 独立原生预览，尚未接入正式应用。普通设置列表沿用原版设计，顶部仅增加已约定的 Plus／安全分析二选一显示。

## 参考来源（只读核对）

- `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/SettingsScreen.kt`：设置分组顺序、圆角分组几何（外侧 24dp / 相邻 4dp）、19 项主设置入口与开关语义。
- `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/Setting.kt`：单一设置目录枚举、`route`、`path`、`keywords` 与 `plusOnly` 门控字段。
- `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/SettingsSearchCatalog.kt`、`SettingsSearchIndex.kt`、`SettingsSearchResults.kt`：自动目录索引、NFKC 规范化多词匹配、相关性排序与搜索结果语义。
- `Monica for Android/app/src/main/java/takagi/ru/monica/ui/components/MonicaPlusCard.kt`、`ui/settings/SecurityAnalysisPullCard.kt`：Monica Plus 卡片与安全分析卡片的表达语义与 M3E 图形语言。
- `Monica for Android/app/src/main/java/takagi/ru/monica/ui/main/navigation/BottomNavModel.kt`、`AdaptiveMainScaffold.kt`：原版 6 页签底部导航风格与默认页签（密码、验证、通行、卡包、笔记、设置）。

## 设计要点

普通设置列表由 `OriginalSettingsHome.kt` 按现有 `SettingsScreen.kt` 复现：24dp 裸图标、16dp 行内边距与图文间距、原始 Material 字号、24/4dp 分组圆角、2dp 行间距和原副标题。防截屏保留箭头入口与点击切换，自动检查更新保留原开关；没有图标底色块、额外大标题或新按钮。搜索结果的新样式不应用到主页列表。

1. **顶部单槽位切换（Plus 激活态 vs 未激活态）**
   - `plusActivated = false`：顶部仅显示 `Monica Plus` 激活卡（`settings_plus_card`），不显示安全分析入口；搜索同样通过 `plusOnly` 过滤隐藏安全分析入口，但保留全部普通安全设置（主密码与锁定、防截屏保护、权限管理、指纹解锁、恢复保护、自动锁定等）。
   - `plusActivated = true`：顶部 Plus 卡消失，同槽位切换为 M3 Expressive 安全分析入口卡（`settings_analysis_card`）；搜索可命中安全分析及 Plus 专属设置项。
2. **右下搜索 FAB → 真实高斯模糊底部搜索栏**
   - 移除顶部描边搜索框；右下角（RTL 自动镜像至左下）提供 `56.dp` 搜索 FAB（`settings_search_fab`）。
   - 点击后连续横向展开为底部搜索栏（`settings_search_bar`）与同源圆形收起按钮（`settings_search_close`），同时底部 6 页签导航下收，搜索栏随 IME inset 停靠在键盘上方。仅保留右侧一个收起按钮，框内不再显示清空小叉。
   - 真实背景模糊由 `GaussianBlurBackdrop.kt` 实现：仅使用 Compose 内置 `rememberGraphicsLayer()` + `drawWithContent` + `android.graphics.RenderEffect.createBlurEffect(..., Shader.TileMode.CLAMP).asComposeRenderEffect()`（API 31+），采样并模糊搜索栏正下方的滚动列表区域，再叠加克制的 M3E 中性色调遮罩；输入文字、光标与图标位于模糊层之外保持完全清晰。无液体玻璃、无折射高光、无外描边；API < 31 自动回退为 M3E 实底色。
   - 搜索期间保持主列表 `LazyListState` 挂载不销毁，关闭或按 Back 回到原滚动位置；减少动画或系统动画倍率为 0 时直接切换至稳定态。
3. **搜索结果页重设计**
   - 共用静态目录 fixture 驱动主页与搜索，按原设置分类顺序（安全 → 数据管理 → 外观 → 关于 → 开发者设置）分组呈现，维持各分类内的匹配相关性排序。
   - 每条结果仅展示对应图标、命中词着色的标题和简短位置；移除介绍摘要和路径开头重复的“设置”。摘要仍参与后台匹配，但不出现在结果行。无外描边、无左竖条、无复杂徽章，也不引入语音搜索、历史记录或热门推荐。

## 实际功能边界

- `SettingsPreviewCatalog.kt` 为预览用单一静态 fixture，包含当前全部主页 19 项设置、顶部入口与若干代表性深层子页设置，不宣称覆盖生产 `Setting.entries` 的全部条目。
- 不执行真实偏好保存、购买/激活 Plus、安全分析、同步备份、清空数据、权限请求或子页跳转；列表中的两个开关（防截屏保护、自动检查更新）仅为本地预览交互态，不持久化。
- 搜索筛选、焦点、关闭、Back、滚动位置保持、实时背景模糊与 IME 避让均为真实本地 UI 行为。收起时先完成反向动画，再清空搜索词，避免结果瞬间切回主页。

## 启动参数与自动化标识

通过 `PreviewActivity` 启动（也可从 Chooser 无描边卡片进入）：

- `mode`: `settings-design`（兼容 `settings_design`）
- `plusActivated`: `Boolean`（默认 `false`）
- `searchOpen`: `Boolean`（默认 `false`；若省略且 `query` 非空则自动打开）
- `query`: `String`（默认 `""`）
- `showKeyboard`: `Boolean`（默认 `false`，便于直接截图；真实点击 `settings_search_fab` 时默认自动拉起 IME）
- 沿用公共环境参数：`dark`、`fontScale`、`rtl`、`reduceMotion`

稳定的 `testTagsAsResourceId`：

- `settings_home`、`settings_list`、`settings_bottom_nav`
- `settings_plus_card`、`settings_analysis_card`
- `settings_search_fab`、`settings_search_bar`、`settings_search_input`、`settings_search_close`
- `settings_results`、`settings_results_empty`、`settings_result_<id>`、`settings_item_<id>`
- Chooser 入口：`chooser_settings_plus_inactive`、`chooser_settings_plus_active`

## 后续接入 Monica Android 的衔接点

- **目录与搜索**：正式接入必须继续由 `Setting.entries` + `settingsSearchEntries(context, isPlusActivated)` 自动枚举，不得新建平行搜索白名单。若将安全分析纳入 `Setting`，需标记 `plusOnly = true`（或在目录中仅在 `isPlusActivated == true` 时暴露），避免未激活时从搜索漏出，同时保持所有普通安全设置不受影响。
- **安全分析各入口**：正式接入时统一控制顶部卡片、工具栏备用入口和下拉手势，将现有 `rememberPullToActionState` 仅在 `settings.isPlusActivated && !searchOpen` 时启用，避免隐藏卡片后留下隐形手势。安全分析内部逻辑保持不变。普通的 `PASSWORD_DETAIL_SECURITY_ANALYSIS_TITLE` 功能拓展开关不是该 Plus 入口，保持普通用户可见、可搜索。
- **宿主回调接口**：预览已暴露 `SettingsPreviewCallbacks(onOpenSetting, onPlus, onAnalysis, onSelectTab)`，正式接入可直接对接 `LocalSettingsSearchNavigation`、`onNavigateToMonicaPlus`、`onSecurityAnalysis` 及现有各子页导航回调。
- **资源与多语言**：正式接入时需将新增搜索无障碍描述与文案迁入字符串资源并补齐应用全部支持语言，同步普通版与 F-Droid。

## 2026-12-08 动效修正

搜索栏位置改为独立跟随 IME 动画目标的临界阻尼过渡，吸收输入法末尾重新测量高度造成的突变；不再与横向展开进度相乘。等待键盘时保持 FAB 高度，关闭恢复原 FAB，Back 隐藏键盘后搜索栏停靠屏幕底部。普通设置列表和搜索结果内容不变。验证与限制见 `VERIFICATION-SETTINGS-MOTION.md`。
