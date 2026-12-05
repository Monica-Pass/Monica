# Bitwarden partial custom fields: PR 198 review

Version 1.0.334 remains unreleased. Reviewed PR head `a3795fdc78e44684f20d1c2fde739d55668f2478`, integrated with main `6431dd36f97d63eba5e47cbc6d6a4184c061772f`.

## Resulting behavior

Ordinary login records with unreadable custom-field pairs can retain authenticated readable content. The complete original encrypted source remains available in the encrypted source store; missing projected fields are not treated as server deletions, and partial records never automatically become pending uploads. A visible warning distinguishes these records from failed downloads. Edits remain local until the complete server baseline authenticates.

Type-1 records also encode SSH, API, GPG and Steam credentials. The submitted partial projection could accept an incomplete SSH payload over an existing complete credential. The correction rejects partial reads when the existing or decoded type identifies a specialized credential. Readable reserved metadata names also identify specialized records even when their values are opaque, including first downloads. The protection runs before accepting an unchanged revision. Fully opaque metadata without a previous row cannot establish the original specialized type; it remains opaque in the retained source and blocks uploads.

The latest main branch field-path diagnostics and complete baseline upload validation are preserved. The new instrumentation class initializes and restores its own synthetic MDK and unlocked state, with an explicit isolated-package guard.

## Verification

- Negative control: one real HTTP/Room Android test failed at the expected assertion because partial SSH data was accepted as sync success. This binary combined PR behavior with current main diagnostics/upload protections; it was not the original PR binary unchanged.
- First device batch: 21/25 passed, including the expanded SSH regression. Four fixture assertions failed: one stale database version constant, two raw JSON comparisons differing only in equivalent slash escaping, and an existing-entry upload test calling the new-entry path. Those tests were corrected to check schema before/after, compare complete parsed documents, and exercise modified-entry uploads. Original failure output is retained; no production code changed for the rerun.
- Fixed production Debug application, instrumentation and 87 targeted JVM tests: 157.880 seconds, no JVM failures or skips. Test-fixture corrections then built incrementally in 55.478 seconds, reusing the same application APK and existing JVM results; only the instrumentation APK changed.
- Existing MuMu Android 35/x86_64: 25 instrumentation methods passed. Coverage includes fresh/repeated ordinary downloads, original source preservation, previous local fields, warning categories, blocked PUTs, retained local edits, core-field failures, conflicts, history, item keys, and session revocation.
- SSH regression covers private-key damage, all values opaque, all pairs opaque, changed and unchanged revisions, and first download with readable credential names. Existing complete rows and source revisions stay unchanged; no automatic dirty state or PUT occurs.
- Both new warning messages are present in 22 resource configurations. Source hashes are unchanged across the final build and recorded in the companion results file.

Only synthetic records and local fake HTTP servers were used. No user vault was modified or repaired. This does not demonstrate recovery of opaque plaintext, prove the cause of any reported damaged field, or substitute for Release/R8, physical-device or real-cloud validation. Database schema, production authentication and cryptographic algorithms are unchanged. F-Droid integration of the partial-read feature is deferred until this PR is accepted; the earlier sync guards and autofill UI work are already on both main branches.

## Local evidence

Raw build output, the expected negative failure, final device results and exact pre-review snapshots remain in the private task workspace. Build outputs and incremental caches are physically on D:. Personal logs, shared conversation content and screenshots are excluded from this report and repository.

## Subsequent integration

PR #198 has now been merged. F-Droid validation and the completed ordinary Release UI upgrade/backup and mapped crypto checks are documented in [the merge follow-up](bitwarden-pr198-merge-334.md). Earlier failures and limitations above are historical evidence and remain preserved.
