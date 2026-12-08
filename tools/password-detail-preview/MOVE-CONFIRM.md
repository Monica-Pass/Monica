# Monica 跨库移动 / 复制前确认（独立 Compose 预览）

本目录 `design.monica.details.moveconfirm` 为跨库移动前确认弹窗的独立 Material 3 Expressive 原生 Compose 预览，**尚未接入正式应用**。

> **重要定位**：弹窗中的「保留为兼容数据」属于**兼容保存设计提案（待业务实现）**。现有后端尚无通用兼容字段/扩展数据写入能力，本预览仅用于验证视觉、文案与交互，不实现真实 Gate、复制、移动、删除或兼容数据编码。

## 设计重构要点

1. **消除卡片套卡片与信息重复**
   - 浅色模式弹窗容器采用干净的 `surface`（深色模式采用 `surfaceContainerHigh`），内部只保留一层轻量凹陷色块（`surfaceContainerLow` / `surfaceContainer`），彻底去掉“灰底白卡 + 图标方盒 + 灰底胶囊”的多层嵌套。
   - 顶部改用紧凑横向排布：`40.dp` 官方 M3E `MaterialShapes.Clover4Leaf` 图标锚点紧邻 `titleLarge` 标题“选择保留方式”与摘要“N 个条目需要兼容保存。”。
   - **单条场景精简**：当 `degradedEntryCount == 1` 且无溢出明细时，直接在单个色块中展示一次条目标题与紧凑内容类型胶囊，不再重复标题三遍、不再重复列出类型、不提供多余的展开按钮。
   - **多条场景合一**：内容类型计数行与“查看受影响明细 · N 项”整合在同一色块内，行内直接呈现图标 + 名称 + 等宽数字计数（如 `3 项`），展开明细就在同一容器底部平滑延展。
2. **新增「保留为兼容数据」选项与语义切换**
   - 选项以原生 M3 `Switch` 整行呈现（`move_confirm_preserve`），文案克制为标题“保留为兼容数据”与一句说明“供 Monica 还原，其他客户端可能无法识别”，在预览假设能力下默认开启。
   - **开启（默认）**：顶部锚点与主按钮呈 `primary` 语境，确认文案为“保留并移动”，底部说明为“移动后将删除来源中的原条目。”
   - **关闭（改为舍弃）**：顶部锚点平滑切换为 `errorContainer` + 警示图标，底部后果提示切换为 `error` 警示语“以上内容不会进入目标库，且会删除来源中的原条目。”，确认按钮切换为 `error` 实心按钮“仍要移动”，确保用户明确知晓内容不会进入目标且来源原条目会被删除。
3. **单一滚动区、平滑展开与同尺寸底部按钮**
   - 整个主体保持单一垂直滚动区（`move_confirm_scroll`），无嵌套列表；`SmoothHeightReveal` 通过单一 `updateTransition` 驱动高度、透明度和箭头旋转，中途反转连续自然，`reduceMotion` 或系统关闭动画时即时切换。
   - 底部两个操作按钮（`FilledTonalButton` “取消”与 `Button` “保留并移动” / “仍要移动”）通过 `EqualSizeActionButtons` 保持严格同宽同高（最小 `48.dp`）：常规宽度下并排呈现，窄屏或大字号（`1.5×` / `2.0×`）自动切换为等宽等高纵向堆叠，极短窗口下后果说明自动并入滚动体末尾，保证按钮始终可达。
   - `BasicAlertDialog` 内部显式通过 `CompositionLocalProvider(LocalDensity provides capturedDensity, LocalLayoutDirection provides capturedLayoutDirection)` 透传宿主缩放与 RTL 设置，`scrollState`、开关与展开状态均按 `promptKey` 重置。

## 业务边界与未来后端前提

