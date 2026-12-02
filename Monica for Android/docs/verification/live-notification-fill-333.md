# Live notification autofill in 1.0.333

Enable **Live notification autofill** in Developer settings, select Monica as the Android autofill provider, and allow notifications. Chrome also has a provider setting named **Autofill using another service**. The old developer switch retains its value.

When Monica can provide suggestions for the focused field, it posts a generic notification. Tapping it closes the notification shade and returns focus to the form. Select the Android suggestion and complete the usual verification and selection. The notification contains no account, site, field values or vault handle. Its one-use action expires after 30 seconds and is invalidated on replacement, disabling the option, or screen-off while the process is running. Ordinary Android suggestions also work when notification permission is denied.

## Device checks

The regular and F-Droid debug builds each passed seven cases on MuMu Android 15 (API 35, x86_64), using a dedicated Android user and synthetic data.

| Case | Observed outcome |
| --- | --- |
| Native login and embedded WebView login | In each case the notification returned to the original form, the user unlocked the picker and selected the saved login, and the fixture verified both fields. |
| Billing address | After verification and selection, the fixture checked street, city, region, country and postal code individually. |
| Search and a stale offer | Focusing the search form removed the previous prompt. Android rejected the old pending intent. |
| Option off and notification permission denied | In each case an ordinary Android suggestion filled both fields without a notification. |
| Chrome 158.0.8127.42 | The host served the [synthetic login page](browser-notification-fixture.html) to Chrome at its test HTTPS origin with `?scenario=live`. The unlocked picker returned to Chrome. The renderer verified both field values, and the device test observed the browser's confirmation. |

The earlier implementation replaced the original autofill response after the shade closed. On API 35 the replacement displayed a picker row, but Android reported `createAuthFillInIntentLocked(): no FillContext` when the user selected it. Keeping the original response restored authentication and fill. The first address test missed the real verification screen. The first Chrome checks waited for a page accessibility node that was unavailable after returning to the tab. The final fixture displays a native browser confirmation only after both DOM values match.

The Android 12 AVD installation timed out and the device later disconnected. There is no Android 12 test result. Android 16 notification promotion, physical devices and other browsers were not exercised.
