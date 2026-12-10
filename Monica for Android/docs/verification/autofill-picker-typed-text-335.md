# Manual autofill picker after typing (Android 1.0.335)

In Qidian Reader 7.9.488, Android started autofill sessions for the phone and password fields with the official Monica 1.0.333 and 1.0.334 builds. On 1.0.334 the Gboard action appeared on empty fields, but could disappear after entering part of a phone number. On the same account field, an inline test keyboard still received one suggestion after `p` and none after `z`. Both release tags used the same `PLACEHOLDER` string as the manual picker's field value; this comparison does not establish a regression introduced by 334.

On Android 9 and later the authenticated picker carries no field value and explicitly accepts typed text. This changes only the picker. Android can still suppress filtering for a session, and real logins retain their existing filters and verification rules. Android 8 retains its existing menu behavior.

| Fixed build check | Result in the regular and F-Droid editions |
| --- | --- |
| Qidian Reader on MuMu, Android 15, Google Gboard | The picker was visible on the phone field after entering `139`, switching to the SMS field and returning. Tapping the chip launched the respective edition's picker activity; the unconfigured test vault correctly requested master-password setup. The empty password field also showed the action. |
| Same reader, other presentations | The test IME rendered the action after `z` was committed in the account field. With Sogou active, Android's dropdown still showed the action after `139`. |
| Framework regression | The old picker returned the sentinel on API 29 and 34. Both fixed builds passed 38 relevant JVM cases each, covering the Android 8 fallback, authentication, credentials and filtering. The strengthened API 32 and 34 checks used a v1 inline request, verified both menu and keyboard presentations, and ran the Android framework's inline filter against the actual datasets. |

The device cases used synthetic input in a temporary Android user. No account was submitted, no SMS was requested, and the original emulator user and display size were restored. This verifies the picker on the tested forms; it cannot make an app request autofill if Android never starts a session.
