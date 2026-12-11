# Android autofill menu corners and app icons — 1.0.335

Android owns the popup window. Monica now insets the list by 4 dp, uses 12 dp corners at its outer ends and 4 dp where rows meet, with a 2 dp gap between rows. Single rows are rounded on all four corners. Press feedback follows the same shape.

The old key badge picked a color by hashing the account label. The fallback key now uses one contrasting foreground and background per theme. With Icon Cards enabled, a native login linked to the calling app can use that app's own icon resource. The fill service already looks up the app for its display name; it passes the package and resource ID to Android without loading a bitmap. Web forms, known browsers, entries with a custom icon type, and entries without a matching app link use the key. The service does not open a vault, read an uploaded icon, or request a favicon to decorate a suggestion. Ranking, credential values and authentication are unchanged by the icon choice.

## What was tested

Ordinary and F-Droid debug builds, MuMu Android 15 / API 35, x86_64, isolated user, synthetic entries, Android's dropdown (not an inline keyboard). Each edition passed 60 targeted JVM tests and the following system checks:

- In both light and dark mode, the independent native fixture's purple star appeared on the linked login when icons were on. A second login with an uploaded icon override kept the generic key. Both used the key with icons off. Tapping each row filled its own expected username and password.
- The embedded website did not receive the host's icon, and selecting its recommendation filled the expected login. Grouped password and OTP selection, hiding the password generator when inappropriate, and typing with the vault locked also passed.
- The actual system popup was inspected in both themes, including its outer window. In the ordinary edition at 280 dpi, a scanline one pixel inside each end of the cards receded 14 px from both straight sides at the top and at the bottom. This checks the rendered corners on this emulator, not every OEM shell.

## Cost on the suggestion path

Same ordinary build, native form, two recommendations and light theme. Six runs each discarded one warmup per icon setting, then made four actual selections in off/on/on/off order. Medians below use 12 observations per setting; the service phase and menu observation are timed separately.

| Measurement | App icon on | App icon off |
| --- | ---: | ---: |
| Service: match entries | 12 ms | 12 ms |
| Service: build response | 13 ms | 13.5 ms |
| From focusing the field to observing the menu label | 360 ms | 351.5 ms |

The last measurement includes input and accessibility observation. It is a small local sample, not a zero-overhead guarantee or a QQ handset benchmark.

An initial color check sampled the popup during its fade, and the grouped OTP fixture initially lacked notification permission. The color check now samples after the credential surface appears; permission was granted only to the isolated fixture. One earlier light-mode batch lost a touch target and timed out on the locked menu. With the original assertions and a fixed portrait display, both editions passed. A concurrent F-Droid Gradle invocation lost its daemon; the successful application build and subsequent serial test-package build were used for device verification. No release package or real vault was used.
