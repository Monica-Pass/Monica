# Note Edit/Preview switch — 1.0.334 (unreleased)

The note mode selector now moves one filled capsule between stable equal-width tabs. Inner and outer contours are pills with consistent inset. At normal text size, the visible track is reduced from 56dp to 36dp; each tab retains a 48dp touch height. Text, icons and horizontal padding are compacted, and large text can grow the row. The shared component covers normal and fullscreen editing, supports RTL and large text, and keeps existing tab semantics and touch targets. The indicator uses the theme spatial spring and reads position during drawing, without relaying out the editor every frame.

The selector follows the user's reduced-motion preference and system animator setting independently of the host's shared-transition safe mode. With motion disabled, its position follows selection directly. Rapid reversals retain the ongoing animation position.

Only the mode selector and imports changed in production code. Note body/preview rendering, editor state, formatting, save/back callbacks, database and storage code are unchanged. Existing note UI fixtures also accept an explicitly named disposable test package, while preserving their original secondary-user guard.

## Verification

- main Debug app and test packages built in existing D-drive directories: 40.795 seconds.
- 10 NoteEditorViewModel JVM tests passed.
- 3 rendered-motion tests passed: intermediate frames, quick reversal, RTL at 2x text, 48dp touch targets, selected-tab callbacks, shared-transition protection and immediate reduced-motion position.
- 8 existing editor UI tests passed: real synthetic note save/reopen, title/body/tags/favorite retention, preview task toggle, fullscreen/back, embedded metadata, formatting, custom-field confirmation, gallery cancel, keyboard layout, Chinese dark theme and large light theme.
- Matching shared file hashes across ordinary and F-Droid editions; F-Droid metadata checker and 6 gate tests passed. Device display and original users preserved. Disposable packages removed; existing MuMu remains running.

First main motion run: 1/3 passed. Reduced-motion position initially used asynchronous snap animation state; changed it to immediate state. The other failure was a 1.45px red-pixel centroid shift caused by masked pixels; measurement now uses capsule bounds midpoint with the original 1px endpoint tolerance. Intermediate-frame and reversal assertions remain. A later compact-layout test exposed the strict red threshold rejecting pixels under the click ripple; the mask now detects red dominance while excluding the gray track and black text, preserving position tolerances. Two full editor batches and one diagnostic failed the keyboard condition with the pre-existing Sogou IME: it reported visible but showed no keyboard. The existing fixture IME supplies a real keyboard window; original IME and hardware-keyboard preference are restored after each batch. Original failures and pre-fix build/source hashes are retained locally. Final packages were rebuilt and tested in both editions.

## Limits

MuMu Android 35/x86_64 Debug with synthetic notes only. This validates rendered intermediate positions and editor behavior, not physical-device frame rates or OEM/R8 behavior. Screenshots stay local. No release, tag or APK delivery.
