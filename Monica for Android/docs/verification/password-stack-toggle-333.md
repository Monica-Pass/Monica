# Password stack animation setting · 1.0.333 (unreleased)

The main screen intentionally supplies `LocalReduceAnimations=true` to disable shared transitions, while `LocalExpansionAnimationsEnabled=!settings.reduceAnimations` separately controls local expansion. The preceding stack animation change read the former flag, so real main-screen stacks immediately switched endpoints. Its isolated component tests omitted this provider configuration and missed the regression.

This fix uses the local expansion preference for automatic/manual stack content and decoration. The refresh-rate helper accepts an explicit animation policy; stack callers pass the same expansion preference, retaining system-animation, power-saving and existing window-preference checks. Other callers keep their existing default behavior. MainActivity's shared-transition policy and all database, authentication, grouping and operation callbacks are unchanged.

## Reproduction and verification

Before changing production code, the existing motion regression was run with the actual main-screen provider values on the public API32/x86_64 emulator. It failed as expected: collapsed height 84 dp, sampled opening height 457 dp, full height 457 dp. The intermediate state was already the endpoint. Original failure output and source/APK hashes are retained locally.

Final device regressions use those same provider values. They check intermediate expansion, ordinary collapse and interrupted reversal; both immediate directions with reduced motion; enabling/disabling motion during expansion; immediate removal of sensitive content with its host; large-text click/selection; manual-stack expansion and group selection; and the production VaultV2PasswordStackCard wrapper's expansion/collapse. The benchmark fixture now also supplies the real provider values, but this task does not claim a real-frame benchmark or measured FPS improvement.

- main: app/test build and 7 JVM tests passed; final full device batch 19/19 in 62.412 s. Final test rebuild 49.7 s.
- fd: app/test build and 7 JVM tests passed; final full device batch 19/19 in 77.374 s. Final test rebuild 54.6 s.

The first fixed-code main batch was 18/19. Its reduced-motion test changed the preference and expansion target in one snapshot, creating AnimatedContent at the requested endpoint. The fixture now settles the disabled collapse, enables motion, verifies it remains collapsed, and then requests expansion as a separate UI event. The intermediate-height assertion remains. No production code was changed; app SHA256 stayed identical. Both editions then passed complete 19-method batches. All failures and the corrected test source are retained.

The running MuMu API35 instance was checked and preserved. In this same session, its system_server crashed during ActivityScenario finishing, and a subsequent owned secondary user could not launch ActivityScenario due to cross-user permission errors. Those failures are retained in the preceding task; they have not been fixed or counted as passing. This task reuses the already-running public API32 AVD and its existing user 10, installs only previously absent dedicated test packages, and uses wholly synthetic entries. System animator scale is set to 1 for validation and restored afterward.

Checked local screenshots of collapsed, intermediate opening/closing, expanded, manual, overview and large-text states. Six shared source/test paths are byte-identical. F-Droid metadata and six validation-script tests passed after shortening both changelog entries to the existing 500-character limit. The old local F-Droid documentation entrance is synchronized while retaining its warning that its historical source checkout is still 323.

These are synthetic component/wrapper tests under the main-screen providers, not an authenticated end-to-end MainActivity session or a physical-device/R8/high-refresh benchmark. Initial composition stalls and physical-device smoothness are not claimed resolved by this flag fix. The original frame benchmark limitations remain.

Restored both users' display state and system animation scale, removed only the dedicated test packages, preserved every existing user/application and left MuMu and the public AVD running. Reclaimed 214,932,206 bytes of verified superseded previous-task APKs; current app/test APKs and all recent source/build/log/failure/recovery material remain local. No database changes, tag, Release or APK delivery.
