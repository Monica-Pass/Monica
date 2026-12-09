# Monica Android 安全分析设计预览

独立原生 Compose 预览，使用合成统计。它不打开密码库、不扫描密码、不改变正式应用的分析、Plus 或数据访问规则。

## 页面与动效

- 分析范围放在最前面：用一行可横滑的实色选择项显示范围和记录数。选中项会滚入可见区域，分数、强度图和问题清单跟随同一个范围。
- 安全得分用小块实色数字显示，旁边说明状态和涉及的去重记录数。无数据时提示切换范围或开始分析，不显示满分。分析中与失败各有独立状态。
- 密码强度分布以一条实色比例带展示。图例只保留四档名称、数量和占比，无独立卡片；零值仍在图例显示，色带不分配色块。Android 12 及以上仅在色带背后使用很淡的高斯模糊，色带和文字均无渐变。首次展示时展开色带；切库或刷新后的统计变化从当前宽度平滑过渡。点图或图例只强调对应段，点同一档还原，页面不移动。
- 泄露密码、重复密码、未启用 2FA、可用通行密钥和重复 URL 保留为可点击的同组条目。对重复项同时显示组数和条目数。预览的详情只演示合成汇总和返回，不显示密码字段。
- 系统动画缩放为零或启动时设置 `reduceMotion=true` 时，图表直接落到最终几何位置。正文支持中文、英文、深浅色和 RTL。

## 运行与接入边界

构建本目录的 `:preview:assembleDebug` 后，在已有测试设备上运行：

```sh
adb shell am start -n design.monica.details.preview20261208/design.monica.details.securityanalysis.SecurityAnalysisPreviewActivity
```

在启动命令后可加 `--ez dark true`、`--ef fontScale 1.5`、`--ei densityDpi 540`、`--es language en --ez rtl true`。用 `--es scenario empty`、`error`、`loading` 或 `motion` 检查空库、失败、分析中和自动演示的范围过渡。

设计由 `SecurityAnalysisDesign` 接收已聚合的结果与现有操作回调。未来接入时保留正式 `SecurityAnalysisData` 的受影响记录去重、范围身份、分析和问题详情入口。预览 Activity、示例计数以及定时演示不进入正式应用。

## 原生验证

使用原生 MuMu 画面核对浅色、深色、大字号和窄屏，截帧验证系统开、关动画时的色带变化。所有数据均为独立预览的合成统计。
