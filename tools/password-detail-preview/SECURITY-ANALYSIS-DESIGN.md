# Monica Android 安全分析设计预览

独立原生 Compose 预览，使用合成统计。它不打开密码库、不扫描密码、不改变正式应用的分析、Plus 或数据访问规则。

## 页面与动效

- 顶栏用标准返回和刷新图标按钮。分析范围用一行可横滑的选择项，数量与名称同行；选中项用实色填充和勾选区分，并滚入可见区域。得分、强度图和问题清单跟随同一个范围。
- 安全得分使用实色的 Material 3 Expressive 徽章。分析时徽章在原位反复变形，旁边提示正在分析；结束后过渡到对应得分的静止轮廓。分析不再插入独立面板或进度条。空库没有得分，以同一个形状包住盾牌，失败还可重试。
- 密码强度分布使用一组紧凑条目，直接显示四档名称、数量和占比。零值仍可读，选中可再次点击取消；不再以横条重复呈现分布。
- 泄露密码、重复密码、未启用 2FA、可用通行密钥和重复 URL 保留为可点击的同组条目。对重复项同时显示组数和条目数。预览的详情只演示合成汇总和返回，不显示密码字段。
- 系统动画缩放为零或启动时设置 `reduceMotion=true` 时，徽章在分析期间保持静止，分布和选择状态直接更新。正文支持中文、英文、深浅色和 RTL。

## 运行与接入边界

构建本目录的 `:preview:assembleDebug` 后，在已有测试设备上运行：

```sh
adb shell am start -n design.monica.details.preview20261208/design.monica.details.securityanalysis.SecurityAnalysisPreviewActivity
```

在启动命令后可加 `--ez dark true`、`--ef fontScale 1.5`、`--ei densityDpi 540`、`--es language en --ez rtl true`。用 `--es scenario empty`、`error`、`loading` 或 `motion` 检查空库、失败、分析中和自动演示的范围过渡。

设计由 `SecurityAnalysisDesign` 接收已聚合的结果与现有操作回调。未来接入时保留正式 `SecurityAnalysisData` 的受影响记录去重、范围身份、分析和问题详情入口。预览 Activity、示例计数以及定时演示不进入正式应用。

## 原生验证

使用原生 MuMu 画面核对浅色、深色、大字号和窄屏，分别录制系统启用与关闭动画时的分析状态。所有数据均为独立预览的合成统计。