1. **回调与状态严格隔离**
   - `MoveDegradationConfirmDialog` 将提案确认与舍弃确认拆分为两个独立回调：`onConfirmPreserveProposal`（保留并移动）与 `onConfirmDiscard`（仍要移动）。
   - 预览宿主（`MoveConfirmPreviewHost`，位于弹窗外）明确标注“兼容保存设计提案 · 待业务实现”，并以独立结果态区分两者：**不得将兼容保留选择映射为现有丢弃确认（`onConfirm = true`）**，现有“不支持即丢弃”的门控/报告也不能直接批准新的兼容保存方式。
2. **未来仅在满足安全与完整读回前提时开放该选项**
   - 只有当目标数据库格式**存在可用且安全的承载位置**、**支持完整编码**并经**验证读回一致**时，未来业务层才可向用户开放「保留为兼容数据」选项。
   - **来源条目变化、数据库已锁定、内容不可读、以及引用/绑定关系无法保留等阻断条件仍必须硬阻断**，绝不得通过该选项或确认弹窗强制绕过。
   - 对于不支持兼容承载的目标格式，不存在通用的“保证全部保留”承诺。
3. **信息披露与生命周期边界**
   - 展示内容仍只包含去重条目数、内容类型、影响项计数与最多 8 行 `(条目标题, 内容类型)` 明细，不展示任何密码、Token、备注等秘密。
   - `roleCounts.count` 表示受影响的记录/项数，不是单个条目的历史密码版本数；模型不携带 `entryId`，UI 绝不按标题合并同名条目，也不虚构“查看全部”入口；长无空格标题完整换行，空标题回退“未命名条目” / “Untitled entry”。
   - 返回键、点击外部与取消按钮统一关闭整个弹窗并保留原条目；宿主锁定或销毁时经 `DisposableEffect(promptKey)` 立即取消并卸载，不滞留条目标题。

## 静态场景夹具

`MoveConfirmFixtures` 保留 5 组无秘密合成夹具，全部满足 `roleCounts.sumOf { it.count } == detailLines.size + overflowCount`：

| `moveScenario` | 去重条目数 | 影响项总数 | 展示明细 / 溢出 | 呈现方式 | 验证重点 |
| --- | ---: | ---: | ---: | --- | --- |
| `single` | 1 | 2 | 2 / 0 | 单条直显（无展开按钮） | 标题与类型各只出现一次、紧凑简洁 |
| `multi` | 3 | 5 | 5 / 0 | 默认收起 | 多条汇总、同条目多行明细、条目数与项数区分 |
| `overflow` | 14 | 19 | 8 / 11 | 默认收起 | 8 行封顶、“另有 11 项明细未显示”、同名不合并、空标题回退 |
| `long` | 4 | 5 | 5 / 0 | 默认收起 | 4 个不同条目，无空格长 URL/标识符/长中文完整折行 |
| `many` | 9 | 19 | 8 / 11 | 默认收起 | 9 类内容（含 `Info` 回退图标）、单滚动区与按钮可达 |

## 启动参数与稳定 `testTagsAsResourceId`

通过 `PreviewActivity` 直接启动（或从 Chooser 分别进入移动、复制的预览）：

- `mode`: `move-confirm`（移动）或 `copy-confirm`（复制）
- `moveScenario`: `single` | `multi` | `overflow` | `long` | `many`（默认 `multi`）
- `expanded`: `Boolean`（多条场景默认 `false`；单条场景直显标题与类型，无折叠区）
- `preserveCompat`: `Boolean`（可选，默认 `true`，用于直接预览开启/关闭兼容保存状态）
- `autoOpen`: `Boolean`（默认 `true`）
- `lang`: `zh` | `en`（默认 `zh`）
- 公共环境参数：`dark`、`fontScale`、`rtl`、`reduceMotion`

示例命令：

```bash
adb shell am start -n design.monica.details.preview20261208/design.monica.details.PreviewActivity \
  --es mode move-confirm --es moveScenario multi --es lang zh
```

稳定 `testTagsAsResourceId`：

