# Authenticator placement when opening the password editor — Android 1.0.334

Opening a project from a secondary account's detail page passed that row to the editor. The editor briefly displayed its username and authenticator in the primary slot while the group metadata was still loading. The final layout was correct, so checking only the settled screen missed it.

An edit or copy of an existing entry now shows the back button and a progress indicator while reading its source. The form first appears after the editor restores the fields, account groups and storage targets. A missing source or failed read shows a persistent error. A new entry does not wait for an existing source. The grouping rules, OTP calculation and stored credentials are unchanged.

The regression test opens the real detail page for the second of two synthetic accounts, taps Edit, and holds the group lookup at the Room DAO. Only the second account has an authenticator. On the previous ordinary Debug APK, the test found a verification preview in the primary slot during the held read. On the fixed APKs the primary preview is absent, and releasing the read reveals the authenticator in the secondary account's own editor.

Both the ordinary and F-Droid Debug builds passed all 27 selected JVM tests and all 35 selected instrumentation tests on MuMu (Android 15, x86_64). The device tests also exercised cancellation, locking during a pending read, recreation, read failure, creating and copying, and saving and reopening grouped credentials. Only isolated test packages and synthetic data were used. This was not a physical-device or minified Release test.
