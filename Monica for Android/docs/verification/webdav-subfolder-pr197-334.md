# WebDAV subfolder review — PR #197 / 1.0.334

The PR adds an optional backup subfolder, a custom name, saved preferences and connection-backup fields. Existing installations and older connection backups retain `Monica_Backups` by default.

## Findings and corrections

- The new directory builder reused a display-oriented normalizer that decodes path segments. A server URL ending in `team%23one` became a fragment-bearing URL, and `%2F` could become a path separator. The same path was used by listing, upload, download and deletion. The corrected builder keeps encoded segments intact and only encodes a newly appended name.
- Reusing that normalizer also removed brackets from IPv6 authorities. The corrected builder uses OkHttp's URL serialization.
- Case-insensitive suffix matching conflated custom directories such as `archives` and `Archives` on case-sensitive WebDAV servers. Custom names now match exactly; the existing default-directory compatibility behavior is retained.
- Clearing the connection now resets the form's newly added folder settings. The UI test now actually enters a custom name before toggling the field off and on.

The concern that a shared directory might automatically delete arbitrary ZIP files was checked and ruled out: `cleanupBackups` already filters through `isManagedTemporaryBackup`. Its existing retention and security tests are included. Manual selection of other ZIPs remains available.

## Verification

The first ordinary-edition build produced the main and device-test APKs but failed JVM test compilation because the new tests supplied an unsupported type argument to Robolectric's `RuntimeEnvironment.getApplication()`. After removing the type argument, two new configuration-reload tests failed: the generic `SecurityShadow` read from its own map but did not intercept the bulk-write method. Removing that shadow exercises actual `SecurityManager` read/write methods while retaining only the hardware-backed-store substitute. All assertions were retained. Original failure logs, receipts, the failed test source and its XML remain local.

The original PR fails four of twelve focused URL tests. The corrected URL implementation passes all twelve. Additional real MockWebServer requests verify encoded paths for probes and uploads; Robolectric tests verify preference reload, reset and missing-key defaults. Connection-backup serialization and restore defaults were inspected; the existing source guard also runs, but is not represented as an end-to-end backup restoration test.

- main: 53 JVM tests and 19 CloudBackupUiTest device methods passed. Build 86.9s; device runner 28.1s.
- fd: 53 JVM tests and 19 CloudBackupUiTest device methods passed. Build 66.7s; device runner 23.5s.


The first F-Droid device batch passed 18/19 methods. The new folder-switch test matched both the folder option and F-Droid's separate HTTP opt-in. Its selector was scoped to the existing translated folder label, retaining the input and toggle assertions; production code and safety policy were unchanged. The failed output and test source remain local. The final results above are from full batches after this correction.
The first narrowed selector also used the instrumentation context's English label while the fixture displayed Chinese, producing a subsequent ordinary-edition 18/19 batch. It now uses the fixture's existing localized label helper. Both failed batches and their source snapshots are preserved.

Both editions preserve their pre-existing platform differences across all 26 shared paths, including the F-Droid HTTP opt-in guard. All 133 new string values across 19 resource configurations match. Device tests include connection keyboard layout, custom-name retention, back/cancel, large text, narrow layouts and backup confirmations. Screenshots remain local in the ignored design directory.

Validation uses synthetic loopback data and dedicated MuMu API35/x86_64 Debug application IDs. It does not claim physical-device, real cloud-provider or R8 release-upgrade verification. No database schema, encryption, lock or certificate-trust policy changes were made.
