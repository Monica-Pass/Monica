# 新建 KeePass 数据库页面进入 / 返回动效设计说明（独立预览）

本说明对应 `tools/password-detail-preview` 中新增的独立 Material 3 Expressive 页面过渡动效评审入口（`mode=create-motion`）。本轮**仅做动效设计与独立预览**，未修改任何生产源码、导航、业务或存储逻辑；此前 4 套密码详情视觉稿与 3 套星匣精修保持原样。

2026-12-08 确认采用 **升幕展页**（`motionVariant=0`，直接启动预览的默认方案）。横轴深移仅留作历史对照；接入时沿用正式 KeePass 路由、表单、写入与安全行为。

---

## 复现路径与设计目标

对照正式版 `LocalKeePassScreen.kt`、`KeePassFormPage.kt`、`KeePassDatabaseFormScreens.kt`、`DatabaseManagementComponents.kt` 与 `DatabaseManagementMotion.kt`：

```text
KeePass 数据库列表（motion_manager）
  -> 右下加号 FAB（motion_add）
  -> 存储位置底部面板（motion_sheet：本地数据库 / WebDAV / OneDrive，每张含相连的打开/新建按钮）
  -> 点击本地「新建」（motion_create_local）
  -> 创建 KeePass 数据库页面（motion_form）
  -> 左上返回（motion_back）或系统 Back 返回列表
```

当前源码使用 `MonicaPageContent` 按 `pageKey` 卸载旧内容，并对新内容施加入场过渡。用户提供的录屏中，存储面板到创建表单的切换几乎没有可见中间帧。本轮只依据录屏与源码设计独立预览，未在正式应用中复现或断言具体运行时原因。

本预览提供一个可复用的独立动效壳 `KeePassCreateMotionHost` 与两套克制、精致、具有明确对向关系的 M3E 方案。

---

## 两套动效方案对比与精确参数

两套方案均使用无过冲的临界阻尼 M3E 空间弹簧（`Spring.DampingRatioNoBouncy = 1.0f`，`visibilityThreshold = 0.001f`），所有逐帧变化均在 `graphicsLayer` 绘制阶段读取，并通过 `derivedStateOf` 避免每帧触发整个页面树重组。

| 维度 | 方案 0：**升幕展页** (`RISING_SHEET` / `motionVariant=0`) | 方案 1：**横轴深移** (`SHARED_AXIS` / `motionVariant=1`) |
| --- | --- | --- |
| **空间隐喻** | 承接底部存储来源面板的纵向动势，从下方平面抬升舒展至全屏 | 正向 / 返回导航层级，沿水平轴（自动镜像 RTL）推进与退回 |
| **进入弹簧** | `damping=1.0`, `stiffness=380f`, `threshold=0.001f` | `damping=1.0`, `stiffness=420f`, `threshold=0.001f` |
| **返回弹簧** | `damping=1.0`, `stiffness=460f`, `threshold=0.001f`（返回更利落） | `damping=1.0`, `stiffness=500f`, `threshold=0.001f`（返回更利落） |
| **进入容器轨迹** | `Y: min(14% 屏高, 92dp) -> 0dp`；`scale: 0.98 -> 1.0`（原点 `0.5, 0.85`）；顶角 `topStart/topEnd: 28dp -> 0dp`；阴影 `14dp -> 0dp`；容器不透明板 `alpha: smoothstep(0.0, 0.14)` | `X: dirSign * min(22% 屏宽, 84dp) -> 0dp`；前缘角 `topStart/bottomStart: 24dp -> 0dp`（RTL 自动镜像）；阴影 `12dp -> 0dp`；容器不透明板 `alpha: smoothstep(0.0, 0.26)` |
| **表单内容节奏** | 顶栏与各卡片轻度纵向微错峰（`stage 0..4`，`6dp` / `13..22dp -> 0dp`，`alpha` 窗口 `0.14..0.64` 起至 `0.32..0.92`） | 顶栏与各卡片克制横向汇聚（`stage 0..4`，`dirSign * 10..22dp -> 0dp`，`alpha` 窗口 `0.24..0.72` 起至 `0.38..0.94`） |
| **背景列表响应** | 退入景深：`scale 1.0 -> 0.965`，`Y: 0 -> -14dp`，进入时前景柔和淡暗 `1.0 -> 0.30`（`0.0..0.48`）；从来源面板进入时保留无敏感数据的原面板作为出场背景直至新页覆顶，不闪回裸列表；仅叠轻度景深遮罩（面板触发 `0.06/0.10`，直入 `0.14/0.24`） | 横向视差退后：`X: 0 -> -28dp * dirSign`，`scale 1.0 -> 0.985`，进入时前景在 `0.0..0.34` 清退至 `0`（避免与新页标题叠影）；从来源面板进入时同样保留原面板参与退场直至覆盖，不闪回裸列表；轻遮罩（面板触发 `0.06/0.10`，直入 `0.10/0.18`） |
| **返回对向轨迹** | 表单第 0 帧即刻卸载；下方列表第 0 帧即清晰可见且可交互，从景深迎回（`scale 0.965 -> 1.0`、`Y -14dp -> 0dp`），不再回到来源面板；仅叠加极轻半透明同色层 `motion_veil`（最高 `alpha=0.12`，线性消退 `0.12*p`，顶角 `0 -> 28dp` 轻落 `72dp`）提供向下方向提示 | 表单第 0 帧即刻卸载；下方列表第 0 帧即清晰可见且可交互，从前侧视差滑回（`X -28dp*dirSign -> 0dp`、`scale 0.985 -> 1.0`），不再回到来源面板；仅叠加极轻半透明同色层 `motion_veil`（最高 `alpha=0.12`，线性消退 `0.12*p`，前缘角 `0 -> 24dp` 向尾侧轻移 `72dp`）提供方向提示 |
| **防双标题叠影** | 不透明升幕板先覆顶、背景（含原面板）同步淡暗，表单标题在 `p=0.14` 后升显；返回时表单即刻销毁、列表自第 0 帧单层清晰呈现，无空白遮屏 | 进入时背景（含原面板）于 `p=0.34` 清退完毕、表单文字于 `p=0.24` 在不透明容器内升显；返回时表单即刻销毁、列表自第 0 帧单层清晰呈现，无空白遮屏 |

