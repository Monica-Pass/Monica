# OTP type authority — issue #199

Version 1.0.334 remains unreleased. [Issue #199](https://github.com/Monica-Pass/Monica/issues/199) reports TOTP changing to Steam Guard and reverting after manual correction.

## Cause and fix

`TotpDataResolver` changed any TOTP whose issuer, account, associated app or link contained `steam` into Steam Guard, forcing five characters, SHA1 and a 30-second period. This affected display, editing and export. The Android URI parser and its JVM fallback also inferred Steam from issuer text.

Both editions remove these Steam text heuristics. Saved types and explicit `steam://` / `encoder=steam` formats still work. HOTP, existing explicit Steam records, Steam maFile imports and Steam code generation remain covered. The existing corrupted-URI fixture now includes `encoder=steam`, so its Steam expectation has an explicit format marker; its assertions were retained.

This does not guess the original type of records already saved as Steam. Affected entries can be edited back to TOTP with their original settings. The actual editor test keeps the same secret and retained Steam metadata while correcting the type, saving twice and reopening. No schema, cryptography or authentication change is included.

## Validation

Before the fix, 54 targeted JVM tests produced six expected failures in the new issue regressions and 48 passes. Final ordinary and F-Droid builds each pass 58 JVM tests with no failures/errors/skips, including an RFC 6238 numeric vector, explicit Steam formats, Steam import/display parity and KeePass OTP serialization.

Each edition passes 17 MuMu Android 35/x86_64 Debug device tests: five new parser/editor/storage cases, two cold-process phases with different-PID assertion, five existing import/title cases and five existing KeePass edit identity cases. They cover the real editor's type selection and save callbacks, repeated saves and reads, nondefault Bitwarden/QR payload round trips, native KDBX save/cache invalidation/reload, and reading an unchanged ordinary record whose metadata says Steam. Cold phases use the same installed app data, then remove their synthetic row.

Initial test-fixture compilation failed on omitted required callbacks and then callback arity; the signature was corrected without weakening assertions. Original build failures and pre-fix XML remain in local task evidence. A Windows text-decoding launcher error and an interrupted duplicate build launcher are also retained and are not counted as successful validation.

All six shared changed source/test files are byte-identical across editions and match final build receipts. Device packages are isolated from user apps. Original emulator users, data and settings are preserved; MuMu remains running. The companion JSON records build times, hashes and exact test selections. The text device receipt contains the final successful runs.

These are synthetic Debug tests. No reporter database, real Bitwarden server, physical/OEM device or R8 runtime was tested. The deterministic root cause matches the reported behavior; the reporter's exact data and trigger remain unavailable.

## Release references

Both bilingual 334 release notes and F-Droid short changelogs include this issue, [WebDAV PR #197](https://github.com/Monica-Pass/Monica/pull/197) and [Bitwarden PR #198](https://github.com/Monica-Pass/Monica/pull/198). Existing 333 references for #192/#193/#195 were verified and left intact. The maintenance guide now requires handled issue/PR numbers, links and actual behavior in the corresponding release notes. No issue comment, closure, tag or release publication is part of this task.
