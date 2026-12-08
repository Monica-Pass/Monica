# 数据库卡片展开 / 收起动效说明（独立预览）

本说明对应 `tools/password-detail-preview` 中新增的独立可交互预览入口（`mode=database-expansion`）。本轮**仅在独立预览工程中实现**，未修改任何正式应用源码、存储或业务逻辑；此前的 4 套密码详情视觉稿、3 套星匣精修与 2 套新建 KeePass 页面过渡方案均完整保留。

---

## 直接参照的正式源码

1. **Bitwarden 动效基准（目标参考）**
   - `Monica for Android/app/src/main/java/takagi/ru/monica/bitwarden/ui/BitwardenVaultMotion.kt`（全文件）：`BitwardenVaultMotion`、`rememberBitwardenVaultMotion`、`bitwardenIdentityMotion`、`bitwardenActionEntrance`、`BitwardenVaultToggleButton`、`BitwardenExpandableSection`。
   - `Monica for Android/app/src/main/java/takagi/ru/monica/bitwarden/ui/BitwardenSettingsScreen.kt`（`708–1028`、`1140–1224`）：`VaultCard` 卡片编排、官方 `MaterialShapes` 配对、`BitwardenMorphingMedallion`、展开区连接按钮组与分组菜单行。
   - `Monica for Android/app/src/main/java/takagi/ru/monica/bitwarden/ui/BitwardenSettingsComponents.kt`（`88–93`、`206–355`）：`bitwardenMotionEnabled()`、`rememberBitwardenInteractiveShape`、`BitwardenMorphingMedallion`。
2. **数据库管理页布局与卡片结构**
   - `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/MdbxManagerScreen.kt`（`1543–1754`、`1925–2305`）：MDBX 来源筛选条、列表间距与 `MdbxExpressiveVaultCard` 完整操作顺序（同步 + 原生文件夹 + 设为默认星标 + 删除；下方数据库信息 / 对象快照 / 提交历史 3 行）。
   - `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/KeePassManagementPages.kt`（`555–904`）：KeePass 卡片结构与共享动效语言。
   - `Monica for Android/app/src/main/java/takagi/ru/monica/ui/screens/DatabaseManagementMotion.kt`（`119–131`、`462–908`）与 `DatabaseManagementComponents.kt`（`218–266`、`503–628`、`851–924`、`1114–1268`）：卡片色彩阶梯、响应式单行/双层连接操作栏与内部分组行。
3. **代码对照发现（仅供后续正式接入参考，本轮未改生产）**
   - `BitwardenSettingsComponents.kt:89-92` 的 `bitwardenMotionEnabled()` 仅读取 `LocalExpansionAnimationsEnabled.current`（注释明确指出 `MainActivity` 单独用 `LocalReduceAnimations` 关闭共享元素过渡，不应代表本地局部动效）。
   - `DatabaseManagementMotion.kt:129-130` 的 `databaseManagementMotionEnabled()` 额外判断了 `&& !LocalReduceAnimations.current`，而 `MainActivity.kt:1327` 固定提供了 `LocalReduceAnimations provides true`。这是这条源码路径上数据库卡片回退 `snap()`、而 Bitwarden 卡片仍可播放局部过渡的差异点。本轮未在正式应用运行环境复现原录屏的具体成因；原录屏抽帧仍有部分位移与穿插，不能表述为所有帧均无动画。后续应单独核对局部展开动画门控，不能直接取消全局 shared-transition/lookahead 保护开关。

---

## 独立动效组件与精确参数

实现位于 `preview/src/main/java/design/monica/details/expansion/DatabaseCardExpansionMotion.kt`：

