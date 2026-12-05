# WebDAV M3E and adaptive layout — 1.0.334

Date: 2026-12-05. Both editions remain unreleased.

## Change and authorship

Claude Code (configured default model) designed and directly implemented the Kotlin UI after reading Image Toolbox source; no wireframe was imposed. The successful CLI run and its original source snapshots are retained locally. References were Image Toolbox revisions `ab763ce76effd13ae3b8c7cfea37835eb9e0f8b9` and `915ed856631967c4eca4a56d3a271ddaa982c054`, including adaptive layout, grouped containers, text fields, buttons, shapes and motion helpers. No Image Toolbox dependency was added.

WebDAV and shared backup components now use tonal grouped surfaces, connected corners, polygon icon shapes and press/selection springs. Resting text fields have no outline; focus and errors retain a visible accent. Existing strings and actions are reused. Width and font scale choose compact, centered medium or expanded two-pane layout; wide content is capped at 1160dp, medium at 680dp. Wide credentials can share a row; the primary action stays proportionate. History, settings and shared sheets use the same primitives.

Codex reviewed the integration and corrected motion gating: the legacy `LocalReduceAnimations` host value is always true, so these interactions now use the actual `LocalExpansionAnimationsEnabled` user preference. A device test verifies an intermediate shape frame under the real provider combination and immediate reduced-motion completion. Password callers explicitly disable saved text state.

The `WebDavBackupScreenState` block is unchanged from the merged PR. This UI commit does not modify database schemas, repositories, backup formats, encryption or network implementations. Three shared files are byte-identical across editions; the screen retains the exact pre-existing F-Droid HTTP opt-in difference. PR #197 URL and destination fixes were already merged separately as `7b8de72d2911eb3c8b4e9c1673646df142f2677f`.

## Validation

| Edition | Debug main/test build | JVM tests | Final device batch |
| --- | --- | --- | --- |
| Ordinary | 323.694s | 53 passed, 0 failed/error/skipped | 31 passed, runner 58.063s |
| F-Droid | 435.505s | 53 passed, 0 failed/error/skipped | 31 passed, runner 51.705s |

The 31 device methods comprise 22 `CloudBackupUiTest`, 4 `FolderBackupUiTest` and 5 `WebDavSyncSettingsDialogTest` methods. Coverage includes actual WebDAV form width changes with retained input, keyboard visibility/action bounds, 320dp Arabic RTL at 1.5 font scale, Polish settings at 1.8 font scale, history/settings navigation, directory confirmation/cancellation, restore choices, retention settings and motion preference. The compact 12dp assertion remains tested at 390dp; a separate test checks non-overlapping expanded panes. Source hashes remained unchanged during builds and through final verification.

Ordinary first batch was **30/31**, with `FolderBackupUiTest.selectedDirectorySaveHistoryAndCancelledEditUseOneDestination` failing in Material3 `IndicatorLineNode.invalidateIndicator` (`TextField.kt:781/795`): `Cannot read CompositionLocal because the Modifier node is not currently attached.` The unchanged APK passed that method alone (9.078s), then the full 31-method batch (58.063s). No source, assertion or timeout was changed for these retries. The failure stack and dependency-source inspection identify the detached-node animation path; this task does **not** claim to fix the underlying Compose race. Original failure and retry logs are retained.

F-Droid metadata validation and all 6 validator tests passed for versionCode 42. Shared-source/platform-difference and whitespace checks passed. Build, source, APK and log hashes are in `webdav-m3e-334-results.json`.

## Visual inspection and limits

Actual emulator captures were inspected for ordinary wide, phone, RTL/large text, connection and settings views, plus F-Droid wide, RTL/large text and connection views. Narrow layouts use constrained Compose containers on the same landscape emulator; space outside those containers is not page content. Captures stay in ignored `docs/design/webdav-m3e-334` and are not committed. The `connect-keyboard` capture contains the Compose root; IME visibility and keyboard/action bounds were asserted separately.

Validation used an existing MuMu Android 35 x86_64 instance, isolated application IDs and synthetic data. It does not establish real-cloud, physical-device/OEM, R8, Activity recreation or measured FPS performance. Width changes retain the in-memory form; no new persistence promise is made. Ordinary OneDrive shares the components, but this task did not sign in to a real OneDrive account. F-Droid keeps its existing product differences.

Only the four task-owned application/test packages were removed after verification. Existing Android users and data remain, and MuMu is still running. One current main/test APK set per edition remains on D: for reproducibility; no duplicate APK or mapping was found to reclaim. Recent source snapshots, test failures, build results and caches remain protected. No APK delivery, tag or Release publication is part of this UI task.
