# Monica Android 1.0.333 · Hanekawa Tsubasa

状态 / Status: 未发布 / Unreleased

## 中文

- 密码库概览和库内列表可以用账号备注查找密码，同一项目里其他账号的备注也能搜到。补齐库内列表的账单地址备注、回收站的账号备注，以及笔记页与正文分开保存的备注。

- 从 Google 等密码管理器导入通行密钥时，可以选本地库、KeePass 或 MDBX。支持的 credBlob 和 largeBlob 随凭据保存，再通过系统凭据交换导出时保留原字节。选择 Bitwarden 时会明确跳过带这类数据的通行密钥，同批其他可用凭据仍可导入。
- 登录时仅在客户端转发读取请求、用户完成验证且来源通过校验后返回附加数据。暂不支持写入 largeBlob，未实现的 PRF 和支付扩展仍会跳过。

## English

- Search the vault overview or item list by account remarks, including remarks on another account in the same project. Search also finds billing address remarks in the vault list, account remarks in the recycle bin, and imported remarks stored separately from a note’s body.

- When importing passkeys from Google or another password manager, choose Local, KeePass or MDBX to retain supported credBlob and largeBlob data. Credential exchange exports preserve the original bytes. Selecting Bitwarden skips those passkeys and still imports other eligible credentials.
- Blob reads require a client that forwards the extension request, user verification and a verified caller origin. Updating largeBlob is not supported; PRF and payment credentials still cannot be imported.
