# Monica Android 1.0.333 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- 关闭截图保护时，设置中的盾牌和状态说明会显示随主题变化的柔和红色；切换时平滑过渡，开启“减少动画”时立即变色。

- 密码库概览和库内列表可以用账号备注查找密码，同一项目里其他账号的备注也能搜到。补齐库内列表的账单地址备注、回收站的账号备注，以及笔记页与正文分开保存的备注。

- 从 Google 等密码管理器导入通行密钥时，可以选本地库、KeePass 或 MDBX。完整的 PRF（hmac-secret）、credBlob 和 largeBlob 随凭据保存，再通过系统凭据交换导出时保留原字节。选择 Bitwarden 时会明确跳过带这类数据的通行密钥，同批其他可用凭据仍可导入。
- Monica 作为发送方时，即使应用进程尚未启动，也能验证来自系统选择器的接收方；导出仍需解锁并确认。
- 客户端请求 PRF 时，Monica 在用户验证和来源校验后用原凭据计算结果，可继续解开网站迁移前加密的数据。材料不完整或算法不支持的 PRF 凭据和支付凭据会跳过；largeBlob 仍仅读。

## English

- When screenshot protection is off, its shield and status text use a subtle red suited to the current theme. Colors transition smoothly on toggle, or change immediately with reduced animations.

- Search the vault overview or item list by account remarks, including remarks on another account in the same project. Search also finds billing address remarks in the vault list, account remarks in the recycle bin, and imported remarks stored separately from a note’s body.

- When importing passkeys from Google or another password manager, choose Local, KeePass or MDBX to retain supported PRF, credBlob and largeBlob data. Credential exchange exports preserve the original bytes. Selecting Bitwarden skips those passkeys and still imports other eligible credentials.
- Monica can verify a recipient selected in the system picker even when its own process starts cold. Export still requires authentication and confirmation.
- When a client requests PRF, Monica verifies the user and caller origin and uses the original credential secret, so sites can decrypt previously encrypted data. Incomplete or unsupported PRF material and payment credentials are skipped; largeBlob remains read-only.