- 核心标签：`move_confirm_dialog`、`move_confirm_scroll`、`move_confirm_expand`（多条/溢出场景）、`move_confirm_preserve`、`move_confirm_cancel`、`move_confirm_proceed`、`move_confirm_reopen`、`move_confirm_result`
- 内容与状态标签：`move_confirm_title`、`move_confirm_message`、`move_confirm_single_title`、`move_confirm_role_<roleKey>`、`move_confirm_role_count_<roleKey>`、`move_confirm_details`、`move_confirm_detail_<index>`、`move_confirm_overflow`、`move_confirm_consequence`
- 宿主与入口标签：`move_confirm_host`、`move_confirm_scenario_<key>`、`move_confirm_lang_<key>`、`move_confirm_simulate_lock`、`chooser_move_confirm`、`chooser_copy_confirm`。弹窗内部两种操作共用相同标签。

## 后续接入位置与已核对的限制

正式 UI 的主接入文件仍为 `MappingDegradationConfirmDialog.kt`；`MappingDegradationSummary.kt` 负责展示数量与前 8 项明细；中英文 `strings_entry_mapping.xml` 负责自然文案及复数。现有 `MappingDegradationGate.kt` 本次未改。预览宿主、静态模型与调试控制不应复制到生产。

只读映射代码中的 `Notice` 同时覆盖无通道与当前路径未写入，不等于目标格式永远无法承载。例如 KeePass 当前跨库路径未写入 history，Bitwarden 已有部分 monica_* 系统字段。因此未来实现应先寻找原生保存能力，再考虑兼容承载，不能一律塞进普通文本字段。目标格式和写入路径应提供具体能力；兼容载荷需要完整、版本明确、保持保护属性，且可由目标库独立读回，不能依赖来源本地密文或旧引用。其他客户端编辑、同步或导出可能不保留扩展，不能承诺所有客户端都能还原。

新增保留方案不能只替换 UI 并继续返回现有 Boolean true，需要主会话单独实现保存计划、明确的新决定、写入及读回验证、源版本核对。方案、损失或目标改变必须重新确认；锁定、来源变更、不可读、无法保留引用关系仍然阻断。

推荐中文：标题“选择保留方式”；开关“保留为兼容数据”；说明“供 Monica 还原，其他客户端可能无法识别”；开启后“保留并移动”，关闭后“仍要移动”。取消按钮显示“取消”，无障碍名称仍为“取消并保留原条目”。后果句明确来源原条目会被删除；关闭兼容保存时另说明以上内容不会进入目标库。

## 明细展开动效补充

用户要求参照 Bitwarden 设置卡片连续展开。明细高度改用 `BitwardenVaultMotion.kt` 的空间弹簧参数（damping=1、stiffness=410、visibilityThreshold=0.001），取代用于淡入淡出的 effects spec。`BasicAlertDialog` 保持固定全屏窗口，Compose 在安全区内居中布置实际卡片；外层卡片、下方兼容保留选项和按钮随着同一份内容高度变化，避免 Android 窗口另行重新居中。没有给外层再叠加独立高度动画。

深浅色连续展开/收起录像已检查中间帧，补测点外部、返回、点内部、2倍字体、320dp/RTL与减少动画，共6组通过。默认显示、回调与兼容保留提案的业务定位不变。

## 复制前确认的独立入口

复制与移动共用操作前确认、受影响明细、兼容保留开关和关闭行为。复制弹窗使用复制图标与单独文案：开关开启为「保留并复制」，关闭为「仍要复制」。两种选择均明确来源条目保留；关闭时，显示哪些内容不会写入目标副本。预览反馈只记录用户选择。

正式复制目前按目标映射已有通道写入。接入时要在创建副本前展示已核对的计划和影响；来源始终保留，也不得把复制通过移动的删除流程实现。**移动和复制的「保留为兼容数据」都要接入真实的目标保存能力**；本工程目前只验证开关和两个决定回调。详见 [接入交接](DESIGN-HANDOFF.md)。
