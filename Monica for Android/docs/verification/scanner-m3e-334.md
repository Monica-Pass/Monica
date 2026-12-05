# Scanner M3E — 1.0.334 (unreleased)

The shared scanner and Steam account controls now use M3E shapes, tonal actions and local spring feedback. The landscape controls use plain headings and a compact grouped layout, with the back button beside the viewfinder. Steam account selection removes repeated labels and separates unavailable-account information from the compact action row.

Claude Code (configured `default`) designed and implemented the UI. A second pass followed user feedback on oversized landscape controls and Steam account switching. Codex fixed Compose call-site compilation and connected local motion to the user preference, independently of the host's shared-transition safe mode.

## Behavior and scope

Exact source-block comparison confirms the camera session/lifecycle, gallery decode, permission request/public arguments and Steam account loading/selection/routing remain unchanged. The database and security layers are untouched. Existing resources cover all 19 language configurations; no new user-facing strings were added. Ordinary, authenticator, passkey and Steam callers retain their existing validators and callbacks.

## Verification

- main Debug app and instrumentation packages built on existing D-drive build directories; 96.242 seconds for the final build.
- 29 scanner/parser JVM tests passed.
- 11 UI tests passed: portrait/landscape, normal and 2x text, RTL, light/dark themes, return/gallery cancellation, long Steam account selection with gallery callback, clear viewfinder, short permission view, intermediate spring frames and reduced motion.
- 26 camera/session/routing tests passed: CameraX recovery, background/resume, late-result rejection, invalid and multiple candidates, callback failure recovery, OTP/FIDO routing, missing system handler, gallery decode and cancellation.
- F-Droid metadata checker and six validation-gate tests passed. Shared sources match across editions. Original MuMu users and display settings were preserved; only disposable task packages were removed and the emulator remains running.

Initial compilation failed at two Compose receiver/composable call sites; fixed before device testing. The first visual revision passed its functional checks, but the user rejected landscape proportions and oversized Steam account controls. Those screenshots and logs remain local; they are not final visual acceptance. Final images were reviewed separately. No screenshots or design files are included in this commit.

## Limits

MuMu Android 35/x86_64 Debug, synthetic accounts and QR codes only. Real CameraX frame delivery is exercised with replaced synthetic image pixels; this is not physical-camera/OEM or release-performance validation. Gallery callbacks use synthetic activity results, and Steam tests do not perform network login approval. Permission-view callbacks are tested; the existing system grant flow was not changed. No release or tag was created, and no APK was delivered.
