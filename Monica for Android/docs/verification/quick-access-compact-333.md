# Compact Recent and Frequent cards — 1.0.333

Recent and Frequent share smaller list cards: 36dp icons, 12dp horizontal/10dp vertical padding, tighter text spacing and plain usage-count/time labels. Account text uses bodySmall and retains the existing two-line allowance. There is no fixed row height; large text and usage details can wrap.

The subtitle omits an account already used as the title and a website host already represented by a domain/URL title. Website normalization recognizes scheme, www, case and URL paths. Different subdomains and useful website information under a custom title remain visible. Only displayed text is filtered; stored titles, accounts, websites and usage records are unchanged. Ranking, navigation, dismissal, history manager, database and formats are unchanged.

## Verification

Both editions built Debug app/test packages incrementally with unchanged source hashes throughout packaging. Installed APK hashes matched the receipts. Each passed all 7 existing JVM tests and all 5 existing device methods, plus 2 additional runs with the Android user's actual font_scale set to 1.8. Ordinary builds took 120.868s; F-Droid 106.742s. Ordinary device runners took 6.357s (normal) and 2.122s (system 180%); F-Droid final runs took 5.455s and 2.088s.

Existing synthetic fixtures now include repeated domain titles and distinct custom titles. Checks cover duplicate omission, retaining distinct hosts, ranking/live updates, switching modes, opening exactly once, Back, hidden content, empty lists, RTL and scrolling to/opening the last row. Native normal light/dark and actual system-large screenshots were inspected. The first captures labelled large used only a caller LocalDensity override, which did not enlarge dialog text; those captures alone are not counted as large-font validation. The separate system-font runs visibly enlarge the actual text.

The first F-Droid batch was 4/5 (11.851s). Its failed method reported no Compose hierarchy while WindowManager recorded landscape/portrait changes and Activity recreation. Original logs and screenshots were retained. Temporarily fixing the emulator to portrait produced 5/5 with the same APK, assertions and timeouts; no production orientation change was made. This does not claim that the general emulator recreation issue is fixed.

F-Droid's six metadata tests and version/changelog validator passed. These are synthetic MuMu API35/x86_64 Debug results, not physical-device, OEM or R8 validation. User screenshot values were not copied into test fixtures. Screenshots remain local and ignored.

## Cleanup

Only the owned test user/packages were removed. Original users, density, rotation and font settings were restored, and MuMu was left running. Final app/test packages stay once in the D-drive build output locations; four superseded prior task APKs were reclaimed after verifying their recorded hashes (210,133,477 bytes). Recent source, diagnostics and recovery files are retained. Version remains unreleased 1.0.333; no release, tag or APK delivery.
