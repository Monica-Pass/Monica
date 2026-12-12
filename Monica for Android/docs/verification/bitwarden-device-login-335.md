# Android 1.0.335 — device login approval and OTP copy

## Behavior

- On an already connected, unlocked Bitwarden account, open the account page → Login requests. An authenticated foreground session can also offer a shortcut when the existing notifications connection is active. Notifications are prompts only. There is no background push registration, automatic approval, or new-device login initiator here.
- While open, the list refreshes every ten seconds after a successful read and can be refreshed manually. Review the account, server, device, IP, time remaining and fingerprint phrase against the requesting device. Approval requires an explicit match and Monica master-password verification; declining sends no user key.
- Both decisions re-read the profile and pending requests. An expired, replaced, ambiguous, previously answered or stale-session request cannot be selected for submission. The encrypted approval uses the reviewed RSA public key. The payload contains no master password or master-password hash. A lost response is not replayed automatically; refresh to check the outcome. Local cancellation cannot recall an already transmitted decision.
- Automatic OTP copy remains opt-in. The Android autofill picker and callback can use a selected native KeePass or MDBX login with an embedded time-based code. The short-lived read checks the selection and vault revision. It does not mirror credentials into Room, start the long-lived OTP notification service with a native secret, or advance HOTP. Copies use Android's sensitive flag where available and Monica's clipboard-clear preference (subject to OS clipboard access).

## Verification

- Reference: [Keyguard source](https://github.com/AChep/keyguard-app/tree/e8dddff849f087c5f17b1be905167ee1c8d5cc55), [Vaultwarden auth requests](https://github.com/dani-garcia/vaultwarden/blob/main/src/api/core/accounts.rs). Protocol comparison only.
- Tests use synthetic accounts, local HTTP/WebSocket fixtures, RSA key pairs and disposable native stores. Android UI tests exercise the account page, phrase gate, master-password dialog, single approval with recipient decryption, and a lock before approval with no write. The native OTP tests use real KDBX and MDBX files and verify the selected code on the Android clipboard, including its sensitive flag. They exercise the post-selection action, not end-to-end typing in a third-party app.
- No production accounts, official cloud, live self-hosted login, OEM device, release build or background notification delivery were tested. The event path and account UI are tested separately.

## Results

- Android Debug, x86_64, MuMu API 35, isolated secondary user. Each edition passed 82 JVM tests in nine suites and six distinct device methods (four account tests plus the two native stores). Both builds use 19 resource configurations with the same sets of 36 new strings and format arguments.
- The first standard build failed on a missing test import. A subsequent build was interrupted. The resumed JVM run passed 81/82: a reconnect test timed out with its 50 ms handshake window. The final fixture explicitly closes the first live socket after the first catch-up and requires a second handshake and catch-up. A separate handshake-timeout test remains. The production timeout settings did not change.
- The first F-Droid landscape account run passed both approval tests, but two existing tests timed out looking for an off-screen lazy-list device row. All four passed in portrait with the same APK. The tests now locate the key and scroll the list before checking the row. The final four account tests passed in landscape in each edition. Native file checks were run separately on the same respective application APKs.
