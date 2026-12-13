# Android 1.0.335 · Autofill verification in landscape

## Failure and change

The Android 17 report showed repeated starts of the verification activity, including starts within 16–22 ms of a log entry indicating that a dataset was ready. That entry precedes the last authorization checks. It does not prove that the form received the result or that the fingerprint sensor failed.

The direct suggestion callback previously used an unspecified orientation. Recreating the activity initializes verification again. Both the callback and the full picker now follow the activity behind them and let Compose handle changes in orientation and screen dimensions. Each new selection still gets a fresh activity result record. No verification result is saved across requests.

A separate cancellation test found that a KeePass read could finish decoding after caller authorization was revoked. The result was withheld, but the decoded database could remain cached. The full read now checks caller authorization at the service boundaries, where failure invalidates the cache. Initial per-entry traversal retains the inexpensive cancellation and lock checks.

## Verification

- Used synthetic credentials, a separate Android user, MuMu API 35 x86_64 and Debug builds. Checked the packaged manifest for both activities, including their non-exported status and default launch mode.
- Before the change, the standard Android build reported unspecified orientation for the landscape callback. During a forced rotation the same callback record was destroyed and recreated, and the verification UI disappeared. The portrait control passed. An earlier attempt obscured by an emulator overlay was discarded.
- The final targeted run passed 46 JVM tests and 33 distinct device tests across separate instrumentation invocations. The landscape form used the Android autofill service and an actual KeePass entry. A single verification activity returned both expected fields. Rotating during verification retained the activity and cancellation returned no dataset. Revocation while the provider was blocked left no usable decoded cache.
- The device tests include 15 AndroidX biometric prompt lifecycle tests with injected events. The emulator had no enrolled fingerprint sensor. Autofill used Monica master-password verification. The public API 32 emulator process was present but refused the ADB connection. The original Android 17 device and its fingerprint UI were not tested.
- A broader initial JVM run passed 60 of 63 tests. Three existing source checks in `BiometricUnlockRegressionGuardTest` expected different code for Bitwarden TOTP storage, wallet transfer comparison and post-fill OTP handling. Those checks and implementations are unchanged. The final targeted set excludes that class.
- In a combined device run, the second framework case after cancelling the picker could not find the suggestion menu. The portrait case and the remaining ten tests passed separately on the same final APK. An earlier combined run had also missed the menu in the manual picker test, which passed separately.
