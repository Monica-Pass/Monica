# Import/export Material 3 Expressive verification — 1.0.333

Date: 2026-12-03. Applies to ordinary Android and canonical F-Droid (code 41). Room remains 89.

## Change

Import/export pages now use official expressive app bars, connected toggles, grouped source/format/content choices, MaterialShapes/Morph badges, expressive buttons and wavy progress. Format chooser height remains stable during sub-list switches. Active shape transitions request high refresh through the existing helper and honor reduced-motion settings.

The screenshot-rejected rectangular outlined password field was replaced with an official filled TextField: substantial tonal fill, rounded single/grouped containers, accessible visibility toggle and clear supporting error text. ZIP/Aegis/Stratum, KDBX, export confirmation and Bitwarden JSON share the treatment. KDBX key-file selection is a matching tonal action row. Passwords are masked by default, kept only in transient state, use Password keyboard type with autocorrection disabled, and are not filtered. Dialog content scrolls for constrained space.

Claude Code was invoked with `--model default` and directly edited UI and local editable design drafts; Codex reviewed behavior, integrated motion/accessibility fixes and synchronized F-Droid. The first password revision session encountered upstream failures; a fresh default-model session completed the changes. No claim is made about the provider identity behind the user's configured default route.

## Preserved behavior

The existing import/export state and action blocks are unchanged apart from extracting the same format-title mapping. Unchanged backend source hashes were checked against the starting checkout. URI grants, encrypted-export defaults, protected-content restrictions, one-shot authorizations, lock-generation and lifecycle cancellation remain in place. F-Droid keeps its separate signature and omits Google provider transfer. Database, SDK target, algorithms and stored formats are unchanged.

## Final validation

| Edition | Final package/test build | JVM | Device batch | System font 150% |
| --- | --- | --- | --- | --- |
| Ordinary | 57.4s | 13 passed | 32 passed / 60.703s | 4 passed / 9.689s |
| F-Droid | 91.5s | 13 passed | 31 passed / 63.798s | 4 passed / 9.050s |

The final ordinary build reused its production APK. F-Droid was rebuilt after removing temporary diagnostics, restoring the same production APK hash as before diagnosis. The final test packages include secure-storage initialization, platform-aware entry selection, rendered-text visibility assertions and the queued v2 Compose test rule. APK SHA-256 values and per-file source hashes are in the accompanying JSON. Both app/test pairs were installed with on-device hash checks.

Coverage includes actual CSV import, ZIP password error/retry and configuration confirmation, export completion after leaving the page, denial of ungranted output URIs, live KDBX counts and lock state, explicit JSON review/import, cancellation/late-result and background identity cleanup, encrypted defaults/plaintext restrictions, light/dark pages, format list reachability, mask/show/hide drawing, keyfile-only import and cancel without submission. A paused Compose clock and bitmap comparison confirm intermediate morph geometry and immediate completion when reduced motion is enabled. The 150% system-font run repeats four layout/password methods; it is additional coverage of the same methods, not four new unique tests. System font and keyboard preferences were restored. F-Droid metadata and its six release-gate unit tests passed.

## Failures retained and corrected

- Initial shell argument quoting prevented instrumentation startup; the driver now quotes shell arguments explicitly.
- Two pre-existing standalone test fixtures omitted the real Activity's secure-storage preparation. Cold-start reproductions showed `SECURE_STORAGE_NOT_READY` before Compose mounted; fixtures now run `SecureStorageStartup.prepareWithRetry`, with original behavior assertions retained.
- The first final ordinary batch passed 24/25: a new visibility test assumed the Password semantics flag disappears. The field rendered the original text after show, while Compose retained the flag. The final test checks actual `TextLayoutResult` text for masked → visible → masked behavior plus callback state. No production workaround or assertion removal was used.
- The first final F-Droid batch passed 23/24: the pre-existing ZIP UI fixture clicked the ordinary-only Files tab. The shared fixture now switches tabs only when present and asserts the default ZIP format before running the same real import/retry checks. F-Droid production correctly starts at file import.
- JSON explicit-confirm UI testing later timed out in both editions after successful earlier runs. An in-flight screenshot and internal diagnostics showed a successful preview in an unlocked, RESUMED session while the UI stayed busy; cancellation happened only during test cleanup. Earlier blank-host screenshots were taken after cleanup and do not prove premature dismissal. The deprecated Compose rule uses UnconfinedTestDispatcher; this test class now uses the official v2 rule with StandardTestDispatcher, queuing coroutine continuations on the Compose scheduler. The full 11-method JSON class passes in both final batches without changing production preview/cancellation logic or weakening assertions. The exact former snapshot interleaving was not independently proven. Temporary production logging and test probes were removed; prior timeouts and diagnostic logs are retained.
- A later batch was aborted by MuMu `system_server` SIGSEGV in window-manager `TaskUtils.shouldIgnoreDesktopHomeOcclusion`; the shell instrumentation process also crashed during shutdown. The emulator recovered itself to Owner. The original test user was then exposed as a non-switchable managed profile, so validation continued in a fresh explicitly typed SECONDARY user on the same emulator. No emulator disk was reset or replaced, and no original users or system files were manually edited; original crash evidence is retained.
- Earlier failures and original logs remain in the local task evidence; they are not described as initially passing. Rebuilt APKs replaced the same output paths, so earlier package versions are represented by receipts/hashes rather than duplicate copies.

## Visual review and limits

Actual MuMu screenshots of both editions were reviewed, including filled error/password fields, export password pairs, keyfile selection, light/dark pages and system-font150 format sheets. Screenshots and editable Canvas remain local in ignored `docs/design/transfer-m3e-333`; no images or private paths are embedded here.

Device: existing MuMu Android 15/API35, x86_64, isolated Debug application IDs and synthetic secondary users (initial user20, recovery user13). This is not physical-device/OEM, R8 release, real cloud-account or measured old/new FPS validation. Tests assert scrollability, focus and input behavior; captured screenshots do not establish software-keyboard-visible coverage. No user vault or original emulator data was modified.

Both owned test users and isolated application packages were removed, original users/current user restored, and MuMu left running. Current main/test APK pairs are retained once on D for verification; no APK delivery or release/tag publication. Recent source, failures and recovery evidence are preserved. Storage cleanup found no duplicate APK or mapping candidates in this task.
