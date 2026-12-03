# Common account and entry generator M3E verification — 1.0.333

The Common Account Info page and the entry editor credential generator now use M3E tonal surfaces, connected option groups and accessible controls. The generator retains its anchored mode switch; each mode has a full label and icon, with a selected check and tonal highlight. The result card, refresh/use actions, saved suggestions and length controls use the same visual language.

The account page groups its billing address summary, location and removal actions, followed by filter chips and connected template rows. Template content wraps fully. Create stays in a reserved bottom bar so it does not cover the last list item. Edit/delete and address actions retain their existing callbacks and confirmations.

## Scope and invariants

- No database, schema, migration, encryption, preference format or editor persistence changes. CommonAccountPreferences, PasswordDatabase, GeneratorPreferences and AddEditPasswordScreen match the pre-task hashes in the accompanying results.
- Generation defaults, input validation, generation effect, count ranges/setters, drag deferral and the apply gate retain their original logic. Generated results remain in memory until the existing Use callback. Invalid input cannot apply a stale result.
- The 96dp result viewport/autofit and fixed font-aware suggestion heights remain. Email uses the explicit Material3 field, avoiding the package-local saved-state wrapper.
- Caller density and RTL are restored inside the modals. Trigger text yields space to its chevron; the selected menu check occupies the leading icon slot to avoid clipping at large text sizes.
- Account UI coroutine continuation explicitly uses Main.immediate following a device failure in the Toast continuation; the preference mutation expressions are unchanged.
- Four shared source/test files are byte-identical between ordinary and canonical F-Droid. Existing string resources are reused; no version increment or release.

## Final verification

| Edition | Locale | JVM | MuMu instrumentation | Runner time | Final incremental build |
| --- | --- | --- | --- | --- | --- |
| Ordinary | English | 18/18 | 17/17 | 21.155s | 43.232s |
| F-Droid | Simplified Chinese | 18/18 | 17/17 | 19.905s | 42.744s |

The final build invocation packages both app and instrumentation APKs and runs the four relevant JVM suites. Incremental tasks reuse unchanged production output. Each installed app/test APK was checked against its build SHA256. Source hashes were frozen before/after builds and checked again for this report.

The 17 device tests cover ten generator cases, five actual account-page cases, encrypted preference reuse and unreadable migration preservation. Coverage includes mode changes, PIN/phrase/email generation, invalid input, refresh/use, slider drag deferral, result autofit, stable suggestions, template creation/edit/cancel/delete confirmation, billing address cancel/save/remove, empty state and RTL. UI fixtures cover light/dark themes, 90% and 130% interface scaling, generator 200% font and template 150% font. Largest-scale trigger/menu and representative native pages were inspected locally. Screenshots and editable Canvas designs remain ignored and are not published.

## Earlier failures and corrections

1. An import cleanup removed Kotlin getValue/setValue delegates; the first compile failed. Restored imports before successful packaging.
2. Initial account-only device run passed 4/5 (10.312s). The address-save Toast resumed on a DataStore worker under Compose test scheduling. Explicit Main.immediate UI scope fixed it; the original failing source was reconstructed and matched its build hash.
3. First integrated main suite passed 16/17 (33.429s). Espresso Back targeted an unfocused Activity while the popup held focus. Native instrumentation Back replaced that driver; dismissal, unchanged result and no-apply assertions remain. Screenshot review also found a clipped chevron/trailing check, fixed through reserved chevron space and a leading selected check.
4. Two subsequent main suites passed 16/17 (18.839s and 20.647s) because the decorative chevron was checked through the button's merged semantics. Moving the check before popup opening alone did not resolve it. A diagnostic screenshot confirmed the visible chevron; that diagnostic run failed at a logging query that assumed one root when the modal had two. The final test reads the icon's unmerged semantics before opening the popup, preserving visibility/width assertions. No additional production change was needed for these test corrections. Original failure logs and diagnostic sources remain local.
5. First Chinese F-Droid run passed 16/17 (20.350s): generic TextLayoutResult.hasVisualOverflow reported overflow despite a fully visible label. A targeted diagnostic reproduced it: text size 588x144 versus retained paragraph measure width 608, no exceeded lines. Native screenshot showed all six characters. The final check validates every rendered line's left/right/top/bottom bounds, no ellipsis, no exceeded lines and complete text consumption, allowing only one pixel for integer rounding. Production UI is unchanged for this correction. The targeted diagnostic failure remains recorded.

## Limits and cleanup

These are synthetic MuMu API35/x86_64 Debug checks, not physical-device/OEM, release/R8, live geocoder or measured FPS validation. No user database was used. Existing generation workflow and storage were preserved rather than making performance claims.

Only this task's isolated secondary user and test application packages are removed after evidence extraction. Original users, app data and emulator disk/configuration are preserved; display overrides are restored and MuMu remains running. Final app/test APKs stay at their original local build locations without delivery copies. Recent logs, failed diagnostics and recovery sources are retained.
