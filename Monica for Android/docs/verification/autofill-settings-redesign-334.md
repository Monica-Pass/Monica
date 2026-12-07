# Autofill settings redesign — 1.0.334 (unreleased)

The active V2 settings page now groups system setup, passkeys, data sources, filling, matching, saving, OTP, keyboard options and exclusions. Sections open by default and can collapse; settings search reopens and scrolls to a hidden target without changing preferences. Source and save-scope pickers share the refreshed styling.

Claude Code was invoked with `--model default` to design and implement the actual page freely, with no Canvas or prescribed layout. The first stalled session was restarted; its logs and eight late resource writes were retained. Provider logs use inconsistent model aliases, so the evidence establishes the CLI invocation, not an independently verified backend model identity.

## Functional review

- All 33 original Setting references, 25 preference mutation names and existing tags remain in the active page and its dedicated components. Backend, KDF, vault format and autofill-engine code were not changed.
- System/provider/keyboard/protection/browser destinations, authentication and retention dependencies, notification permission callbacks, source availability and explicit save/cancel behavior were checked. Choosing a source or searching does not clear missing registrations.
- Codex corrected maximum-width modifier order, diagnostics with recommendations but no compatibility issues, localized OTP duration, reduced-motion color feedback and RTL back navigation.
- Landscape testing exposed the save-scope list pushing its footer outside the screen. The list now uses remaining height and scrolls its description, leaving Save/Cancel reachable. The blacklist list also reserves footer space.
- The user flagged the grey square around the sheet handle. Material 3 1.5.0-rc01 wraps the official handle in a rectangular clickable/tooltip target. Its bounded interaction state layer was visible in the supplied image. The shared wrapper scopes a round, unbounded Material ripple to that target and restores the caller's indication inside sheet content. The official handle, click and accessibility-dismiss actions remain.
- Eight new strings are complete across 22 resource directories; defaults and formatting placeholders were checked. Both editions retain their existing OneDrive/search catalog differences.

## Validation

The old F-Droid layout passed 26 device methods before implementation. Final ordinary and F-Droid Debug builds each pass 19 JVM tests and 32 device methods on MuMu API 35/x86_64. The result JSON lists exact batches, source/APK SHA256 values and build logs.

Coverage includes independent persistence of 19 switches, authentication parent/child behavior, notification callbacks, all management destinations, collapsed-group search without remounting, source/scope selection and cancellation, missing registered sources, multilingual search, Chinese portrait/landscape and Arabic dark 1.5× text at an effective 0.9 interface scale. Section tests measure intermediate heights, following-content movement and reduced-motion endpoints. Handle tests inspect hover pixels and exercise click/accessibility dismissal.

Initial failures are retained rather than omitted: one VM heap reservation failure and one missing experimental-API opt-in in the new handle test; the actual landscape footer defect; a save-scope test host recreated during rotation; an old test assuming an offscreen lazy row was already composed; and a reduced-motion test allowing only one frame for composition/disposal. The host now waits for portrait focus, lazy rows are found by scrolling their list, and no-motion endpoints allow two frames, as the existing expansion tests do. Assertions of selection, persistence, cancellation and final geometry were preserved.

Final Chinese/Arabic/landscape screenshots and the handle crop remain local, outside Git. F-Droid metadata and its six script tests pass; bilingual 334 notes and both F-Droid changelogs are updated without changing existing issue/PR references. No release, tag or APK delivery was performed.

## Scope limits and cleanup

These are actual production composables hosted in an isolated test Activity and synthetic data. Permission callbacks are simulated and outgoing Intents inspected; this does not prove OS/OEM settings dialogs or end-to-end autofill. Animation geometry is checked, not a physical-device frame-rate guarantee. No R8 validation was required for this UI-only change.

Only the four task-created packages are removed. Original users, IME, autofill provider, display density/size, rotation, font and animation scale are restored; MuMu and other pre-existing emulators remain running. Recent sources, build intermediates and failure evidence are retained; only verified superseded APKs are reclaimed.