| 元素 | 时钟 / 参数（1.0x 默认） | 实现细节 |
| --- | --- | --- |
| **统一状态机** | 单个 `MutableTransitionState<Boolean>` + `updateTransition` | 在卡片初始折叠态即无条件创建，绝不在 `if (expanded)` 内首次构造；点击展开、收起及中途反转均从当前实时位置与速度平滑衔接。 |
| **空间弹簧 (`spatialProgress`)** | `dampingRatio = 1.0f`（无过冲）、`stiffness = 410f`、`visibilityThreshold = 0.001f` | 统一驱动单层实测展开高度、卡片圆角（`24dp <-> 28dp`）、标题/副标题位移缩放及操作区错峰入场。 |
| **表现弹簧 (`expressiveProgress`)** | `dampingRatio = 0.78f`、`stiffness = 420f`、`visibilityThreshold = 0.001f` | 驱动官方 `MaterialShapes` 多边形 `Morph`、徽章旋转与展开箭头 360° 旋转。 |
| **单层高度展开 (`DatabaseCardExpandableBody`)** | 单一 `Layout` + `.clipToBounds()`，高度 `roundToInt(body.height * p)`，内容位移 `-12dp * (1-p)`、缩放 `0.97 -> 1.0` | 外层不叠加 `animateContentSize`，`LazyColumn` 列表项不加 `animateItem()`，下方卡片按像素精确跟随连续下移/上移；收起结算完毕（`!retainsBody`）才卸载主体。 |
| **标题与元信息 (`databaseCardIdentityMotion`)** | `graphicsLayer` 绘制阶段零重测：标题缩比 `0.86 -> 1.0`、`X: 4dp -> 0`、`Y: 6dp -> 0`；元信息 `depth=0..2` 分层微跟进 | 文本始终按展开后字号（`20sp / 26sp`）一次测量；RTL 自动镜像 `TransformOrigin` 与水平位移方向。 |
| **官方图形变形 (`DatabaseCardMorphingMedallion`)** | `MaterialShapes` + `androidx.graphics.shapes.Morph`（默认 `Clover4Leaf -> Sunny`，远程 `Cookie6Sided -> Cookie9Sided`，本地 `Circle -> Cookie6Sided`） | `graphicsLayer` 内读取 `expressiveProgress()`：`scale 0.92 -> 1.0`、`rotationZ 0° -> 16°`（RTL 反向），每帧零重组。 |
| **旋转变形箭头 (`DatabaseCardToggleButton`)** | `48dp` 热区、`36dp -> 32dp` 视觉胶囊、`360°` 旋转、圆角比例 `0.34 -> 0.50`、单条连续折线 `Path` 在 `0.16..0.84` 上下翻折 | 无双图标叠影；底色在 `0.04..0.72` 由 `surfaceContainerHighest@0.55` 过渡到 `secondaryContainer`。 |
| **操作区错峰 (`databaseCardActionEntrance`)** | Stage 0（操作栏）：`0.08..0.72`；Stage 1（分组菜单行）：`0.17..0.83` | `alpha`、`scale 0.94 -> 1.0`、`translationY -10dp -> 0` 在 `graphicsLayer`（`ModulateAlpha`）完成。 |
| **防误触与减少动画** | `!reduceMotion && animationScale > 0f && ValueAnimator.areAnimatorsEnabled()` | 收起动画进行中（`interactive = false`）对退场操作区施加 `PointerEventPass.Initial` 拦截与 `clearAndSetSemantics`；收起完成卸载子树；减少动画或系统动画关闭时第 0 帧直接稳定落位，不保留隐藏可点按钮。 |
| **慢速录制缩放（仅 Intent）** | `stiffness' = stiffness / (S * S)`（`dampingRatio` 不变） | 默认 `1.0x` 正常速度；传 `--ez slowMotion true`（默认 `4.0x` 慢速）或 `--ef animationScale <S>` 时保持弹簧曲线几何形状与阶段对齐数学等价，仅按比例拉长时轴便于抽帧验证。 |

---

## 覆盖范围与限制

