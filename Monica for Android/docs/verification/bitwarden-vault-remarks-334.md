# Bitwarden local database remarks — 1.0.334

Each account card in Bitwarden settings now offers **Database remark**. Saving trims the value; clearing it restores the profile username, then email. Cancelling discards the draft. The remark is local to this installation and keyed by the existing normalized server/account identity. The remote profile name remains intact, so sync cannot replace a local remark. No Room schema, cipher, encryption, authentication or remote mutation changes are involved.

The shared label resolver covers create/edit storage selection, move/copy, category and database filters, folder paths, vault overview/search, item/account pickers, autofill source and save-scope settings, Passkey creation, Send, import/export destinations, database management and security-analysis scopes. The IME stores resolved presentation labels and observes remark changes across processes. Selection keys and destination IDs remain unchanged. Account management retains email and server as secondary identity information; the move/copy picker uses server information instead of repeating email.

The setting is indexed through the existing parent settings entry. Both new strings are present in all 22 language configurations (44 resource values). Ordinary and F-Droid editions share the implementation while retaining their existing MainActivity, settings catalog and debug manifest differences.

## Validation

Both editions were built with JDK 17 using their Gradle wrappers, x86_64 Debug app/test packages and existing D-drive build/cache locations. No clean build, extra source checkout or APK delivery copy was created.

| Edition | App + tests + JVM build | Final test-only build | JVM | MuMu device methods |
| --- | ---: | ---: | ---: | ---: |
| Ordinary | 318.657 s | 41.381 s | 17 passed | 24 passed |
| F-Droid | 328.099 s | 41.392 s | 17 passed | 24 passed |

JVM coverage includes label fallback/whitespace, isolation between servers and user IDs, profile/email changes with stable identity, normalized legacy email identity, Unicode serialization and damaged preference rejection; storage ownership, hierarchy and settings-search regressions also passed.

MuMu API 35/x86_64 used isolated test application IDs and synthetic accounts only. Device coverage comprises 4 real remark/selector UI methods, 1 cross-process method, 2 separately launched persistence phases, 12 storage-picker regressions and 5 account-settings regressions. The cross-process fixture binds a non-exported Debug-only service in `:ime`, checks that its PID differs, and verifies it observes main-process save and clear operations. It is absent from the production manifest. Cold persistence is verified in separate instrumentation processes without clearing application data between phases.

UI checks cover save, cancel, clear, large font, identical profile names/emails on different servers, destination ID preservation, copy confirmation and live filter updates. Existing picker tests cover single/multiple selection, protected copies, search, long names, RTL, folders and back navigation. Representative actual account, create-storage, copy and filter screenshots were visually inspected and retained locally only.

Initial ordinary device runs were not all green. The new move/copy test initially omitted opening the database browser. Two old layout fixtures also failed: a clipping negative control inherited the full-width Surface constraint; the RTL check used paragraph overflow metadata and assumed a short synthetic name must wrap on every viewport. The negative fixture now uses an actually constrained child; RTL checks retain complete-character, ellipsis and glyph-bound assertions, and the synthetic name is long enough to force wrapping. Production layout was not changed to accommodate the tests. The final ordinary 12-method picker rerun passed after the fixture-only test rebuild; the other 12 ordinary methods passed on the same production APK. All 24 F-Droid methods passed with the final test package. Original failure logs are retained locally.

The 334 bilingual notes and F-Droid code-42 changelogs are updated. F-Droid metadata validation and its 6 Python regression checks passed. Shared-file hashes, unchanged schema/remote-sync source, and whitespace checks were verified. No real cloud accounts, user databases, physical OEM device or R8 release runtime were exercised; this change concerns display preferences and labels.

Only the four task-owned test packages were removed. Original emulator users, resolution, density, font settings and data were preserved; MuMu and the pre-existing AVD remain running. One current app/test APK set per edition is retained on D, with hashes; obsolete task APKs were overwritten by the validated incremental outputs rather than copied into extra evidence directories. Recent logs, source snapshots and shared caches remain protected.
