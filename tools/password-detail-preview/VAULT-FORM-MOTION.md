# 新建表单与 Tiga 动效预览

本组仍为独立原生 Compose 设计，未接入正式应用。录屏对应 **KeePass 新建表单的高级加密选项**及 **MDBX 新建表单的解锁方式**，与旧 `database-expansion` 数据库列表卡片预览不同。Claude Code default 完成代表组件与页面，Codex 补齐路由、形变连续性、原版表单层次和实际验证。

## 效果与交互

- 两处展开复用现有 `DatabaseCardExpansionClock` / `DatabaseCardExpandableBody`，直接参考 `BitwardenVaultMotion.kt`：无过冲的空间弹簧驱动实测内容高度，独立表现弹簧驱动官方 MaterialShapes 形变与箭头。内容、卡片边界和后续内容一起移动；收起完成才卸载展示内容，开始收起即屏蔽其触摸和无障碍操作。展开不额外触发自动滚动。
- Tiga 保留 Sky / Multi / Power 及原紫粉、红色方向。删除档位按钮下方解释句。滑块只由一个位置动画值绘制，拖动直接更新该值；松手从当前值和速度吸附，避免先回旧档再重新移动。小范围跨档滞回避免边界抖动。
- 整张卡片的配色采用 `PaletteMotion.kt` 的 360ms FastOutSlowIn 节奏，快速换档从正在显示的颜色继续。标题图形沿 Circle → Clover4Leaf → Sunny 连续变化，中途反向保持当前形状。
- 星光由四角光芒、细小闪点及微光组成，错峰改变亮度与尺寸，仅绘制于已填充轨道内。周期 4.2 秒，内部谐波首尾连续；只在绘制阶段更新。后台与减少动画时停止；静止星光不会单独持有高刷新请求。
- 用户跨档时发出一次轻触反馈，同档点击不重复，32ms 内不排队补震。预览开关 `haptics=false` 关闭应用触觉请求。遵循现有应用的反馈通道，View 接受后不再重复提交 Vibrator 请求；物理振感仍需真机体验。
- 正常展开、拖动、吸附、换色和形变期间临时请求当前分辨率下的高刷新模式，结束恢复；遵循系统动画与省电限制。没有通过放慢默认动画来冒充流畅。

## 入口与文件

预览选择器新增两项。也可通过 Intent 启动：

```text
mode=vault-form-motion
formKind=keepass|mdbx
dark=true|false
fontScale=1|1.5|2
rtl=true|false
reduceMotion=true|false
haptics=true|false
expanded=true|false
animationScale=1
```

默认原速、折叠、允许触觉；`animationScale` 只用于慢放检查，约束在 0.5–5。`focusSection` 为保留参数，当前不触发滚动。

| 文件 | 职责 |
| --- | --- |
| `vaultmotion/VaultFormMotionScreen.kt` | 两个创建表单代表页及原版顺序的局部展示 |
| `vaultmotion/VaultFormMotionSupport.kt` | 局部展开、系统/生命周期动效策略、高刷新与触觉出口 |
| `vaultmotion/VaultTigaModeSelector.kt` | Tiga 手势、吸附、整卡配色、图形及星光 |
| `vaultmotion/VaultFormMotionConfig.kt` | 预览参数与稳定语义标签 |
| `expansion/DatabaseCardExpansionMotion.kt` | 复用旧组件，仅新增是否运动的只读属性 |
| `PreviewActivity.kt` / `chooser/ReviewChooserScreen.kt` | 独立预览入口 |

上述 Kotlin 路径均相对 `preview/src/main/java/design/monica/details/`。预览 Manifest 增加 VIBRATE，仅供此独立包触觉演示。

## 后续正式接入

优先对接 `ui/screens/KeePassDatabaseFormScreens.kt`、`MdbxVaultComponents.kt`、`MdbxTigaModeSelector.kt`；复用 `DatabaseManagementMotion.kt` / `DatabaseManagementComponents.kt` 的原有结构。MDBX 本地/WebDAV/OneDrive 新建页面共用选择器，正式接入需逐入口核验。DPI 对照为 `InterfaceScaleSettingsContent.kt` / `ui/components/MonicaSlider.kt`，配色对照为 `ui/theme/PaletteMotion.kt`，触觉继续走正式 `ui/haptic/` 的开关与强度。

只读发现：`MainActivity` 为 shared-transition 保护提供 `LocalReduceAnimations=true`，而用户局部动效偏好单独由 `LocalExpansionAnimationsEnabled` 提供；当前数据库展开和 Tiga 同时依赖前者。主会话应解耦局部动效策略，**不要直接撤销全局共享过渡保护**。这是源码发现，本轮没有改生产门控或复现完整正式页面调用链。

示例中的 KDF 数值与存储位置是静态展示，创建按钮禁用；不是新版参数、校验器或新业务流程。正式接入保留真实字段、选择器、解锁方式可用性、KDF/加密参数、来源/锁定校验和创建回调，只替换表现。预览不连接任何数据库、文件选择、网络或保存。

验收与局限见 `VERIFICATION-VAULT-FORM-MOTION.md`。本地图库为 `http://127.0.0.1:8793/index.html`，截图录像仅本地留存。
