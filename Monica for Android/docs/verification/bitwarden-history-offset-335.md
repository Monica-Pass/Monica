# Bitwarden password history timestamps (Android 1.0.335)

The Android 13 report in [#204](https://github.com/Monica-Pass/Monica/issues/204) identifies the same failure three times: one personal cipher was rejected at `passwordHistory[0].lastUsedDate`. The log does not contain the value. The following reproduction uses synthetic records; it does not identify the reporter's exact timestamp.

The [Bitwarden SDK](https://github.com/bitwarden/sdk-internal/blob/8aa7955dd1cb1623f6a29e533ba78b35363236c8/crates/bitwarden-vault/src/password_history.rs#L83-L89) writes RFC 3339 timestamps with numeric offsets. The [Android 13 implementation of ISO_INSTANT](https://android.googlesource.com/platform/libcore/+/refs/tags/android-13.0.0_r1/ojluni/src/main/java/java/time/format/DateTimeFormatterBuilder.java) expects a literal `Z`. Android 8.0 reproduced this difference with `+00:00` and a negative offset. The Android 15 runtime accepted both.

Two production-path tests failed with the previous ordinary build on Android 8.0. In the mixed download, the ordinary login synced and the login with `+00:00` history failed. An edit round trip with a negative offset failed on its initial download. The warnings named the same field and category as the report.

After the fix, each edition passed 76 JVM tests and seven instrumented tests on each of Android 8.0 (API 26) and Android 15 (MuMu, API 35). The device tests used real cipher decryption and Room transactions with a local HTTP fixture. The checks covered:

- A mixed download with fractional seconds and a numeric UTC offset; a later revision with a missing zone or invalid calendar date fails while the previous entry, history and source remain intact.
- Editing a login with a negative history offset, uploading it, then rebuilding the local projection from the returned document. The original history timestamp, encrypted password and extra history metadata survived; the password change added one new history record.
- JVM comparisons of the exact instant, including a one-nanosecond difference, during history matching and acknowledgment. The display timestamp's millisecond precision is not used for that comparison.
- Locks, conflicting documents, corrupt encrypted history, pending deletes and stale revisions retain their existing protections.

The devices used isolated profiles and synthetic accounts with a local test server. No reporter vault, live cloud account or Android 13 device was used.
