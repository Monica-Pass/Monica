# Generator type menu spacing — 1.0.333

Reduced the gap between the text-generator and key-generator menu groups from 6dp to 2dp in both editions. Each edition has one changed production line. Group shapes, menu items and their touch areas, selection callbacks and storage code are unchanged. This small adjustment was implemented directly by Codex as requested.

Both Debug app/test packages built incrementally using the existing build directories and caches. Existing MuMu API35/x86_64 tests passed in an isolated synthetic user:

- Ordinary: 2/2, 16.220s runner; build 123.374s.
- F-Droid: 2/2, 13.803s runner; build 73.677s.

The existing tests exercise settings across all six modes and open the actual type menu to select the GPG form. No new tests or test-source changes were made. Source hashes were frozen through packaging and installed APK hashes verified. Both editions have identical changed source files. F-Droid metadata checks (six tests plus version/changelog validation) passed.

This is focused Debug emulator validation, not a new physical-device, large-font or R8 qualification. The supplied personal screenshot was not copied into the repository or test data. An optional ADB UI dump initially returned a null root during application startup; a later dump and synthetic-password unlock succeeded. No new menu screenshot is claimed as visual acceptance.

The owned test user and packages were removed, original users/display settings preserved, and MuMu left running. Final packages remain in the D-drive build output location; no APK delivery, tag, release or version bump.
