# Monica 的 MDBX 维护规则

[English](00-agent-rules.md) · [资料索引](README.zh-CN.md) · [接入指南](../CLIENT_INTEGRATION_GUIDE.zh-CN.md)

1. 先确认目标客户端、构建变体和来源。按[跨端契约](../../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md)核对数据语义，按目标提交的仓储、绑定、运行库和测试判断可用性。早期计划和初版 SQL 只供追溯。
2. 通过现有仓储操作原库。遵守 Tiga 授权、来源与修订检查；锁定、切库和取消后丢弃迟到结果。旧数据、未知字段、稳定 ID、附件、历史与删除证据必须保留。无法保证无损时限制写入。
3. 分清本地提交、缓存投影和远端发布。用合成数据验证重开、失败和恢复，分别记录源码核对、实际执行和未验证项。改动接口时一起更新示例、版本差异及验收入口。

引擎自身的维护规则见[上游文档](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/00-agent-rules.zh-CN.md)。
