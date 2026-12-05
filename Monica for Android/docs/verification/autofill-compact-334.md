# Autofill compact M3E and landscape scrolling — 1.0.334

Both editions remain unreleased. This change affects presentation; database schemas, repositories, authentication, encryption, matching and framework fill-result handling are unchanged.

The old picker placed search, filters and categories above a weighted list. In a short landscape viewport those controls consumed almost all list height. They now share a keyed lazy scrolling viewport with the entries, including expanded filters, loading/error and empty states.

Claude Code (configured default model) directly implemented the compact filter/password UI and later wrote the polygon/morph helpers and Cookie6Sided header avatar in isolated source snapshots. Its continuation encountered repeated server 500/429 responses and ended in request_timeout with no further implementation output. Codex reused those completed components on filter icons and the FAB, and integrated compact structured rows, integrated shared scrolling and the reduced-motion preference, corrected composable toShape calls, reviewed callbacks and validated both editions. Unreturned CC work is not claimed as completed. Local references include Image Toolbox revisions `ab763ce76effd13ae3b8c7cfea37835eb9e0f8b9` and `915ed856631967c4eca4a56d3a271ddaa982c054`, and the project's existing expressive backup components. No wireframe or new dependency was imposed.

Filter summaries remove duplicated scope labels. Suggested and ordinary password rows use compact tonal groups, retain account distinctions and open the original action dialog. At the user's final request, list icon backgrounds are consistently circular across suggested passwords, ordinary passwords and structured rows. Filter/FAB polygon shapes and card press feedback follow the reduced-motion preference. Filters retain Local, All, KeePass, Bitwarden, MDBX, database/vault and folder choices. Existing strings and product differences are preserved.

## Validation

| Edition | Final incremental build | JVM | Device executions |
| --- | --- | --- | --- |
| Ordinary | 106.681s | 30 passed | 3 normal + 3 large-text + 10 component/motion + 3 native-source passed |
| F-Droid | 118.033s | 30 passed | 3 normal + 3 large-text + 10 component/motion + 3 native-source passed |

The 19 device executions per edition cover 16 distinct methods. Real Activity tests use touch swipes to reach the last of 30 password/card/document/address entries, verify the exact returned Dataset, preserve copy-dialog cancellation and search, and close on global relock. Both normal and 1.5 font scale run in portrait and short landscape. Existing action tests cover all row actions, permission gating and dismissal. Additional rendering tests check a genuine intermediate polygon frame, reduced-motion completion and 320dp RTL account labels at 2x text. Three native-source tests choose specific KeePass/MDBX/Bitwarden sources, verify the exact result and preserve source contents.

The initial FAB screenshot was captured before recomposition; final capture waits for UI idle and asserts that the generation action is displayed when open and absent after closing.

The retained pre-fix ordinary APK fails the same last-password touch-scroll assertion, demonstrating the old viewport problem. Final build/source/APK/log hashes are in `autofill-compact-334-results.json`.

## Failures retained and corrected

- An initial build completed successfully but its post-build disk guard stopped the driver because C free space was low. Existing build and project caches were retained on D. An explicit D buildDir initially hit Android Gradle Plugin's Windows cross-root unit-test configuration error; verified D-backed junctions resolve the logical-path restriction. Every module's real build path is checked before building. Subsequent builds, caches and temp files remain physically on D.
- A joint validation with the Bitwarden integrity task initially stopped on composable toShape calls nested inside remember. After correcting those calls, the production APK built but test compilation found a missing required website in a synthetic PasswordEntry fixture. These failed logs are retained; the fixture was completed and production behavior was not relaxed.
- The first compact-UI device batch was 2/3. Search text equalled the result title, so the test matched both the focused search field and the clickable result. The matcher now requires a clickable non-editable result. Failure cleanup was blocked in ActivityScenario's idle wait while the focused off-screen field kept drawing; a single ADB tap on the visible Close button released that failed batch. Its result is not counted as an unattended pass. Test teardown now directly finishes its owned Activity before closing the scenario. Original logs and thread stacks remain local.
- Initial native-source tests were 0/3 before Activity launch because MuMu routed a guest ActivityScenario launch through user 0 and denied cross-user access. No product permission was added. The test fixture now allows only two exact disposable application IDs with an explicit matching argument and empty-data guards in owner user 0, preserving the ordinary secondary-user guard. The owned guest was stopped and removed; the first immediate removal raced shutdown and a second stop/removal succeeded.

## Scope and retained evidence

Validation uses synthetic data and Debug x86_64 packages on MuMu Android 35. It does not establish physical-device/OEM, real-cloud, R8, measured FPS or universal accessibility/theme coverage. Existing emulator users, configuration and data are preserved, and the emulator remains running. Screenshots and Claude source snapshots stay local, outside Git.

One final main/test APK set per edition and the required pre-fix negative-control APK are retained on D. Recent caches, source snapshots and failures are recovery material; no clean build or duplicate source checkout was used. No APK delivery, tag or Release publication is part of this task.
