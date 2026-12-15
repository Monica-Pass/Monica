# Monica 的 MDBX 客户端文档

[English](README.en.md) · [接入指南](CLIENT_INTEGRATION_GUIDE.zh-CN.md) · [跨端存储契约](../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md)

在 Monica 里加功能，从[接入指南](CLIENT_INTEGRATION_GUIDE.zh-CN.md)按任务找仓储、会话、生成绑定和验证入口。修改对象类型或字段，先查跨端契约中的既有编码和保留要求。升级引擎时，分别核对两版 Android 的源码、补丁、绑定和实际装载的库。

这里是客户端文档目录。Rust 工作区、格式规范与通用示例由 [Monica-Pass/Mdbx](https://github.com/Monica-Pass/Mdbx) 维护。开发新客户端参阅[通用接入与支持等级](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/CLIENT_INTEGRATION_GUIDE.zh-CN.md)；Cargo 命令在引擎仓库执行。旧 SQL、产品设计和任务拆分见[资料索引](docs/README.zh-CN.md)。

**4ever And 4ever，4ever Monica**：新版负责读取、保留和升级旧数据。无法安全解释或无损写回时，保留原件并限制操作。
