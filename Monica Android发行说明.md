# Monica Android 1.0.334 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- **Bitwarden 异常字段兼容**：登录项目存在无法解密的自定义字段时，继续同步通过校验的可读内容，保留原始密文和已有本地字段，并在同步问题中提示。此类可读内容已同步的提醒不计入同步队列失败数；诊断日志区分真实下载失败与字段异常提醒。异常字段恢复前暂停该项目的编辑上传，避免不完整数据覆盖远端；核心字段和密钥仍严格校验。

- **WebDAV 备份目录**：支持关闭子目录、直接使用服务器地址，或自定义子目录名称；保留旧配置的默认目录。修正特殊字符转义、IPv6 地址和自定义目录大小写识别，避免备份写入错误位置。

- **备份页面体验**：WebDAV 和共用备份页面适配宽屏分栏与手机布局；使用 M3E 色块分组、形状与弹簧反馈，收紧输入区域和主操作按钮，并优化大字号与从右到左语言显示。

## English

- **Bitwarden unreadable custom fields**: Sync authenticated readable login content while retaining the complete encrypted source and existing local fields. Partial-field download warnings remain visible without increasing the queue failure count; diagnostics distinguish real download failures from field warnings. Defer edits to affected records until their custom fields are readable, preventing incomplete projections from overwriting the server. Core fields and keys remain strictly authenticated.
- **WebDAV backup directory**: Save directly at the server URL or choose a custom subfolder. Existing configurations retain the default directory. Preserve encoded path segments and IPv6 addresses, and distinguish custom folder names by case to avoid writing to the wrong location.
- **Backup page experience**: WebDAV and shared backup pages adapt to wide two-pane and phone layouts, with M3E tonal groups, expressive shapes and spring feedback, proportionate fields and primary actions, and improved large-text and right-to-left layouts.
