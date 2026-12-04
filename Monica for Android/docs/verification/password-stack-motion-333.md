# Password stack motion · 1.0.333 (unreleased)

> Coverage correction: the original isolated tests and benchmark omitted MainActivity's `LocalReduceAnimations=true` shared-transition safe mode. The stack mistakenly read that flag, so the actual main screen skipped the animation despite the component tests passing. These historical results do not establish main-screen motion. See [the follow-up fix and corrected provider tests](password-stack-toggle-333.md).

Scope: automatic password stacks, including their shared vault renderer, and manual password stacks. No database, encryption, authentication, sorting, grouping or persistence changes.

The original transition used a 220 ms expansion and a 120 ms collapse. The existing MuMu animator duration scale was 0.5 and was deliberately retained for every comparison. The measured baseline had seven height updates on expansion and four on collapse. Initial entry composition remained an expensive part of opening a large stack.

The transition separates opacity from size. A critically damped size spring preserves movement when the target changes; opacity retains normal compositing so nested card surfaces remain visually correct. Animated decoration is read in drawing, without feeding a new default elevation into Material's elevation animator each frame. Reduced motion bypasses content animation and snaps decoration. Outgoing content has no accessibility semantics and is disposed when motion finishes; there is no hidden collapsed-content cache. Removing the host removes the entire transition immediately.

A decoration-only probe did not consistently improve the initial long frame (8 entries: median worst frame 102.74 → 104.76 ms; 24 entries: 161.96 → 140.70 ms). This is not claimed as the root-cause fix. A subsequent opacity-modulation probe doubled the number of intermediate height updates but produced rectangular artifacts on nested card surfaces. Its five screenshots and metrics are retained locally; that opacity approach was rejected. The in-progress F-Droid probe build was stopped before delivery. The accepted implementation uses normal compositing; final behavior results and measurement limitations are recorded below.

Reference: [ImageToolbox ExpandableItem](https://github.com/T8RIN/ImageToolbox/blob/915ed856631967c4eca4a56d3a271ddaa982c054/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/other/ExpandableItem.kt), along with its BoxAnimatedVisibility and motion helpers at that commit. Reviewed the separation of size and opacity and interruptible motion. Implementation uses Compose APIs independently; no ImageToolbox source or dependency was copied, and its optional collapsed-content retention was not adopted.

Baseline and exploratory validation used synthetic MuMu API 35/x86_64 Debug at 60 Hz, 1080×1920, density 420. It does not establish physical-device or Release FPS. The benchmark measures the production stack in a lazy list, with icons/OTP/shared bounds disabled; it does not cover provider/icon loading, all password-page work, OEM devices or release optimization.

The first full implementation build compiled production code but failed while compiling the new test's geometry accessor. The test was corrected to subtract top from bottom; the original failure log is retained. F-Droid changelog length validation initially failed after adding the entry, then passed after shortening wording.

The initial wall-clock reversal sample used ActivityScenario.onActivity after sleeping; that API waited for idle and allowed expansion to finish. Those earlier reverse samples are excluded from interruption evidence. The corrected benchmark posts the reverse target from the UI thread after 83 ms and records its actual timestamp. The separate controlled-clock regression checks an intermediate height before and after reversing and verifies the final collapsed height and child disposal.

The first final-code behavior run completed all five motion tests, all three selection tests and seven project-card tests before MuMu system_server crashed. Its native SIGSEGV stack points to com.android.server.wm.TaskUtils.shouldIgnoreDesktopHomeOcclusion during Activity finishing. Framework recovery returned to Owner and reported the old synthetic user 23 as MANAGED/non-switchable. No app data were cleared; a new owned secondary user 13 was created in the same running emulator and identical density/font/rotation settings restored. Final verification runs after Gradle completes. The crash is not counted as a passing batch, nor claimed fixed by this UI change.

MuMu recovery left a new secondary user unable to start ActivityScenario (cross-user package access SecurityException before UI). Final full validation therefore uses the existing public Monica_Issue136_API_32 AVD. A first launch collided with a MuMu ADB port and was restarted on available 5580/5581; no other MuMu was changed. User limits prevented adding secondary/guest fixtures, so isolated task-specific package IDs were installed in existing test user 10, verified absent beforehand; that user and its other applications are retained. An API35-only notification grant in the local driver was gated to API33+ after API32 rejected it. No test assertion or application permission was loosened. Final behavior runs use a different emulator; the final frame benchmark did not produce sufficient samples and is not a performance speedup claim.

## Final validation

- main: app/test build successful; 7 JVM and 16 device methods passed (five motion, three selection and eight project-card tests). Final test-only rebuild: 99.7 s.
- fd: app/test build successful; 7 JVM and 16 device methods passed (five motion, three selection and eight project-card tests). Final test-only rebuild: 63.4 s.

Main first API32 batch: 15/16; the existing editor reopen test did not yet expose the second password field to scroll semantics. One isolated same-code/same-APK rerun passed in 17.492 s. The isolated pass does not resolve the underlying editor/test readiness issue; this is recorded as a limitation, not a fixed application defect or an initially all-green batch.

F-Droid first API32 batch: 15/16; the existing large-text detail regression could not locate the second password tag while scrolling. The same APK passed once in isolation in 12.4 s; final evidence retains both outcomes. This detail route and editor were not changed. Neither edition is described as an initially all-green batch.

Final API32 real-frame sampling failed its minimum-frame assertion on cold expansion; it is not counted as passing or used to claim a speedup. The final controlled-clock tests verify intermediate expansion and reversal positions, exact settled/reduced-motion heights, immediate host removal, manual-stack actions and large-text selection. Initial child-composition stalls remain unresolved.

Checked final collapsed, intermediate, expanded, large-text and manual-stack screenshots locally. No screenshots or user data are committed. Both editions share five byte-identical source/test paths. Existing operation callbacks are unchanged (24 automatic, 8 manual). F-Droid metadata and six validation script tests passed.

Cleanup restored the original display/current user, removed only this task’s MuMu users and dedicated packages, preserved the reused AVD user 10 and other existing users, and left both emulators running. Verified superseded prior-task APKs were reclaimed; recent source/build/log/recovery material and all failed evidence remain local. No tag, Release, production database operation or APK delivery.
