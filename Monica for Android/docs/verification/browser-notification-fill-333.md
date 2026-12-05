# Earlier browser-only prototype, 1.0.333

The current implementation and device results are documented in [Live notification autofill](live-notification-fill-333.md).

The developer switch defaults to off. When enabled, installed supported Chrome and Firefox packages can be excluded individually. Eligible automatic requests need an HTTPS origin, an identifiable focused login form, a connected Monica accessibility service, and an available notification channel. Otherwise the normal autofill path remains available. Chrome must also be set to use another autofill provider. A qualifying request retains the existing SaveInfo policy. The prompt uses a low-importance ordinary notification with no account, password or site in its text; it does not request Live Updates.

The picker resolves an opaque, one-use token in the accessibility service's process. The unclaimed offer expires after 30 seconds; the claimed offer has a 60-second deadline. Before each accessibility write, Monica checks authorization and the browser window, address, document and original field handles. This path never retries another field or automatically copies a failed login. Complex or ambiguous forms, including detected frames, are intentionally ineligible.

## Verification

Both editions built debug app and instrumentation APKs and passed the focused JVM options test. MuMu Android 15/API 35, x86_64, Chrome 158.0.8127.42 and an isolated secondary user were used for seven scenarios per edition. Each scenario ran separately with the real autofill service; browser responses were supplied locally to Chrome's renderer using the [synthetic fixture](browser-notification-fixture.html).

| Scenario | Observed result in both editions |
| --- | --- |
| Tap the system notification | Entered the test vault master password, selected the account, returned to Chrome. The page verified both expected values. |
| Replace the password input while the picker is visible | The replacement reused the HTML ID. No input event or field value appeared after returning and waiting beyond the fill continuation. |
| Open a second tab at exactly the same URL | The original notification disappeared. This checks offer revocation before selection. |
| Disable browser notification fill | The system suggestion remained available, without a browser-fill notification. |
| Revoke notification permission | The system suggestion remained available, without a browser-fill notification. |
| Turn the option off with an outstanding offer | The notification disappeared. |
| Leave an unclaimed offer to expire | The notification disappeared within the test window. |

An initial run lacked a bound accessibility service after instrumentation restarted its process. Early repeated runs also left Chrome in the background. The final host procedure waits for binding and foregrounds Chrome before focusing the form. One F-Droid run saw an active notification but did not find its text after requesting the notification shade; the same binary passed after establishing a collapsed shade and foreground Chrome. The cause of that individual shade failure was not isolated. Results above are not a claim that every initial run passed.

No Firefox, physical device, OEM notification promotion, real-account website, release build, fresh save prompt, or process-death UI outcome was verified in this run. The browser fixture tests an HTTPS origin reported by Chrome; it does not test public TLS infrastructure.
