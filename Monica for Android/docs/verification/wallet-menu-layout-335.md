# Wallet field-menu layout — 1.0.335

Verified 2026-12-12 in the ordinary and canonical F-Droid editions.

## Cause and fix

`WalletHeroSpotlightTile` and `WalletBentoMetricTile` emitted their popup host before the tile Surface. Opening the Compose Popup inserted its zero-size anchor into the outer spaced Column or weighted Row. The extra child introduced a gap or changed the paired tiles' widths. Move each host inside its existing Surface so the parent retains exactly one layout child per tile. Card artwork, bottom action strip, animations, copy/visibility behavior and data handling are unchanged.

## Evidence

- Against the unfixed main application, all five new component regression tests failed (5.755 s). Coordinates showed 5 px vertical shifts or 2–5 px horizontal shifts, matching the reported symptom. The application APK was reused from the preceding accepted quick-setup task without copying it.
- Fixed main: 8/8 instrumented tests passed, 9.564 s. Fixed F-Droid: 8/8 passed, 9.958 s.
- Five tests exercise the production cluster: card-number touch, expiry touch in a weighted pair, protected-CVV menu, 300 dp stacked layout and 1.5 font scale. Field-label and following-section rectangles must be identical before opening, while the popup is visible, and after Back dismisses it.
- Two tests exercise actual BankCardDetailScreen and DocumentDetailScreen with synthetic records, checking the field marker and both toolbar/card titles. The existing expired-card/CVV-hidden test also passed.
- The first fixed main run passed 6/8. The two new whole-page tests used an ambiguous title selector (toolbar and artwork both contain the title). The corrected tests assert both title positions plus the field marker, without weakening coordinate assertions or changing production code. The final complete runs above passed.
- Main and F-Droid application/test builds succeeded in 90.9/94.0 s. Final test-only rebuilds after the selector correction succeeded in 79.7/39.3 s. Three changed Kotlin files are byte-identical across editions; installed APK SHA-256 values match the final outputs.
- Before/open root captures were pulled for all five component scenarios in both editions. Reviewed comparison images show stable underlying geometry and masked CVV. Root captures exclude the separate popup window; popup visibility is asserted separately by instrumentation.
- F-Droid release metadata validation and its six script tests passed. Chinese/English 335 notes and F-Droid code 43 summaries include the fix.

## Scope and cleanup

MuMu API 35/x86_64, isolated debug package IDs, synthetic data in task-owned Android user 15. No user database was opened. This does not establish physical-device/OEM/R8 coverage. The test user was removed (the first immediate removal failed; a forced stop followed by removal succeeded), user 0 and the original 454x454 display override were restored, and MuMu remains running.

Detailed logs, build results, source/APK hashes and storage records are local in `.codex-tasks/20261212-wallet-menu-shift`; images and the four unique final acceptance APKs are in `D:/MonicaEvidence/20261212-wallet-menu-shift`. Reused incremental build directories and original failure logs are retained. No installer delivery or release publication.
