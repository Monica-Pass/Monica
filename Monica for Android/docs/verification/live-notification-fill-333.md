# Live notification autofill in 1.0.333

This report records the earlier implementation. The two switches and entry-time accessibility prompt described below have since been replaced; see [Unified live notification fill](unified-fill-notification-333.md) for the current behavior and its separate verification results.

Live notification autofill is off by default in Autofill settings. Enable Monica as the Android autofill provider and allow notifications. A notification tap now opens the existing Monica picker directly, with its normal identity verification. Returning the selected values to the original form requires Monica accessibility; without it, the picker explains setup and cancellation leaves the form untouched. Ordinary Android autofill does not need accessibility.

## Settings location

The switch lives under Autofill & Passkeys → Fill behavior, next to the separate active-fill notification switch. The preference and notification permission request are unchanged. On MuMu API 35, both builds passed the new search/navigation test and the all-language catalog test independently. The new test preloads the existing preference, follows search to the highlighted row without changing it, then disables it and checks that the neighbouring preference is unchanged.

The full settings-search class passed 16/21 cases in the standard build and 15/21 in F-Droid. Failures concerned package-specific HyperOS/backup fixtures, locating the backup folder and search focus on Back; F-Droid also had a catalog expectation failure. These full-suite runs are not counted as passing.

## Corrected regression

The previous notification opened an Activity that immediately finished. Earlier notification tests then tapped a second Android suggestion, so their successful fills did not establish that the notification itself opened the picker. The corrected single-tap test failed against the original production code in 22.779 seconds. The older seven-case/Chrome results are historical two-step results, not evidence for this implementation.

The notification now carries a one-use opaque token. Field identifiers, target metadata and accessibility node handles remain in process memory; notification extras contain no credential values. The offer expires after 30 seconds. Claiming it permits up to 60 seconds in the picker, with no extension on rotation; return after selection is limited to 8 seconds. Replacement, cancellation, disabling the option, screen-off and loss of the bound accessibility service revoke it. A process without the in-memory request rejects the token.

Before each write, the continuation checks authorization, lock generations, current selected data, the exact original window and field identities, and the observed browser address where supported. Native password actions retain their existing revision checks; native MDBX wallet selections reread the exact object and revision. Embedded wallet selections independently reread the selected origin and contents after picker disposal. There is no clipboard fallback or search for replacement destination controls. Individual field writes are not atomic; revocation after one write stops subsequent fields.

Android can request suggestions again when the same original form regains focus. During the bounded return, a request with the same component, field identities/metadata and web origins does not cancel the selected fill. Original Android suggestions remain available outside this return. System suggestion/IME windows are distinguished from another foreground application's window.

## Verification

Each edition passed 34 JVM tests, 14 device flow/guard cases, one notification-permission-denied case, and three wallet motion cases. See the [verification receipt](live-notification-fill-333-results.json) for methods, run times and APK hashes. Tests use synthetic data on the existing MuMu Android 15 / API 35 x86_64 instance, in a task-owned Android user. Both editions are built and tested separately. Failed intermediate builds and device runs remain in local evidence; the first iterations were not all green.

Failures exposed the old return-only entry, the picker's own verification field replacing the notification, native password fields reporting inputType 129 without isPassword, the original form's returning autofill request, system dropdown focus, and embedded rows' regenerated display timestamps. Test corrections also wait for accessibility unbinding, invoke the real Cancel button after it appears, and focus the intended field using accessibility actions instead of coordinates during rotation.

This is Debug/emulator verification. No claim is made for the user's QQ installation, physical Android 17 devices, high refresh rate measurements, Release/R8 upgrade behavior or a fresh standalone Chrome run. No cryptography, persisted storage format, target SDK or app version is changed.

## Card stack video follow-up

The user reported filename `Monica-Android-arm64-v8a-1.0.333-26120212-01.APK`. A previously supplied log for that name identifies git `ecc1198ce9`, built on December 2 at 10:42 CST. The stack reveal/reorder commit `284cbce733ab85eb0ddac09c4cf3ed1439e246d6` is later that day at 19:26 CST. The video APK hash is unavailable, so the filename alone does not prove the same bytes. Current production screen tests check intermediate stack opening/closing heights, drag lift/neighbor positions and reduced-motion behavior. No additional animation code was changed in this notification task; emulator tests do not establish performance on the user's device.
