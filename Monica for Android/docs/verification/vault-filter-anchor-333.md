# Vault filter popup alignment · 1.0.333 (unreleased)

When opening the folder/filter menu in a Vault list, the popup could fall back to the left edge while the Passwords page opened it at the right. VaultV2Pane mounted the popup inside the folder button's Box; PasswordListTopSection already used the trailing More button's Box. Move only the Vault popup anchor to that same trailing action, retaining the shared offset and original menu contents/callbacks. The archive guard and bottom-sheet mode remain in place. No database or persistence changes.

The existing real-pane navigation regression now opens the filter after Overview → Passwords and verifies its screen-coordinate right edge and position below the top bar at 100%, 90% and 130% interface scale, with 1.5× text at 130%. Back must dismiss the popup before returning from the list, and the original item-open and overview-return assertions remain. Popup and activity roots are separate windows, so root-relative coordinates alone are not used.

The previous completed stack-appearance app was paired with this task's test APK as a negative control. It fails the expected right-edge assertion at 100% scale; the exact app/test hashes and raw failure are retained. The changed app then passes the same check. There is no production signature/API difference between those packages relevant to the test.

- main: build 160.183 s; 6/6 device methods in 43.953 s and 7/7 JVM tests passed.
- fd: build 148.801 s; 6/6 device methods in 31.738 s and 7/7 JVM tests passed.

Device coverage also includes database selection, menu width at multiple densities, restored expansion state, reduced motion, and folder-action callbacks at large font. JVM coverage checks interface scaling and database-chip row layout. Shared source hashes, package hashes and logs are adjacent. F-Droid metadata validation and its six script tests passed; the initial local changelog draft exceeded the limit by one character and was shortened before writing.

Validation uses synthetic data with the real VaultV2Pane/ViewModels and an in-memory Room fixture on the existing API32/x86_64 public AVD. Existing MuMu instances were checked and preserved; their same-session system_server/ActivityScenario cross-user failures remain unresolved, so the established AVD fallback was reused. This is not physical-device/OEM/R8 validation or a full authenticated MainActivity run. Synthetic screenshots remain in ignored docs/design; user screenshots and personal data are not committed.

Both root release notes, F-Droid changelog 41 and the local legacy documentation entrance are synchronized. No tag, Release or APK delivery.

Visual review: inspected all three ordinary-edition scale captures together and the F-Droid 100% capture. The popup meets the right edge below the top action pill. The old 100% control ended at x=928 on a 1080-pixel-wide fixture; the final assertion requires x=1080 within 2 pixels.

Cleanup restored the original user/display/animator settings and removed only dedicated test packages. All existing users and running emulators remain. Reclaimed 210,392,093 bytes of superseded previous-task APKs after the negative control and final validation; current packages and protected source/build/log/recovery material remain.
