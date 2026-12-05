# Bitwarden Passkey empty-notes repair — 1.0.333

The reported 1.0.332 upload log contained four rejected Passkey create requests: HTTP 400, `Notes is not a valid encrypted string`, with an empty `notes` value. Full sync returned HTTP 200. The same defect remained in both current editions before this repair. User logs, accounts, ciphertexts and screenshots are not included in this report or test fixtures.

The Passkey upload encryption boundary previously returned blank strings unchanged. It now emits null for absent/empty optional fields and encrypts every nonempty plaintext value, including whitespace, without trimming. This also handles a missing login username. No database schema, key, KDF, credential identity, timestamp representation or version-code changes were made. Existing failed creates are already selected by the normal pending-upload query and retry on the next sync; no record recreation or remark workaround is needed.

## Verification

A strict loopback HTTP server rejects raw empty/whitespace encrypted fields, reproducing the reported validation error. Tests exercise the real pending-upload queue, mapper, encryption, Retrofit and Room. On unchanged production code, 6 device methods produced 4 expected failures (empty notes, whitespace notes, absent username and retry), while nonempty Unicode notes and backup-ineligible key protection passed.

Final ordinary and F-Droid builds each pass 93 JVM tests and 18 MuMu API 35/x86_64 device methods. Six create methods verify empty/whitespace/Unicode remarks, missing username, HTTP 400 retention and subsequent retry, no extra creation on a later upload pass, and backup-ineligible key protection. They compare the complete local record except sync metadata, decrypt the transmitted identity/counter fields and sign a challenge with the transmitted private key against the original public key. Twelve update methods cover clearing notes, sibling keys and original login/future fields, folder moves, organization/item keys, revision conflicts, concurrent local edits, and response-loss verification.

The first broad JVM run had 91/93 passes: two existing tests referenced an obsolete authenticator-data signature and the old location of the account-title UI. Their fixtures were updated to the current signature/screen without removing the flag, identity or title assertions. The initial failure XML and subsequent results remain in local evidence. A temporary source encoding error in the test edit was corrected before the final builds; final Unicode fixtures and source diffs were checked. Negative-control APKs were replaced in the same output location, retaining their hashes and failure logs rather than extra APK copies.

Both editions share the same five changed production/test files. Only one production branch changed. F-Droid metadata and six release-validation script tests pass; release notes describe the fix within the existing Passkeys item. Detailed build times, APK/source hashes and device results accompany this report in `passkey-empty-notes-333.json`.

## Scope and cleanup

Validation uses synthetic data, isolated app IDs and a task-owned secondary user on the existing MuMu. No real Bitwarden account, user database or Android 17 device was used; the official server validation is reproduced from the supplied error, not claimed as a live official-service test. No new Release/R8 test or full system credential-provider flow was required for this upload serialization change. The final device user/packages are removed and the original user restored; MuMu remains running. Database version remains 89. No APK delivery, tag or release is part of this task.
