# PR #201 — merge and F-Droid validation

This follow-up covers [PR #201](https://github.com/Monica-Pass/Monica/pull/201) in unreleased Android 1.0.334 and canonical [Monica-Fdroid](https://github.com/Monica-Pass/Monica-Fdroid), versionCode 42. The earlier [ordinary review](https://github.com/Monica-Pass/Monica/blob/be57e5cf462bfe33c02c691e8a15d065a0ec4860/Monica%20for%20Android/docs/verification/pr201-transfer-review-334.md) records the original fixes, 252 JVM tests, 49 device methods and ordinary minified Release upgrade. Its pending WebDAV/F-Droid statements are superseded by the results here.

## Result and behavior

The shared field mapping, actual copy writers, deletion confirmation, source revision checks and reference protection were synchronized across 135 source, test and resource files. All shared files are byte-identical after verification. Ordinary and F-Droid keep their package/build configuration and platform differences; OneDrive was not introduced into F-Droid. Both editions' English/Chinese release notes identify PR #201, and F-Droid changelog 42 preserves the other resolved issue/PR links within the 500-character limit.

Explicitly identified compatibility losses still allow the user to continue or cancel. Unreadable, locked or changed sources, unsupported field names and unportable references or bindings remain blocked. Approval only covers the entries, information types and destination format already presented. Cancellation stops later deletion; a partially completed batch does not become an atomic rollback. Existing copy entry points retain sources where supported. No force-delete override was added. The confirmation dialog's visual redesign remains separate.

The final lint review found two new direct resource reads in DatabaseManagerScreen's rollback-warning callbacks. Both editions now resolve that warning with Compose `stringResource` before the callbacks, so configuration changes can update it. Transfer, deletion and rollback logic were not changed by this final correction. Latest main changes through `f93334843cca82e01cf3f675d87b7651306e9f94` only affected independent UI previews and merged without application-source changes.

## Functional verification

- **Ordinary:** after the final text correction, Debug main/test packaging and all 252 selected JVM tests passed in 111.106 seconds. All 14 database-manager device methods passed again (14.868 seconds runner). The preceding 49-method suite and actual minified Release upgrade remain valid evidence for the earlier reviewed source; that Release predates the final two text-read corrections. No claim is made that it is an exact latest-source Release test.
- **F-Droid:** actual Debug main/test and minified Release APKs were generated, with R8 and resource shrinking enabled. All 252 selected JVM tests in 37 classes passed without failures, errors or skips. Device runs passed 11 focused methods (3.044 seconds), 26 transfer/selection/portability methods (27.441 seconds) and 12 editor methods in an isolated guest (10.555 seconds).
- **Independent WebDAV sandboxes:** each edition published a synthetic two-password MDBX fixture through a loopback WebDAV server, then received it in a new Android user with independent application keys. Both methods passed for both editions. The receiver also asserted it could not decrypt the sender installation's probe ciphertext. Each edition therefore has 51 distinct device methods with passing results across its recorded runs; the ordinary 14-method retest overlaps that count. This is a local synthetic WebDAV check, not a real provider test.

All 7,239 ordinary and 7,252 F-Droid `app/src` files matched their final Debug/build source manifests after verification. APK hashes and run receipts are in [structured results](pr201-merge-fdroid-334-results.json). The combined F-Droid build also includes lint; its final status must be read separately from the successful packaging and functional tests.

## F-Droid minified Release upgrade

Installed the prior actual minified F-Droid 1.0.332/code39 in an isolated package, created a synthetic record through the real UI, revealed its password and exported an encrypted ZIP backup. Then installed final 1.0.334/code42 with `install -r`, without uninstalling or clearing data. The Android application ID and first-install time were unchanged, the signing certificate matched and the new Release was not debuggable.

The original master password unlocked the vault and its old record. Editing the record's title/password saved and reopened correctly. Importing the pre-upgrade encrypted backup reported **1 imported, 0 skipped, 0 failed**. Existing account grouping showed the edited and restored passwords under the edited title. Both were readable after a cold restart. A new record was created and reopened in that cold process; a second cold restart read the new password and both prior passwords. PIDs changed from 32813 to 33647 to 34288.

The first attempt to automate new-item entry sent an unnecessary Back key and left the unsaved form. The next attempt used the observed focus and field positions without that key; it passed without a code change. Both observations are retained. UI XML and synthetic encrypted backup remain local and are not committed.

## Static checks and remaining limits

The final F-Droid combined packaging/JVM/Release/lint invocation took **3,044.089 seconds** and exited 1 solely at `:app:lintDebug`, after successful packaging and JVM tasks. Final lint reported **650 errors, 2 fatal errors and 2,044 warnings**. Source comparison against F-Droid base `7761289b72a66631ee5f71e601c0e0bed70ece4c` found no newly introduced error statements; the two corrected rollback-warning resource reads no longer appear. The two fatal ExtraTranslation findings also occur in unchanged base resources. The original full reports and source-level triage are retained locally.

No baseline refresh or new suppressions were used. The ordinary initial whole-project lint ran for 1,348.035 seconds and reported 654 errors and 2,018 warnings. Source comparison with main found 650 errors on unchanged lines or identical statements and two existing calls on changed lines (`ViewModelStore.put` and the existing generic WebDAV error message). The two new rollback-warning calls were corrected as above. This is source comparison, not a fresh lint execution on the base branch. Whole-project lint debt remains and must not be reported as a green check.

F-Droid version metadata and six release-validation script tests passed. Earlier changelog-length failures were corrected and preserved in local evidence. A verification-only Actions dispatch to the contributor's fork was denied with HTTP 403 because repository administrator rights were required; no remote CI success is inferred. No preview publishing workflow was manually dispatched.

The initial F-Droid build was deliberately stopped before the final resource correction, and its log is preserved. Only this task's verified process tree was stopped. Builds ran serially after other active builds, without changing shared Gradle settings or clearing caches. Guest-user removal sometimes initially failed while Android was stopping it; explicit stop and retry succeeded, with the original user set restored.

Coverage is synthetic MuMu API35/x86_64, local WebDAV and an isolated test signing certificate. It does not establish behavior on physical OEM/ARM hardware, real cloud accounts, arbitrary native plugins/corruption, power failure or every concurrent external writer. Cross-vault operations are not an atomic transaction. New Bitwarden encrypted formats were outside scope.

## Cleanup and delivery

Removed only the five task-owned test packages, task-owned device backup/XML and temporary Android users. The complete original installed-package set and user set were verified restored. Removed the task's ADB reverse and stopped its verified loopback server; MuMu remains running. Final APKs, unique R8 mappings and protected source/build/failure evidence remain on the existing evidence drive. Build output paths were reused, so earlier APK files may have been replaced in place; their verified hashes and test receipts are retained. No release, tag or APK delivery was performed.
