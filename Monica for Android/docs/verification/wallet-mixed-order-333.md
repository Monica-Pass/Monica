# Wallet mixed ordering and full selection covers — 1.0.333 (unreleased)

Collapsed stacks in wallet selection now reuse the exact normal stack artwork and aspect ratio, without the exposed backplates or their bottom spacing. The checkbox occupies the top-right slot with the same 16dp inset as a single card. Selection counts, expand and management controls remain available; management is to the left. Tapping the cover selects or clears all visible members, including the partial-selection state. Expanded groups retain their existing member rows.

Stacks and independent cards share one ordered list; the separate independent-card section is removed. Each stack occupies its earliest visible member's position while its internal order and saved cover remain unchanged. The Kotlin projection and validated native decoder produce the same mixed order. Local drag order updates immediately while membership projection remains off the UI thread. An expanded group remains contiguous, and drops onto a member resolve to the whole group.

Dragging uses the existing SecureItem sort-order write and filtered-order merge. Hidden filtered items retain their slots. No stack membership, cover, encryption, authentication, repository format or Rust/JNI encoding was changed. A viewport request applied with the reordered composition prevents the old first visible key from moving the viewport when the first row is dragged.

## Verification

Both editions were built with JDK17 as actual x86_64 Debug app/test APKs, installed with matching SHA256 values, and tested on the existing MuMu API35 instance. Tests use isolated, initially absent package IDs, synthetic card data, an in-memory Room database and owned stack preferences. Ten shared Kotlin source/test paths are byte-identical between editions. Editable Canvas and device captures remain local in ignored design directories.

- main: final app/test/JVM build 100.180s; 46 JVM tests passed; 17 device methods passed in 19.134s runner time.
- fd: final app/test/JVM build 96.085s; 46 JVM tests passed; 17 device methods passed in 17.844s runner time.

The actual CardWalletScreen tests drag stacks and independent cards in both directions, assert persisted Room order, leave selection and recreate the screen, and compare unchanged stack membership and covers. The mixed case explicitly verifies stack → single → stack and checks the checkbox centers align within one physical pixel. Existing drag-overlap assertions confirm the selected card paints above its neighbor. Whole-group and partial selection, expand/management actions, filtered groups, long-press scroll anchoring, native/Kotlin parity and off-main projection are covered.

Cover tests compare the normal and collapsed face dimensions, assert no backplate space, and compare the lower artwork pixels exactly. Light and black-background dark themes, including 1.5x font size, retain selection and reachable controls. Synthetic mixed-list, drag-overlap and dark large-font captures were inspected. This is emulator and standalone real-screen/component testing, not physical-device/OEM, production-vault, full authenticated navigation, TalkBack traversal or R8 certification.

The first ordinary build generated the app but failed test compilation because a new synthetic bank card omitted required expiry fields; the fixture was corrected. The first device batch passed 16/17: first-row dragging followed the former first key, so the overlap assertion failed. The viewport fix retains that assertion. A subsequent isolated test failed before entering the page because its standalone host lacked accepted secure-storage startup preparation; cleanup then reported Compose-not-idle. The fixture now explicitly runs the existing startup preparation. On the final APKs, the isolated first-row test passed and the full 17-method batches passed in both editions. Original failures, build receipts and diagnostic captures are retained locally; none of these failed runs is counted as acceptance.

F-Droid metadata and all six release-validator tests pass. The current version remains unreleased 1.0.333 (ordinary code12 / F-Droid41), without tags, publication or APK delivery. Only the task's isolated packages were removed; original users and app data were preserved. Display size and rotation were restored, and MuMu remains running.

## Tested package hashes

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `4ac2d35291083b6daccf815028b614fbe129c18a3ef3a7f88a0e8d3a5b536c7b`
- main / app-debug-androidTest.apk: `6eb438dc4bc91953d45f65746912f9f4317fd8e5e1c1e381c1b9506460a96ca0`
- fd / Monica-Android-x86_64-1.0.333.apk: `488dac65248842c3adde96090297ac9b632e8131b698ef540f213ea09bcb3afb`
- fd / app-debug-androidTest.apk: `760e815ef53ad428a2e421f32fa65fe7796d6b7236e07f4eeba84c0eba99f55b`