---

## 独立动效壳（`KeePassCreateMotionHost`）状态机与安全约束

位于 `preview/src/main/java/design/monica/details/motion/KeePassCreateMotionHost.kt`，可直接供主会话接入 `KeePassFormPage.kt` 时参考：

1. **仅标量阶段参与过渡**：入参只接收 `isCreatePage: Boolean` 与递增的 `formSessionId: Long`，不持有表单文本、密码或任何凭据对象；表单内部全部使用纯内存 `remember`，**绝不使用 `rememberSaveable`**，也不做截图/快照缓存。
2. **返回无延迟、第 0 帧即刻销毁输入且不白屏遮盖**：
   - 系统 `BackHandler` 与左上返回按钮（`motion_back`）共用同一个 `dismissCreate()`：立即执行 `focusManager.clearFocus(force = true)`、`keyboardController?.hide()`、清空 `showSourceSheet`/`launchedFromSheet` 并递增 `sheetResetToken`，随后将 `page` 切回 `MANAGER`。
   - 同一重组帧内 `if (isCreatePage)` 立即移除 `KeePassMotionCreateFormScreen`，清空名称/密码/确认密码与焦点。
   - 返回第 0 帧起列表即以 `alpha=1f` 完整可见且可交互，沿逆向景深/视差平滑复位；顶部仅叠一层不含文字与凭据、不拦截触控的极轻半透明同色层（`motion_veil`，最高 `alpha=0.12`，无阴影外框），避免全屏不透明白板盖屏。
3. **进入过程保留来源面板视觉并严格锁定触控**：
   - 从存储位置底部面板点击本地「新建」时，逻辑上关闭 `showSourceSheet` 并记录 `launchedFromSheet = true`，在进入过渡完成前保留无敏感数据的原面板视觉留在退场背景中，消除第 0 帧闪回裸列表的问题；过渡落定（`progress >= 0.999f`）后背景列表与面板一并卸载（列表滚动位置由外层 `LazyListState` 保持）。
   - 进入第 0 帧起背景层即被 `PointerEventPass.Initial` 拦截层与 `clearAndSetSemantics` 完全锁定，同时面板自身 `interactive = false`，旧按钮与列表均不可再被触摸或暴露到语义树。
   - 正常返回及进入中途快速返回均通过递增 `sheetResetToken` 直接回到干净的数据库列表，不会重新打开或残留来源面板。
