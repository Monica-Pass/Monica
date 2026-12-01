# Live palette preview — 1.0.333 (unreleased)

Palette adjustments now theme the whole gallery, adjustment sheet and nested primary picker while editing. The custom five-seed editor also themes its page and dialog. This follows the state-driven preview behavior reviewed in ImageToolbox at `64c6dd7c0534032a91dbaff596735fda399ba557`.

The preview stays in the editor composition. Draft changes do not write preferences or publish a process-global theme. Save/Apply uses the existing settings callbacks; Cancel, Back and dismissal discard the draft. Cancelling a nested picker restores its opening color without losing other outer edits. The accepted draft bridges the asynchronous settings flow so saving does not flash the previous colors. Existing typography, shapes, light/dark/Amoled palette generation and reduced-motion animation rules are inherited. Picker content can scroll at large font sizes.

## Validation

- Ordinary Debug application and instrumentation build: 431.911s. After correcting test setup, incremental build: 82.406s; the application SHA256 remained identical.
- F-Droid Debug application and instrumentation build: 549.715s.
- Public API32 x86_64 AVD used because the running MuMu transport was online but its shell timed out. Guarded isolated app/test package IDs were absent in every original user before installation; no original application data was used.
- Ordinary initial device batch: 12/13 passed (runner 316.169s). The reduced-motion test froze the Compose clock immediately after clicking, before the sheet entered composition, so its slider lookup failed. Added an explicit slider-exists check before freezing the clock. Production code and next-frame assertions were unchanged. Final five live-preview tests: 5/5, runner 137.573s. Together with the eight unchanged passing regression methods, all 13 distinct selected methods have passing results; the initial batch was not all green.
- F-Droid final batch: 13/13, runner 224.828s.
- Pixel assertions cover actual page/footer/dialog colors, contrast changes with the finger still down, style/inversion, delayed settings publication, reset/cancel, nested hex/hue edits and restoration, custom Apply, exact black Amoled background, next-frame reduced-motion changes and Back dismissal. A 1.5 font-scale test checks an intermediate animated color plus scrolling into the picker.
- Existing palette tests cover all presets at contrast extremes, readable text and pure-black backgrounds; badge animation, OLED card contrast and two existing appearance/dock motion tests also passed.
- Five shared production/test files are byte-identical across editions. F-Droid metadata and all six validation-script tests passed; diff whitespace checks passed. No new strings or database changes.

Only synthetic Compose screens on API32/x86_64 Debug were tested. This is not a physical-device, OEM, R8 or performance benchmark. The existing unrelated `AppearanceMotionTest.darkOledTransitionRetainsContrastAndSettlesOnExactBlack` expectation mismatch (`#242424` versus the existing `#222222`) remains documented by the preceding task and was not selected or changed here.

The first ordinary build was stopped after D8 filled the 1536 MiB heap and spent prolonged time collecting. Its log and thread diagnostic are retained. The successful incremental build used a task-local 2560 MiB SerialGC setting; shared caches were reused and no clean build was run. The first failed device log and all final results remain local. Screenshots and the editable Canvas sketch remain in the ignored design directory.

## Exact tested packages

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `14aae6fd54a72826bb4ba72a20fafd86a39d4bd226667268b23323c716e2090a`
- main / app-debug-androidTest.apk: `842fd0b9fc730655b380fbc99564c0f8d9399212d753606767267734299ecbc7`
- fd / Monica-Android-x86_64-1.0.333.apk: `6f47b60c900c617ea5d7eac00b6314b97e582bdc419b514e4c967deeba3f728b`
- fd / app-debug-androidTest.apk: `6819e20f6aaaf11448f3e04ff7d25c8a59f8397a0ff54d2daab827c9302c671b`

No version bump, release tag or APK delivery. Original virtual machine users, settings and disks are preserved; the public emulator remains running. Only initially absent isolated test packages are removed. The earlier naming task’s MuMu user-15 recovery record remains pending while that unrelated transport is unresponsive.
