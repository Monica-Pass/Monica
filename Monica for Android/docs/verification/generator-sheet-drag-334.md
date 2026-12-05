# Generator sheet drag stability, 1.0.334

The shared password/username generator sheet could repeatedly snap back during a downward drag when its content was just taller than the available viewport. Material 3 consumes top insets according to the sheet offset. As that padding shrank, the weighted scroll content switched from constrained to wrapped height, rebuilding the expanded anchor and resetting the drag position.

The fix consumes the status-bar inset before the draggable sheet layout with `Modifier.statusBarsPadding()`. The content viewport and expanded anchor stay stable during dragging. The original scroll behavior, spring motion, IME handling, generation controls and explicit apply callback remain in place. No database, cryptography or authentication code changed.

## Verification

- Negative control: existing main code on MuMu Android 35/x86_64, Chinese locale, 864x2090 pixels at density 400. The sheet repeatedly moved from 40 pixels back to 0 during a continuous downward gesture. A regression assertion on the actual sheet surface failed at that exact transition.
- Ordinary and F-Droid Debug app/test builds succeeded with identical shared source hashes. Each final pair passed all 17 generator instrumentation tests at the reproducing portrait dimensions and one actual landscape drag at 2090x864. The drag test also checks that the sheet really moved and does not snap back while the pointer remains held.
- Existing tests cover generation modes, explicit email input, saved suggestions, length/minimum controls, invalid input, double font size, RTL, Back, intermediate spring frames and reduced motion. Both release-note files and F-Droid version-code-42 changelogs are synchronized; metadata validation and six metadata-script tests passed.
- Initial exploratory tests sampled the inner content, which stays stationary while top insets are consumed, and therefore missed the surface reset. After recording the surface and scroll range, the boundary was reproduced and the assertion corrected. One exploratory run lost its Compose hierarchy; its original log is retained and it is not counted as passing.
- During final orchestration, a landscape run was started before the preceding portrait process completed, interrupting the portrait runner after 16 methods. That interrupted batch is excluded. The device driver now takes an exclusive file lock; the same APKs were rerun serially without production or test-source changes.

This uses synthetic local data and an emulator. It does not measure physical-device frame rate or claim Release/R8/OEM validation. User video frames and test screenshots stay outside Git. Build output and retained incremental caches are physically on D:, and original MuMu users, configuration and data are preserved.

Exact build hashes and test results are in `generator-sheet-drag-334-results.json` beside this report.