- **默认代表与共享语言**：默认 `databaseKind=mdbx` 展示 4 张纯虚构 MDBX 数据库卡片（`个人主库`、`团队协作库`、`工作归档库`、`离线备份库`），点击第 2 张复现原视频完整操作栏（同步 / 原生浏览 / 设为默认 / 删除）与 3 条分组行（数据库信息 / 对象快照 / 提交历史）；`databaseKind=keepass` 使用同一套动效组件展示 4 张虚构 KeePass 卡片。
- **无隐私、无业务副作用**：所有名称、路径与 `.invalid` 远程地址均为虚构占位；所有操作按钮（同步、原生浏览、设为默认、删除、数据库信息、快照、提交历史、顶部同步、添加 FAB）均为空回调，不读写数据库/文件/网络，不弹出伪造成功反馈。仅卡片展开收起与来源筛选芯片保留本地视觉交互。
- **未改动与未验证项**：不接入正式 Monica 应用；无新增文字提示、外描边、左竖条、快速编辑或多余徽章；已完成独立预览构建与 MuMu 验收，具体结果见 [验证记录](VERIFICATION-EXPANSION.md)。正式应用、真实数据库和真机表现不在本轮验证范围。

---

## Intent 参数与稳定 `testTag`

### Intent 启动参数（`PreviewActivity`）

| Extra | 类型 | 默认值 / 可选值 | 说明 |
| --- | --- | --- | --- |
| `mode` | `String` | `database-expansion` | 直接进入数据库卡片展开动效预览 |
| `databaseKind` | `String` | `mdbx`（默认）\| `keepass` | 切换 MDBX（默认）或 KeePass（共享语言） |
| `dark` | `Boolean` | `false`（默认）\| `true` | 深浅色主题 |
| `fontScale` | `Float` | `1.0`（默认，如 `1.5`） | 字体缩放（大字号下操作栏自动切换双层连接布局） |
| `rtl` | `Boolean` | `false`（默认）\| `true` | RTL 镜像布局 |
| `reduceMotion` | `Boolean` | `false`（默认）\| `true` | 减少动画（立即落定稳定态） |
| `slowMotion` | `Boolean` | `false`（默认）\| `true` | 仅用于抽帧验证，开启后默认 `4.0x` 慢放（未显式指定 `animationScale` 时生效） |
| `animationScale` | `Float` | `1.0`（范围 `0.25..10.0`，`<= 0` 视作关闭动画） | 自定义动效时间倍率，优先级高于 `slowMotion` |

### 稳定 `testTag`（根节点已启用 `testTagsAsResourceId = true`）

- 页面与列表：`db_expansion_root`、`db_expansion_back`、`db_expansion_top_sync`、`db_expansion_list`、`db_expansion_add`、`db_filter_all`、`db_filter_local`、`db_filter_webdav`、`db_filter_onedrive`
- 卡片 1..4：`db_card_1..4`、`db_header_1..4`、`db_medallion_1..4`、`db_title_1..4`、`db_toggle_1..4`、`db_body_1..4`
- 卡片内操作（以第 2 张为例）：`db_action_sync_2`、`db_action_native_2`（MDBX）、`db_action_primary_2`（KeePass）、`db_action_default_2`、`db_action_delete_2`、`db_info_2`、`db_snapshots_2`（MDBX）、`db_history_2`（MDBX）、`db_remote_sync_2`（KeePass）
- **中间态无障碍进度**：`db_card_1..4` 与 `db_toggle_1..4` 通过无障碍 `stateDescription` 暴露实时只读 `spatialProgress`（格式 `"0.000"` .. `"1.000"`），页面不渲染任何测试文字。

### 示例 `adb` 启动命令

```bash
# MDBX 正常 1x 速度（默认）
adb shell am force-stop design.monica.details.preview20261208
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode database-expansion --es databaseKind mdbx --ez dark false --ef fontScale 1.0

# MDBX 慢速录制（4x，便于逐帧检查连续撑高与下方卡片位移）
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode database-expansion --es databaseKind mdbx --ez slowMotion true

# KeePass 共享语言 + 深色 + 1.5x 字号 + RTL
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode database-expansion --es databaseKind keepass --ez dark true --ef fontScale 1.5 --ez rtl true

# 减少动画模式
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode database-expansion --es databaseKind mdbx --ez reduceMotion true
```
