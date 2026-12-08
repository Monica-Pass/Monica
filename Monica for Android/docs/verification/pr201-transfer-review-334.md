# PR #201 — transfer safety review

Review date: 2026-12-08. Scope: [PR #201](https://github.com/Monica-Pass/Monica/pull/201), originally `c7bef40fc5fd09d303a6fde490329be7891820f9`, integrated with main `9e3d202a05a0743351d335208eb375d53e1f5690`. This review covers storage behavior, cancellation, source deletion, field preservation and build compatibility. It does not redesign the UI or implement new Bitwarden encryption formats.

This is the initial review-stage receipt. Subsequent WebDAV sender/receiver verification, the final resource-read correction, lint findings and F-Droid synchronization are recorded in the [merge and F-Droid follow-up](pr201-merge-fdroid-334.md). Statements below about those checks being pending describe this earlier stage, not the final follow-up.

## Changes required before merging

1. **Approval was reused beyond what the user accepted.** The global satisfied flag skipped later reports. Approval now covers the entry ID, field role and target format already shown. A new affected entry or role requires another decision; rejection or cancellation prevents later source deletion, including an empty later report.
2. **Mixed copies did not reach the real field writer.** The mixed dispatcher now supplies persisted custom fields to native and compatibility KeePass writers and materializes fields/history before Room-backed mirrors read them. Local copies retain saved empty fields. Compatibility KeePass copies decrypt the existing Monica password before writing the native Password field.
3. **Unrepresentable KeePass fields could disappear.** The actual writer verifies requested field names, values and protection flags before writing. Duplicate names, reserved projection names, ignored plugin names and fields overwritten by generated metadata fail closed. Existing native fields outside the requested edit remain preserved by the existing patch mechanism. A failed transfer retains its source.
4. **Native KeePass references could become dangling.** Cross-database operations check outgoing references and, before removal, consumers using UUID or textual searches. Fields, history, override URLs, Auto-Type and group metadata participate. Selected groups with references are rejected even when empty. Unknown or dynamic reference syntax is rejected conservatively. This does not implement reference rewriting.
5. **Source freshness needed to cover the native document.** Native-to-portable deletion is tied to the revision captured before copying, alongside existing lock and identity checks. An added consumer or changed source revision keeps both copies. Portable manager transfers bind their export snapshot to that same revision.
6. **Standard OTP was mistaken for malformed Monica bindings.** A standard OTP without Monica-specific binding JSON no longer blocks unrelated native transfers. When binding JSON exists, malformed or unresolved references continue to block the operation.
7. **Native history could be omitted from the warning.** Both local and Bitwarden copy targets report native history that cannot be materialized. Presence is read without extracting historical passwords and includes versions with empty passwords. Native history is not claimed to have been converted into Room history.
8. **The unrelated lint suppression refresh was unsuitable.** Restored `app/lint-baseline.xml` to the reviewed main baseline. This withdraws the large suppression refresh; it does not claim the existing lint debt was fixed.

The registry, shared MDBX payload builder, partial-commit accounting and transactional binding-only updates remain. Mapping declarations are documentation and diagnostics, not proof that every backend can round-trip every field. Passkey binding metadata does not mean usable Passkey key material was transferred.

## Validation

The final combined Debug main/test, selected JVM and actual minified Release build succeeded in **1,125.947 seconds**. All **252 JVM tests across 37 classes** passed, with no failures, errors or skips. The final source manifest covers 7,239 files under `app/src`; all remained byte-identical through verification. R8 9.3.16 and resource shrinking stayed enabled.

On MuMu API 35 / x86_64, the final Debug APK passed **49 distinct device methods**: 11 focused transfer/copy methods (3.227 seconds), 26 transfer/selection/portability methods (28.711 seconds), and 12 editor methods in an isolated guest (8.585 seconds). These include real KDBX file assertions, protected and empty custom fields, duplicate-field refusal, standard OTP, incoming references, revision changes, locking, native history notices and MDBX editor regressions. The final results do not erase the earlier failures listed below.

The actual Release upgrade from `1.0.334-26120512-99` to `1.0.334-26120812-91` used the same isolated package and test signing certificate, without uninstalling or clearing data between versions. Android app ID 10098 and first-install time were unchanged. The original master password unlocked the upgraded vault and the old record's username/password were revealed successfully. A subsequent edit saved correctly. Importing the old encrypted backup reported **1 imported, 0 skipped, 0 failed**; account grouping then displayed both the edited and restored passwords under the edited title. Both values remained readable after cold restart. A new record was created in that cold process, saved and reopened; a second cold process read the new record and both restored/edited passwords. Process IDs changed from 24732 to 25697 to 26173.

See [structured results and hashes](pr201-transfer-review-334-results.json), [focused device receipt](pr201-transfer-review-334-final-focused.txt), [transfer receipt](pr201-transfer-review-334-final-transfer-regressions.txt) and [editor receipt](pr201-transfer-review-334-final-editor.txt). Tests use synthetic data only. Real user databases and the previously supplied WebDAV account were not used. UI XML and the encrypted synthetic backup remain local; they are not committed.

Failures retained during this review:

- Attempts to build an older negative-control APK failed due to memory pressure; they are not runtime negative-control evidence.
- The first copy fixture lacked the KeePass DAO and therefore only exercised Room. After correcting that fixture, a real file assertion exposed the missing saved empty field. The subsequent fix also corrected the encrypted-password handoff.
- An initial broad device invocation ran 35 tests with 14 failures: 12 stopped at the fixture's explicit Android-user isolation guard, and two require a separate WebDAV sender/receiver setup. The 12 editor methods subsequently passed in an owned disposable guest user. The two multiphase WebDAV methods are outside the standalone run and are not claimed as passing.
- The first extended JVM run passed 250 of 251 tests; the new writer test exposed a reserved metadata name accepted when its generated default was absent. The writer now rejects reserved projection names, and the next run passed 252 tests.
- During the final R8 build, a separate PowerShell diagnostic launch failed to initialize CoreCLR due to memory pressure. The build itself completed successfully; no unrelated process was terminated.
- The old Release backup initially failed because MuMu's shared Download mount denied the file write. Export through DocumentsUI to an ordinary task-owned Documents folder succeeded. Existing mount permissions were not changed.
- MuMu's `uiautomator dump` sometimes exited 139 after producing complete XML. Those tool exits are retained and are not counted as Monica crashes or visual acceptance.

## Limits and scope

This review does not establish universal safety across real cloud providers, OEM devices, ARM hardware, every native plugin, arbitrary corrupt files, power failure or all concurrent external writers. Cross-database operations are not an atomic transaction. Reference checks deliberately reject transfers whose meaning cannot be proven preserved. Existing native history and unsupported semantics remain reported or blocked as described above.

The actual minified Release upgrade uses the Android debug test certificate and an isolated application ID, not the production signing key. It is an upgrade test, not a release or APK delivery. The PR remains unmerged. F-Droid is maintained in a separate repository and has not received this unmerged refactor; no F-Droid compatibility or validation is claimed here.

## Cleanup

Only the three task-owned test packages and the task's device backup/XML were removed after verification. The original package set and original user 0 were verified unchanged; MuMu remains running. The host keeps one current Debug, test and Release APK, the necessary final R8 mapping, and protected source/build/failure evidence. The intermediate R8 mapping has a different size and is not treated as a duplicate. No shared dependency cache or emulator data was deleted.
