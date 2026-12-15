# MDBX references

[简体中文](README.zh-CN.md) · [Maintenance rules](00-agent-rules.md)

## Find the right reference

| Task | Start here |
| --- | --- |
| Work on Monica Android | [Client guide](../CLIENT_INTEGRATION_GUIDE.md), [cross-client storage contract (Chinese)](../../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md) |
| Build a new client | [Workflow and support levels](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/CLIENT_INTEGRATION_GUIDE.md), [UniFFI reference](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/crates/mdbx-ffi/README.md) |
| Upgrade a file or runtime | [Compatibility and migration](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/09-mdbx2-compatibility.md), [Android APIs and packaging (Chinese)](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/android/MDBX2_ANDROID_INTEGRATION.zh-CN.md) |
| Check authorization, sync, history or extensions | [Upstream specifications and implementation index](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/README.md) |

References are pinned to documentation revision `8933dc8`. When updating them, compare the [latest upstream index](https://github.com/Monica-Pass/Mdbx/blob/master/docs/README.md) with the selected build and verify the differences.

## Historical material

The local copies of [01 product](01-product-spec.md), [02 storage and sync](02-storage-sync-spec.md) and [03 security](03-security-spec.md) describe early designs. Documents 04–08 cover the original roadmap, document structure, [initial SQL](06-sqlite-schema-v1.zh-CN.md), task breakdown and milestones. Document 11 is a [CLI design](11-monica-pass-cli-development.zh-CN.md). Keep these for context. Their DDL, task order and completion claims do not describe the current build.
