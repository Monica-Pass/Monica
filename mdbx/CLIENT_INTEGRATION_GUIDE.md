# Integrating MDBX in Monica

[简体中文](CLIENT_INTEGRATION_GUIDE.zh-CN.md) · [Cross-client contract (Chinese)](../docs/storage/MDBX-CROSS-CLIENT-CONTRACT.zh-CN.md) · [New clients: create through reopen](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/CLIENT_INTEGRATION_GUIDE.md) · [Upstream Android examples](https://github.com/Monica-Pass/Mdbx/blob/8933dc84224c11c43e97ed58e6ea05247ab39a32/docs/android/README.md)

For a change in the existing app, start with the table below. For a separate client, choose a read-only, editing, sync or full management scope in the upstream guide. Use the cross-client contract for shared data semantics.

## Find the implementation

| Task | Trace | What to verify |
| --- | --- | --- |
| Select or upgrade | [MdbxRepositoryRouter](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxRepositoryRouter.kt).repositoryFor → [Mdbx2Repository](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt) | The app record ID selects the source. RUST_MDBX2 routes to Rust. KOTLIN_MDBX1 rejects normal operations here; upgrade through management. |
| Browse, reveal or autofill | [Mdbx2VaultSessionExecutor](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2VaultSessionExecutor.kt) → `withNativeReadVault` / `withAutofillReadVault` | Start with summaries. Authorize disclosure for the selected entry. Autofill has its own request scope. Never retain a borrowed handle beyond its callback. |
| Edit a password or custom field | [MdbxPasswordEditor](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditor.kt) → [MdbxPasswordEditorPayload](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxPasswordEditorPayload.kt) | Trace begin, load and saveChecked. Edit the original object and retain unknown members, protection flags and references. |
| Batch changes | [MdbxNativeManagerBatch](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeManagerBatch.kt) / [MdbxNativeTreeTransfer](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeTreeTransfer.kt) → [MdbxNativeOperation](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxNativeOperation.kt) | Check the actual path. Tree copies, moves within a vault and transfers between vaults have different commit boundaries. |
| History and diffs | [MdbxManagerScreen](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/ui/screens/MdbxManagerScreen.kt) → [MdbxViewModel](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/viewmodel/MdbxViewModel.kt) → `listDeltaHistory` / `listCommitDiff` | Trace showDeltaHistory, showCommitDiff and cache invalidation. |
| Sync and publication | [Mdbx2RemoteSyncCoordinator](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2RemoteSyncCoordinator.kt) / [Mdbx2SyncEngine](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2SyncEngine.kt) / [MdbxExternalPublicationQueue](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxExternalPublicationQueue.kt) | Distinguish incremental sync from publication of an external working copy. Check receipts and pending state after a failure. |

## Establish which APIs are available

1. [MDBX3_RUNTIME_PROVENANCE.json](../Monica%20for%20Android/mdbx-engine/MDBX3_RUNTIME_PROVENANCE.json) → [source manifest](../Monica%20for%20Android/mdbx-engine/NATIVE_INTEGRATION_332_SOURCE_MANIFEST.json) → [build.gradle](../Monica%20for%20Android/mdbx-engine/build.gradle) → [mdbx_ffi.kt](../Monica%20for%20Android/mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt). Record the base commit, patches, binding hash and native hash for each target ABI. Check the standard and F-Droid builds separately.
2. [Mdbx2NativeRuntime](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/Mdbx2NativeRuntime.kt).ensureLoaded() loads the library. In tests inspect `mdbxRuntimeManifest()` and `mdbxBuildCapabilityManifest()`. MDBX3 is the runtime and MDBX-2 is the file format. A commit-history capability or matching UniFFI contract version alone does not prove a method is callable.
3. This comparison covers [Monica b788e48](https://github.com/Monica-Pass/Monica/tree/b788e48b2d68c73299985048491ea35850a11bbb/Monica%20for%20Android) and [MDBX a026c02](https://github.com/Monica-Pass/Mdbx/tree/a026c0269e9305621d46c2ba13a4afcb58a196f6) sources. Upstream docs are pinned at 8933dc8. Recheck differences in both directions and test loading and invocation after every upgrade.

| Feature | Monica Kotlin bindings at this revision |
| --- | --- |
| Raw history and previews | `listCommitHistory`, `listCommitHistoryV2`, `listCommitDiff` |
| Upstream only: port exports and regenerate bindings before use | `listHistoryActivity`, `listHistoryGroups`, `describeCommit`, `listObjectHistory`, `compareEntryRevisions`, `restoreEntryContent`, `executeGroupedWriteOperation`, `groupedOperationId` are absent |
| Downstream APIs to preserve when replacing the library | `getVaultRevision`, `executeGuardedNativeOperationReported`, `executeGuardedExternalNativeOperationReported`, `restoreCompleteBackup` |

Run these commands from `Monica for Android/` to find existing declarations. The second search has no matches at this baseline. If that changes, check signatures, DTOs and the packaged library.

```powershell
rg -n 'fun .?(getVaultRevision|executeGuardedNativeOperationReported|listCommitHistory|restoreCompleteBackup).?\(' mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt
rg -n 'fun .?(listHistoryActivity|listHistoryGroups|describeCommit|listObjectHistory|compareEntryRevisions|restoreEntryContent|executeGroupedWriteOperation|groupedOperationId).?\(' mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt
```

On Windows, if the binding SHA-256 differs, inspect line endings with `git ls-files --eol mdbx-engine/src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt`. The manifest at this baseline records LF text. Compare the committed bytes and the checkout separately to establish whether CRLF is the only difference. Resolve any remaining mismatch before proceeding. Always hash native binaries byte for byte.

## Open an existing vault

Preflight with `inspectVaultMigration`. Stop writes for an uninitialized file, a newer unsupported format or unknown critical extensions. Obtain confirmation, use the engine to archive the original, verify the database and separately retained external Blobs, then run the app's upgrade flow and reopen. Ordinary `openVault` can perform maintenance before password verification. Do not probe or preview the original this way. A single database backup, a snapshot and `exportCompleteBackup` cover different data.

Keep the app's `databaseId`, the vault's `vault.info().vaultId`, and the internal `collectionId` and `objectId` distinct. Preserve native IDs and folder mappings. Offer Sky, Multi and Power only. Report Glitter as unsupported and preserve the vault. On key or authentication failure keep ciphertext and configuration for recovery. Preview is read-only. Revoke disclosure on lock, backgrounding, cancellation or vault switch and recheck authorization before publishing late results.

## Example: the process stops during a password save

1. Retain source, entry baseline and original JSON in the edit session. Choose an adapter by type and payload version. Preserve unknown members, exact numbers and the distinction between missing and null. Restrict edits when lossless handling is uncertain. Respect `requireRoomMirrorAllowed` for Room projections.
2. Trace `withMutatingVault`, session checks and the source lease in `saveChecked`. Capture `getVaultRevision()` before reading data used to build commands and recheck the baseline. Recover any existing [MdbxOperationJournal](../Monica%20for%20Android/app/src/main/java/takagi/ru/monica/repository/MdbxOperationJournal.kt) entry first. For new work persist the operation ID, request and command digests, targets and revision information. Mark entry into native code durably before invoking it.
3. Submit through `commitNativeOperation`. Handle typed outcomes, never infer success from error text. Generic `executeWriteOperation` lacks the expected revision and cannot replace this guarded path.

| Outcome | Next step |
| --- | --- |
| `Committed` | Read the native result before updating projections. After external working copy handling, `journal.finish` checks `getOperationReceipt` on the original source, projects again and rechecks authorization before completion |
| `NotApplied` or `RevisionConflict` | Let the journal handle a confirmed rejection. On conflict reload, compare and reconfirm before editing the new revision |
| `Unknown`, crash or receipt not yet visible | Preserve the entered intent. Check source and vault identity. Read back if a receipt exists. Without one, retry with the original ID only if request, revision, targets and commands still match. Otherwise stop and retain recovery state |
| Committed locally, publication failed | Keep pending state, resume publication and check remote revision. Do not recreate objects or report sync success |

## Batches, history and recovery

- Within one vault prefer one atomic batch when it fits. Check command, byte and attachment limits. Reject oversize requests that must succeed together. If partial completion is allowed, persist each part's identity, progress and receipt. Tree transfers can commit per node. For cross-vault moves verify destination objects, attachments and references before acting on the original against its source revision. Report partial success.
- `listDeltaHistory` loads at most 100 items per `listCommitHistory` page and 120 in total. To show older results pass the cursor through repository, ViewModel and UI. Deduplicate by commit ID. Walking parents from branch HEAD alone can miss other object revisions. Activity grouping changes neither commit identity nor rollback scope.
- Treat `listCommitDiff` previews as sensitive. Keep them out of logs, persistent lists and saved state. Paths derived from the current directory tree do not establish historical locations. Distinguish field names and truncated previews from complete revisions. Mark missing evidence as unavailable.
- Example: a present `password_plain` wins even when empty. Only an absent key invokes legacy `password` decoding. Restoring the latter alone may leave the displayed password unchanged. Check `custom_fields` and `customFields` too. Before exposing upstream restore verify mapping, device authorization, current entry head and app revision guards. Reopen and check the displayed value, untouched fields, location and attachments.
- Persist paired checkpoints for segmented sync as specified in the cross-client contract. Confirm referenced Blobs before acknowledgment. Missing segments, authentication failures and revision conflicts cannot count as success. Check providers separately for each build. F-Droid excludes OneDrive.

## Verify the affected behavior

Run from the standard Android project root with JDK 17 and synthetic data. Connect only one dedicated test device for instrumentation. For x86_64 add `-PincludeX86TestAbi`.

```powershell
./gradlew.bat :app:testDebugUnitTest --tests '*MdbxPasswordEditorPayloadTest'
./gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=takagi.ru.monica.repository.MdbxPasswordEditorInstrumentedTest'
```

| Existing tests | Additional cases to verify as needed |
| --- | --- |
| [Mdbx2MigrationInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2MigrationInstrumentedTest.kt), [MdbxCompleteBackupTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxCompleteBackupTest.kt) | Declined upgrade, failed backup, reopen and read external attachments after restore |
| [MdbxPasswordEditorPayloadTest](../Monica%20for%20Android/app/src/test/java/takagi/ru/monica/repository/MdbxPasswordEditorPayloadTest.kt), [MdbxPasswordEditorInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxPasswordEditorInstrumentedTest.kt), [Mdbx2UnknownTypeInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2UnknownTypeInstrumentedTest.kt) | Both password keys, explicit empty value, unknown large integer round trip, late results after lock, concurrent edits |
| [MdbxProcessRecoveryInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/MdbxProcessRecoveryInstrumentedTest.kt), [Mdbx2ExternalPublicationInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2ExternalPublicationInstrumentedTest.kt) | Process exit after commit, publication retry, reopen with exactly one object |
| [Mdbx2RepositoryInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2RepositoryInstrumentedTest.kt), [Mdbx2ConflictResolutionInstrumentedTest](../Monica%20for%20Android/app/src/androidTest/java/takagi/ru/monica/repository/Mdbx2ConflictResolutionInstrumentedTest.kt) | Over 120 commits, historical paths after a folder rename, changed head before restore |

The right column lists acceptance targets. Report variant, source and patches, ABI, tests run and remaining gaps. Binding compilation alone does not verify device loading or UI behavior.
