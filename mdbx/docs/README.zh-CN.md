# MDBX 资料索引

[English](README.md) · [维护规则](00-agent-rules.zh-CN.md)

## 按任务查找

| 要做的事 | 入口 |
| --- | --- |
| 接手 Monica Android 功能 | [客户端指南](../CLIENT_INTEGRATION_GUIDE.zh-CN.md)、[跨端字段与存储契约](../../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md) |
| 开发新客户端 | [通用流程与支持等级](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/CLIENT_INTEGRATION_GUIDE.zh-CN.md)、[UniFFI 参考](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/crates/mdbx-ffi/README.zh-CN.md) |
| 升级格式或引擎 | [兼容与迁移](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/09-mdbx2-compatibility.zh-CN.md)、[Android 接口与打包](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/android/MDBX2_ANDROID_INTEGRATION.zh-CN.md) |
| 查授权、同步、历史和扩展 | [上游规范与实现索引](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/README.zh-CN.md) |

上游链接固定在文档修订 `8933dc8`，便于复查。更新时对照[上游最新索引](https://github.com/Monica-Pass/Mdbx/blob/master/docs/README.zh-CN.md)与所用构建，重新验证差异，再更新链接。

## 历史资料

本目录的 [01 产品](01-product-spec.zh-CN.md)、[02 存储与同步](02-storage-sync-spec.zh-CN.md)、[03 安全](03-security-spec.zh-CN.md)是早期副本。04–08 记录旧路线图、文档组织、[初版 SQL](06-sqlite-schema-v1.zh-CN.md)、任务拆分和阶段计划。11 是 [CLI 设计](11-monica-pass-cli-development.zh-CN.md)。保留这些原文是为了追溯设计，不能照搬 DDL、任务顺序或当时的完成状态。
