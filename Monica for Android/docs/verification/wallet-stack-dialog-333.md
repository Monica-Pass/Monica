# Wallet stack management — 1.0.333 (unreleased)

## Behavior and design

The management dialog now uses the existing BlurredDialogSurface, also used by update dialogs: 24dp activity blur on supported Android 12+ hardware rendering, a separate secure-policy-inheriting dialog window, and dim fallback elsewhere. It releases its backdrop request immediately when dismissed or removed by its parent.

A Sunny header glyph, live count, grouped 24dp outer/4dp inner row corners, 3dp spacing and filled Save action replace the standard AlertDialog layout. The lifted row gains elevation and a secondary-container background; its facing neighbor corners open through the shared directReorderShape. Motion respects reduced-motion settings. Only title and type icons are shown, without newly exposing card numbers or private document/address data.

Long-press anywhere on a row or drag its handle directly to reorder. No visible up/down buttons or separate sorting mode remain. Accessibility custom actions still provide moving up/down. Stable member IDs and the shared queued reorder scroller support movement beyond the viewport; fixed header/footer keys cannot become members. One bounded LazyColumn scrolls the title, explanation, members and dissolve action; the wrapping Cancel/Save footer remains outside it.

Order and removals remain a rememberSaveable draft. Save passes the complete ordered membership to the existing repository, including unavailable cards. Cancel/Back discard the draft; save failures retain it for retry. While saving, drag, removal, dissolve, cancel and Back are blocked. Existing behavior for fewer than two members and immediate explicit Dissolve remains. Removing membership or dissolving the group never deletes the underlying cards. No repository, format, authentication, decryption or vault-write changes were introduced.

All 19 existing resource configurations now explain long-press dragging and that removed cards remain in the wallet. The three changed Kotlin files are byte-identical between ordinary and F-Droid; each resource file is frozen separately to preserve pre-existing edition-specific text.

## References

Visual and interaction references were ImageToolbox commit ab763ce76effd13ae3b8c7cfea37835eb9e0f8b9: FileReorderVerticalList, AutoCornersShape and EnhancedAlertDialog. Implementation reuses Monica components and its existing reorderable dependency; no reference source or new library was imported. The editable local M3E Canvas was previewed before implementation. Remote icon/font loading was unavailable in that preview; actual Android captures supply visual evidence. Sketches and screenshots stay local in ignored design directories.

## Verification

MuMu Android 15/API35/x86_64 instance 0 was reused, with a temporary 630x1260 / 280dpi display (360dp phone width). All original Android users and existing applications were retained. New isolated app/test package IDs were confirmed absent in every user before installation; installed APK SHA256 values match the build receipts. Only synthetic titles and temporary repository preferences are used.

- main: initial app/test build and JVM run 722.248s; final test update and full incremental validation 51.892s; 15/15 projection JVM tests; 17/17 device tests (10.845s runner).
- fd: initial app/test build and JVM run 408.249s; final test update and full incremental validation 48.489s; 15/15 projection JVM tests; 17/17 device tests (10.770s runner).

Ten new Compose methods cover real handle dragging in both directions, whole-row long press and pointer tracking, cancellation/reopen, draft removals down to zero, unavailable-member retention, saving guards/Back and retry, accessible moves, saved-instance restoration, long-list edge scrolling, light/dark/Amoled, 1.8x font scale, RTL, short-height scrolling, explicit dissolve and parent removal. PixelCopy checks the activity's alternating black/white grid changes from >180 red-channel range to <=25 with the dialog, then returns to >180 after dismissal and parent removal; dimming alone cannot satisfy this check. Seven existing real repository methods cover order/cover reopen, transfer/regroup, membership-only removal/dissolve, concurrent unique membership and legacy stack compatibility. Fifteen JVM methods cover projection/filter/sort identities and related stack behavior.

The first ordinary batch passed 11/17: the emulator's retained landscape orientation invalidated the fixture's assumption that the first three rows and dissolve action were visible. Locking user rotation alone still allowed the launcher's landscape request between tests; the second batch passed 14/17 with capture/grid timing failures and the edge-scroll assertion. Temporarily fixing orientation to the recorded user rotation resolved capture/grid failures in a targeted run (2/3). The remaining edge test waited for row 12, an intermediate viewport that semantics synchronization could skip. A diagnostic run proved the actual final order was [2..20,1], with all members intact and rows 14..20 visible. The test now waits for the terminal row 20 and also asserts unchanged relative order of all other members, retaining the same eight-second limit. Screenshot capture explicitly awaits Compose idle. No production source or app APK bytes changed during these fixture corrections. Original failed logs and initial build hashes are retained locally; the final complete batches below are the acceptance results.

This is synthetic Compose-component and metadata persistence testing on MuMu, not physical-device/OEM, full authenticated wallet navigation, real TalkBack traversal, real card/vault data or R8 certification. The parent-removal test models lock/navigation disposal; it is not a new authentication integration test. API<31 fallback is inherited from the unchanged shared dialog helper and was not rerun on an older device.

F-Droid metadata and six release-validator tests pass. Both editions remain unreleased 1.0.333 (ordinary code12 / F-Droid41); no tag, release or APK delivery. Original display settings are restored after tests; only this task's initially absent isolated packages are uninstalled. MuMu remains running.

## Tested package hashes

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `b0b476f10e2be444621cbb1dd696ae67bd9aef3cc9723e3d56048a636ed669a2`
- main / app-debug-androidTest.apk: `c84dfa0e8faa9e518a45f7d4dae522e463c5acce65dfe72dea0ed00b29e67114`
- fd / Monica-Android-x86_64-1.0.333.apk: `16692c8a3125f142d95d5c2f049e0ed2c63d676216cf48580ed3aef670e71607`
- fd / app-debug-androidTest.apk: `73faa427f37c308d69cc5e153656e000c178978d24977b58a23a9c7f4b77fa43`
