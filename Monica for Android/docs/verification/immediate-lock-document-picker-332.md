# Immediate lock and Android document pickers (332)

With immediate locking, finishing or cancelling a system document request used to discard the navigation stack and its callback. The regular import screen uses the legacy result API; folder backup uses an Activity Result contract. Both now resume after the same password or enabled biometric verification used by the app. Android delivers the selected URI and its original permissions directly to the calling activity. A result is consumed only for the same live request, activity, task and lock/store generation. Normal backgrounding still requires authentication.

Verified on MuMu, Android 15 (API 35), x86_64, in an isolated Android user with synthetic records:

- Chose a ZIP in the real Downloads provider and read its display name on the original import screen. Cancelled a picker, rejected an incorrect password, then returned to the same import screen. Selected a real document tree and saw the folder accepted on the backup settings page.
- Pressed Home both after returning to the app and during a picker; the vault required authentication. Explicitly locked the session while DocumentsUI was open: the record remained hidden on return and a fresh password was required. Foreground immediate-lock login and sync regression passed.
- Installed the same-signature minified 332 APK over 331 without uninstalling or clearing data. Checked the old password and records, wrote a new record, cold-opened both, created an encrypted folder backup, removed the synthetic new row, then restored it and cold-opened both original values.
- Earlier test attempts included reading the Compose tree during a window transition. An earlier implementation also failed on a Downloads URI when it tried to re-grant permissions; the final version uses Android's forward-result mechanism so the original grant belongs to the caller.

This is a local emulator and password-based acceptance. Physical biometrics, OEM pickers and remote providers were not exercised.
