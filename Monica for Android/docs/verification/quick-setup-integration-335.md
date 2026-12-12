# Quick setup integration and note tiles — 1.0.335

The production Android wizard now uses the seven-step design from 6715e559881204e1968ff5a76e7457860bf42bd2, including preset previews, Dock arrangement, theme choices and expressive stage transitions. Claude Code (default model) implemented the new database choice page; existing business callbacks and persistence remain connected to the actual application.

After returning from import or database setup, the wizard reads current registered roots. Monica Local alone skips the database step. Multiple roots add an ALL default step, sharing the existing setting with Database & Backup. Choosing a root is staged until Next; Back discards an uncommitted choice. Removed selections cannot be newly saved. Registrations are listed without unlocking or opening files.

Notes already defaulted to tiles. This integration exposes the same saved layout in quick setup, retains explicit list preferences when applying navigation presets, and adds default/preservation coverage. No existing default fallback, migration, database format or encryption code changed in this task. The previous fresh-install-defaults task's Release upgrade evidence remains separate.

## Validation

- Both Debug application and instrumentation packages compiled. Ordinary app SHA-256: d385e2a14cb7555bd8fe755ebb232e516c45504280f13058f8fb4cfbeb5e0e50. F-Droid app SHA-256: 9f961bb82a940fee0f79334d71d4326658783c00d54441721e7e6d0a40bd13cd.
- Both editions: 7 device checks for conditional navigation, staged selection, state recreation, removed-root handling, preset/layout preservation, the real note menu, and database settings. The navigation state-recreation case uses dark theme and 1.4 font scale; database settings use 1.5 font scale.
- Both editions: 8 language cases passed after updating test navigation: Italian, Classical Chinese, Polish, Arabic, Portuguese (Portugal/Brazil), Indonesian and Turkish. Assertions retain visible localized text, no overflow where originally checked, and persisted language. Parameterized methods were selected with their region suffixes; the first unsuffixed invocation executed only 3 ordinary methods and is not counted as all 8.
- Latest ordinary JVM run: 14 tests. F-Droid: 15 tests, including its Steam boundary check. Earlier ordinary assemble3 also passed the four selected suites.
- Both editions, actual MainActivity via ADB: fresh paged preset, create two notes, confirm side-by-side coordinates, switch to list, force-stop, unlock and confirm the list coordinates persist.
- Ordinary edition actual UI: create a synthetic KeePass database from the import step, return to the wizard, observe step 7 of 8, select it and verify ALL's next creation dialog opens on that database after a cold start. This checked the selected target; it did not save the resulting draft. F-Droid's database path was checked through instrumentation registrations.
- Eight Compose captures were reviewed for welcome, presets, database choice and ready pages across both editions. Secure-window screenshots were blank and excluded from visual evidence; screenshot protection was not disabled. Images remain local and are not committed.
- 39 shared paths checked: 37 match; the two deliberate edition differences preserve F-Droid's file-only import callback and omit the system credential-exchange route. Nine new resource names cover 19 resource configurations. F-Droid metadata validation and its 6 tests passed.

## Failures and limits

Initial build used an unavailable MaterialShapes.Hexagon; corrected before final application builds. An early note-settings assertion observed the old asynchronous StateFlow value; the test now waits for the explicit saved value. Original failed logs remain local. The additional language check initially failed because the stationary heading no longer has a scroll parent and Classical Chinese requires expanding the existing Chinese group. Only test interactions were updated, without dropping persistence or visibility checks.

An initial ADB note driver accepted the title inside the editor before save navigation finished, producing an extra synthetic draft. It was corrected to wait for the actual list/Add button; final two-note runs used fresh isolated fixtures and passed.

These results cover MuMu API 35/x86_64 Debug and synthetic data, not a new R8 build, physical devices, every import provider, or frame-by-frame animation performance. Existing fresh-install migration and prior Release upgrade evidence are unchanged. No claim of universal absence of bugs is made.

## Local evidence and cleanup

Scripts, original failures, hashes and compact results: .codex-tasks/20261212-quick-setup-integration. Four distinct final application/test APKs and local captures: D:/MonicaEvidence/20261212-quick-setup-integration. Shared incremental builds were reused on F:.

Only the task-created Android user 14 was removed; the original owner and 454x454 display override were restored. Initial immediate user removal failed; explicit stop followed by removal succeeded. MuMu remains running. Final packages are unique and needed for this acceptance; no extra delivery copy was created. Protected prior evidence and unknown historical files were retained.
