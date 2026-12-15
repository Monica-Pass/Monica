# Maintaining the Monica MDBX client

[简体中文](00-agent-rules.zh-CN.md) · [Index](README.md) · [Integration guide](../CLIENT_INTEGRATION_GUIDE.md)

1. Identify the client, build variant and source. Use the [cross-client contract](../../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md) for data semantics and the target repository, bindings, runtime and tests for availability. Early plans and SQL are historical references.
2. Use the existing repository to operate on the vault. Enforce Tiga authorization, source identity and revision checks. Discard late results after lock, source changes or cancellation. Preserve legacy data, unknown fields, stable IDs, attachments, history and deletion evidence. Restrict writes when lossless handling is uncertain.
3. Distinguish local commit, cache projection and remote publication. Test reopen, failure and recovery with synthetic data. Report source checks, actual runs and unverified cases separately. Update examples, version differences and acceptance checks with interface changes.

See the [upstream rules](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/00-agent-rules.md) for engine development.
