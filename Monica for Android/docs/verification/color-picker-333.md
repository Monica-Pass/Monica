# Color picker redesign — 1.0.333 (unreleased)

The palette primary-color picker and custom five-seed editor share a new Material 3 bottom sheet. A large two-dimensional saturation/brightness field and vertical rainbow hue strip replace the three plain sliders. The design reference was ImageToolbox at `64c6dd7c0534032a91dbaff596735fda399ba557` (`ColorPicker.kt` and `ColorTuplePicker.kt`). The HSV canvas implementation is independent; no source was copied and no dependency added. An editable local M3E Canvas sketch was prepared and its render inspected before completing the implementation.

The color cursor, exact hex value and existing whole-page preview follow pointer changes while the finger remains down. White, saturated hue and black endpoints remain reachable with the cursor visible. Gray/black values retain the chosen hue. Hex entry accepts six ASCII hexadecimal digits with optional #; malformed or incomplete text displays an error and disables Save. Copy and Paste read/write the clipboard only after an explicit tap. The opening/current color swatch resets the draft, quick swatches expose radio selection, and three accessible progress controls support assistive adjustments and keyboard arrows/Home/End. Hex text stays left-to-right inside RTL layouts.

Header and Cancel/Save footer are fixed around scrollable content; the sheet respects the keyboard inset. Save and cancel use the existing caller callbacks. Nested cancellation restores the opening color and retains other outer tuning changes; no new global preview state or preference write path was added. Existing translated strings are reused.

## Verification

- Ordinary Debug app/test final build: 84.461s; final 19/19 device tests passed, runner 406.669s.
- F-Droid Debug app/test build: 277.863s; final 19/19 device tests passed, runner 254.13s.
- Six new tests cover held pointer interaction through theme recomposition, actual gradient pixels and endpoints, hue touch/accessibility/keyboard, gray/black hue preservation, malformed hex, explicit clipboard operations with clipboard restoration, swatch selection, reset, save/cancel/back, saved-state draft restoration, 1.5 font-scale RTL and keyboard/footer visibility. The RTL test checks glyph positions, not only stored text.
- Thirteen focused existing tests cover page-wide and nested live preview, Save/Apply, cancel/Back rollback, delayed settings publication, reduced motion, large text, all preset contrast extremes, Amoled surfaces, badge and dock motion.
- Public API32/x86_64 AVD was reused because the existing MuMu API35 transport's shell timed out after a bounded six-second probe. App/test package IDs were absent in all original users before installation. No user account/vault data was used.
- Initial ordinary build (344.808s) and six interaction tests passed. Screenshot review then identified RTL punctuation ordering that the initial tests missed. The final change explicitly sets LTR hex text and adds glyph-position assertions. Hue pointer focus clearing was separated from keyboard/accessibility callbacks. Intermediate build receipts remain local; final test results apply to the exact package hashes below.
- Actual light, dark, large-font RTL and IME screenshots plus nested live theme screenshots are inspected locally and kept only under ignored design directories. F-Droid metadata, six release-validator tests, shared-file hashes and whitespace checks are verified before commit.

This is synthetic Compose UI testing on one API32/x86_64 Debug emulator, not OEM/physical-device, R8 or performance certification. No landscape or TalkBack application traversal was run; accessibility semantics and keyboard actions were exercised directly. The pre-existing unrelated `AppearanceMotionTest.darkOledTransitionRetainsContrastAndSettlesOnExactBlack` expectation mismatch remains unchanged and was not selected.

## Tested packages

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `cb7fb54894e2ca3e745d6a02c83a8271877b72d386ae578b77428e097194cb3b`
- main / app-debug-androidTest.apk: `afe2453533f8badd02417914bfa921263ab2adccbc23773fbc613f38e1b29a94`
- fd / Monica-Android-x86_64-1.0.333.apk: `884362853e67b3a8972c09fb24beb60e4fdfc946e81ebe955564aba97bc2df0b`
- fd / app-debug-androidTest.apk: `c82e7a0f544c92cecb23ff68f885f71605b41ff56973873c2edcc73298abfacc`

Both editions retain version 1.0.333 (ordinary code12 / F-Droid41), unpublished. No tag, release or APK delivery. Original AVD users and data disks are preserved; the emulator remains running. Only initially absent isolated test packages are removed after testing. Earlier MuMu recovery records remain retained while its transport is unresponsive.

Cleanup verified: four isolated application/test packages removed, original AVD user list retained, emulator left running. Four superseded APKs from the completed live-preview task were SHA256-checked and reclaimed (209,238,618 bytes); original receipts, logs, sources, build directories and recovery material remain. One final app/test pair per edition remains locally for acceptance.
