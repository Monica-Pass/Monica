# Unified live notification fill in 1.0.333

The former Active fill notification and Live notification fill settings now share one switch in Autofill & Passkeys. Either existing opt-in remains enabled; both legacy keys are updated together, including when disabling the feature. The nine combinations of absent, false and true values are covered against the actual DataStore.

Android autofill can create the offer without accessibility. An already-enabled accessibility service remains an optional trigger for compatible forms. The two sources suppress duplicate offers for the same application. Both use the existing optional Live Update enhancement on supported systems.

Opening the notification presents the normal authenticated picker without an accessibility setup dialog. Choosing Accessibility fill checks the service and offers setup only when needed. Cancel keeps the picker available for selection, details and copying. Notification actions identify the accessibility method explicitly; ordinary system autofill keeps its original actions. Saving a new entry returns to the notification picker so filling remains an explicit choice.

Existing source, session, lock, expiry, cancellation and destination checks remain in place. Disabling the unified switch dismisses both notification types and revokes the current system-triggered offer. Settings search exposes one notification entry. All 22 localized descriptions and the unreleased ordinary/F-Droid notes are updated.

## Verification

Both editions built their Debug application and instrumentation APKs separately, using x86_64 and the existing MuMu Android 15 / API 35 instance with synthetic data.

| Check | Ordinary | F-Droid |
| --- | --- | --- |
| Targeted JVM tests | 29 passed | 29 passed |
| Final device batch | 21/22 passed, 87.643 s | 6/6 and 16/16 passed, 23.703 s + 51.356 s |
| Ordinary-fill timeout isolated recheck, unchanged APK | 1/1 passed, 1.468 s | Already passed in batch |
| Settings search/navigation | 1/1 passed, 3.115 s | 1/1 passed, 2.757 s |
| Distinct device methods with a passing result | 23 | 23 |
| Final build | 148.541 s | 416.037 s |

Device coverage includes copying username/password without accessibility, real master-password verification, setup only on the explicit fill action, cancel and settings navigation, the optional accessibility trigger, duplicate suppression, disabling both legacy preferences, native and WebView login filling, billing-address filling, replacement forms, per-field authorization, cancellation, screen-off and offer expiry. Settings tests cover 1.7 font scale at 320 dp, a single switch/search entry, persistence and Activity recreation. Action-dialog tests retain ordinary autofill coverage.

The ordinary final batch timed out waiting for the ordinary Android suggestion when the notification option was off. The same final APK passed that method independently; the batch-specific cause is unconfirmed. The ordinary batch is not reported as entirely successful.

Earlier return/fill failures were affected by a MuMu store overlay in the task-owned Android user. The prior production baseline also failed under the overlay, then passed in 4.038 s after stopping that user's store process. Original failure logs and the window/screenshot diagnosis remain in local evidence. An earlier test compilation failure from a missing assertion import was corrected before the final builds.

All 36 changed shared source/test/resource paths were compared: 35 are byte-identical; the settings catalog retains its existing ordinary-only OneDrive entry. F-Droid metadata and its six validation-script tests pass. The task-owned Android user and test packages were removed, the original users preserved and MuMu left running.

## Final APK identity

| Edition | Application SHA-256 | Instrumentation SHA-256 |
| --- | --- | --- |
| Ordinary | `0304c14e48cdae0f263da47e1301e049b46085c2c1e5c1a00a8cd59af5e9248b` | `020a1fca49e8fdc1b9b9f3047a50e73f0d8dc086e28e783f84a89b13cab9dc72` |
| F-Droid | `26ea7dc485bfa7330341888ef628f1b6f8a648345c645f77a4dd2d138113e9f2` | `cd724fbe6ee4af4e1c188407fa351c9fe3314b56aefd15e0d44e9170e91a1957` |

This verification does not establish promoted notification appearance on Android 16/17 or OEM devices. The system can decline promotion, leaving the normal notification usable. No physical device, new standalone Chrome run or Release/R8 upgrade validation was performed in this task. The app version and target SDK are unchanged.
