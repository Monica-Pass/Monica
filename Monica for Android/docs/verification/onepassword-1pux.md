# 1Password 1PUX import

The importer reads [unencrypted v3 exports](https://support.1password.com/1pux-format/). Select **1Password (1PUX)** under Import Data. Items of all categories become password entries. This preserves document and section attachments, section labels, repeated fields, hidden values, history and source identifiers; it does not recreate 1Password categories, linked objects, passkey functionality or custom icon rendering. Source information is kept in protected custom fields. The original archive is not modified.

The reader accepts up to 32 MiB of export.data, less than 1 MiB per item, 256 MiB per attachment, 1 GiB of expanded data, 20,000 archive entries, 50,000 items and 200,000 fields. Referenced files are resolved before the destination writer runs. After validation, normal destination-specific import and partial-failure rules apply.

## Verification

Both editions passed the three archive tests and six locale tests. The first F-Droid test run picked up the archived-item assertion after the main classes had compiled. Recompiling the application and tests together passed the same assertion.

On the official API 37 x86_64 16 KB emulator (MuMu API 35 and the shared API 32 AVD cannot cover this combination), each edition upgraded an isolated, test-signed R8 package from the [SDK 37 check](target-sdk37.md). Both retained the old login. Through DocumentsUI, a synthetic v3 archive imported into the local database. After a cold restart the username, password, public field, masked PIN and revealed PIN matched. The text attachment preview matched the original payload. The main debug build rejected the missing-file variant; repeating the valid import after the final F-Droid upgrade reported 0 imported, 1 skipped and 0 failed. F-Droid first imported with the pre-archive-flag build and then verified the data on the final build.

Both final R8 builds also imported two identically titled items from separate synthetic vaults on API 37 (2 imported, 0 skipped, 0 failed). Each item had two fields with the same label and an attachment with the same filename. One file came from `documentAttributes`, the other from a section field. After a cold restart, expanding the group and opening each item confirmed the correct visible value, masked and revealed secret, and distinct attachment text.

On MuMu API 35, the standard build exited when the secondary user opened the system picker. Android reported a cross-user `SecurityException` before a file was selected. This remains unresolved. Under the primary user, isolated test packages for both editions opened DocumentsUI and imported the synthetic login (1 imported, 0 skipped, 0 failed). Local screenshots in Simplified Chinese showed the 1PUX option, result counts, masked PIN after a cold restart, revealed PIN and matching text attachment preview. Screenshot protection was disabled only in the test packages. The temporary user, test packages and synthetic archive were removed after verification.

| Final R8 test APK | SHA-256 |
| --- | --- |
| Standard | `861db7e0070eb94bab2feac81f583745bb23357881d3708a62bd06e5798541c3` |
| F-Droid | `7a40c1f575df5c7e3bf426f88a809b1b34d03488d1242a44b308d3fb5320817f` |

The signing certificate is the same as in the SDK 37 check. No user vault, desktop export, remote destination, physical device or production signing key was used.
