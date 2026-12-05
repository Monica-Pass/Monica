# Identical URL-rule metadata copies — 1.0.334 (unreleased)

The editor previously required exactly one `monica.autofill.url_rules` field. Historical identical copies therefore made its rule reader return null and disabled saving even though every copy described the same rules. The reader now accepts only valid supported payloads whose complete parsed JSON agrees, including native flags and URL order. Whitespace and object-key ordering may differ. Conflicting, malformed and future metadata still blocks saving; unknown fields are not discarded to make parsing succeed.

Reading does not write or migrate data. Explicit normal editor save consolidates identical copies, retains the protection flag from any copy and preserves ordinary fields. Local, native KeePass and MDBX autofill readers share the same acceptance rule. Native MDBX bounded JSON parsing remains in place. Export/synchronization safety checks are unchanged; this does not enable arbitrary remote conflicts or merges.

Failed editor reads now emit enum-only `URL_RULES_CONFLICT` or `URL_RULES_FORMAT` through the existing bounded diagnostic logger. No URL, account, field contents or record ID is logged. Database schema, encryption and authentication are unchanged.

## Evidence and validation

A user report from version 1.0.333 showed the unreadable-rule message, but its log contained no direct rule-load failure and the record's origin was unknown. The identical-copy case is reproduced and fixed; it is not proven to be that user's exact stored payload. A continuing failure needs the new classified diagnostic, not deletion of unknown metadata.

Before the fix, 3 of 4 compatibility JVM tests failed: identical copies, formatting-equivalent copies and save/protection retention. Conflicting/malformed/future/native-disagreement rejection passed. The expected failing XML and original source are retained locally.

- main final Debug app and instrumentation packages built in existing D-drive incremental directories in 153.813s.
- All 20 relevant JVM tests passed: 4 compatibility, 9 matching and 7 Bitwarden URI mapping tests.
- Three actual editor instrumentation tests passed: identical-copy autofill lookup, open without writes, save/reopen with account/password/ordinary-field/protection retention; conflicting-copy lookup disabled and editor save blocked with stored rows unchanged; existing URL mode editing, reordering and save/reopen behavior.
- Eight shared paths match across editions. F-Droid metadata checker and six gate tests passed. Disposable test packages removed; original MuMu users/display preserved and emulator remains running.

## Limits

MuMu Android 35/x86_64 Debug, synthetic local Room records only. Native readers compile against the shared tested decoder; no new real KDBX/MDBX/remote-server or R8/upgrade validation is claimed. No real user database was accessed or repaired. No release/tag or APK delivery.
