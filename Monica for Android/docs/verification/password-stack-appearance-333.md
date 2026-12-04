# Uniform password stack layers · 1.0.333 (unreleased)

Collapsed password stacks now use the same two shallow rear cards, with 2 dp vertical steps and 4 dp total reserved overhang, regardless of the number of contained entries. The badge still shows the actual count. Automatic stacks in Passwords and Vault overview and manual stacks use this geometry.

The reported 6/13/25 appearance difference was not caused by those counts: all already selected two rear cards. The automatic backdrop had a fixed 76 dp height while the cover could be shorter without a website or taller with text scaling; manual stacks had a similar fixed 72 dp backdrop. Rear cards now match the measured front card and shrink only horizontally, so their exposed depth stays constant. Two-entry groups also receive the same two-layer decoration. Standalone entries keep their original renderer.

No database, persistence, grouping, ordering, selection or operation callback changes. The preceding continuous header/button motion and reduced-motion behavior are retained.

Existing regression fixtures now include a six-entry group whose cover has no website. The separate button suite retains a cover with a website. No new test class was added. Each edition passed 25 device methods and 7 JVM tests; the device suite covers forward/reverse motion, reduced motion, selection, manual/overview stacks, host removal, large text/RTL and independent refresh requests. The production/test source hashes and package hashes are recorded in the adjacent results JSON.

- main: build 189.614 s; device runner 94.028 s; 25/25 device and 7/7 JVM passed.
- fd: build 143.221 s; device runner 70.347 s; 25/25 device and 7/7 JVM passed.

Validation uses synthetic Debug components on the existing API32/x86_64 public AVD. The existing MuMu instances were checked and preserved; same-session system_server and cross-user ActivityScenario failures from the preceding stack work remain unresolved, so the established AVD fallback was reused. This is not a full authenticated page or physical-device/OEM/R8/FPS validation. Local screenshots are inspected separately and stay under ignored docs/design.

Existing source/build/cache/recovery material is preserved. Only superseded previous-task APKs are eligible for cleanup after validation.

Root release notes, current F-Droid changelog 41 and the legacy local documentation entrance are synchronized. No tag, Release or APK delivery.

Visual review: inspected the ordinary edition title-only six-entry and website-bearing four-entry collapsed captures together, plus the F-Droid title-only capture; the rear cards have matching shallow exposed edges. Screenshots are synthetic light-theme components, not a dark-theme production-page capture.

Cleanup restored the original user, display and animator settings and removed only dedicated test packages. Existing users and both emulator families remain running. Reclaimed 216,979,705 bytes of superseded previous-task APKs; current main/test APKs for each edition and all protected source/build/log/recovery evidence remain.