4. **连续快速返回 / 重进中断安全**：
   - 单一 `Animatable(0f..1f)` 驱动进入与返回；中途触发 Back 或重新进入时自动取消旧协程并从当前实时进度平滑反转，无死锁、无触控卡死、每次重进均因 `key(formSessionId)` 获得全新空表单。
5. **减少动画**：
   - 组合 Intent `--ez reduceMotion true` 与系统 `ValueAnimator.areAnimatorsEnabled()`；关闭动画时直接同步落定目标态（`effectiveProgress` 第 0 帧即 `1f` 或 `0f`），不挂载 `motion_veil`。
6. **无自动弹键盘**：进入表单不主动 `requestFocus()`，`AndroidManifest.xml` 配置 `stateHidden|adjustResize`，返回后键盘隐藏且焦点清除。

---

## 预览范围与限制

- **纯虚构静态列表**：包含 3 条虚构数据库（`日常演示库`、`离线归档库`、`云端示例库`），无任何真实用户名称、地址或账号。
- **不模拟提交成功**：底部「创建」按钮（`motion_submit`）**始终保持不可提交状态（`enabled = false`）**，即使填写了名称与匹配密码也不执行创建、不写入数据库、不弹出伪造成功提示。
- **无真实业务与系统副作用**：无数据库读写、无网络请求、无文件/目录选择器、无密钥文件生成、无系统剪贴板读写；面板中的「打开」以及 WebDAV / OneDrive 按钮与列表顶部同步图标仅保留原版外观并绑定空回调。
- **可访问性与适配**：支持深浅色、`1.5x` 字体缩放（大字号下来源面板按钮与密钥文件按钮自动纵向堆叠、顶栏动态增高）、RTL 镜像、系统安全区（edge-to-edge）与 `>= 48dp` 触控热区。

---

## Intent 启动参数与 ADB 验证标签

### 启动参数（`PreviewActivity`）

| Extra | 类型 | 可选值 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `mode` | `String` | `create-motion` | 直接进入新建 KeePass 页面动效预览（无任何评审工具栏或悬浮说明） |
| `motionVariant` | `Int` | `0`（默认）\| `1` | `0`=升幕展页（`RISING_SHEET`），`1`=横轴深移（`SHARED_AXIS`） |
| `motionStart` | `String` | `manager`（默认）\| `sheet` | `manager` 从数据库列表启动；`sheet` 启动即处于存储位置底部面板展开态，便于直接录制点击「新建」 |
| `dark` | `Boolean` | `false`（默认）\| `true` | 深色 / 浅色模式 |
| `fontScale` | `Float` | `1.0`（默认，支持如 `1.5`） | 字体缩放 |
| `rtl` | `Boolean` | `false`（默认）\| `true` | RTL 镜像布局（方案 1 水平方向自动反转） |
| `reduceMotion` | `Boolean` | `false`（默认）\| `true` | 减少动画模式（立即到达稳定态） |

### 稳定 `testTag`（已启用 `testTagsAsResourceId = true`）

- 列表与底部面板：`motion_manager`、`motion_manager_back`、`motion_add`、`motion_sheet`、`motion_sheet_scrim`、`motion_create_local`、`motion_open_local`、`motion_create_webdav`、`motion_open_webdav`、`motion_create_onedrive`、`motion_open_onedrive`
- 创建表单页：`motion_form`、`motion_back`、`motion_name`、`motion_password`、`motion_password_visibility`、`motion_confirm`、`motion_keyfile_switch`、`motion_crypto_toggle`、`motion_storage_internal`、`motion_storage_external`、`motion_submit`
- 返回过渡层（仅返回动效期间存在，无文字/凭据）：`motion_veil`

### 示例 `adb` 启动命令

```bash
# 方案 0（升幕展页）· 从列表页进入完整路径
adb shell am force-stop design.monica.details.preview20261208
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode create-motion --ei motionVariant 0 --es motionStart manager --ez dark false --ef fontScale 1.0

# 方案 0（升幕展页）· 从来源面板直接开始录制
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode create-motion --ei motionVariant 0 --es motionStart sheet --ez dark false

# 方案 1（横轴深移）· 深色 + 1.5x 字号 + RTL
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode create-motion --ei motionVariant 1 --es motionStart manager --ez dark true --ef fontScale 1.5 --ez rtl true

# 减少动画验证（点击本地新建与返回均应立即落定）
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode create-motion --ei motionVariant 0 --es motionStart sheet --ez reduceMotion true
```
