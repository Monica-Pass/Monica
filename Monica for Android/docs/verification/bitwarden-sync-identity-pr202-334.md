# Bitwarden sync identity, pending writes and partial failures — 1.0.334

[PR #202](https://github.com/Monica-Pass/Monica/pull/202) by **keweiya** fixed a stored-source acknowledgment that could fail after the server had already accepted an edit. The integrated change retains the [original contributor commit](https://github.com/Monica-Pass/Monica/commit/7007f9ca070e1de85f5fb60093e6d5292e16c093). This report covers the standard Android build; the version is unreleased.

## Behavior

- An authenticated profile establishes the account UUID before queued writes, creates and updates, independently of whether all items can be read. A valid stored UUID must agree with the profile; blank and malformed cache values cannot substitute for its ID. A different account goes through session revocation. Identity publication rechecks the session, transport and cancellation; it does not replace unrelated settings from a stale vault object.
- The login and secure-item upload paths use the same resolved ID for the request and for accepting the returned encrypted source. The tested types are login, note, card and identity. Permissions, revisions, encryption and the server-response checks remain in force.
- Readable records can be applied even when others fail. Failed writes or unreadable personal/organization records, folders or Sends do not turn a partial run into a complete success. The previous success timestamps remain in place, and item issues and pending state remain available for retry.
- A pending personal login can be rebound when readback identifies one eligible remote record. Incomplete/undecipherable comparisons, ambiguous matches, an identity already held by another row, or an explicit create still in progress do not authorize another POST. A legacy queued create uses the same check; the implicit upload pass does not retry it in the same round. No remote idempotency guarantee is assumed.

## Verification

| Check | Result |
| --- | --- |
| Selected Bitwarden and coordinator JVM tests | 536 passed, no failures, errors or skips |
| MuMu API 35 / x86_64 device regression batch | 85 passed together, 52.981 s |
| Process restart | One additional method in separate seed/verify processes: identity, previous success time, pending flag and encrypted local value survived |
| Actual minified Release upgrade | Same package, signing certificate, UID and first installation time; installed over the previous build without uninstalling or clearing data |
| Release data and backup | Old password unlocked, old record readable, edited and new records saved; restored one record from the old encrypted backup. A new process reopened the restored old value, edited value and new record |

The negative control ran the new assertions on a pre-PR standard build: both the post-PUT local acknowledgment and the identity-on-partial-pull tests failed as expected. The first integrated standard batch passed 81/83; it exposed a permissive decrypt helper in create readback and a test comparison against a stale fixture. Both were corrected. A later control, before the explicit in-progress guard, also failed its new assertion. An early standard restart test used the wrong synthetic master password and stopped before seeding. The first standard R8 run overlapped a source change and was excluded. The results in the table use frozen final source and the final APKs. The tests include account/transport change, cancellation, lock generation, retry, a rejected PUT followed by a readable pull, and unreadable or ambiguous readback with no second POST.

The [original hosted Android lint job](https://github.com/Monica-Pass/Monica/actions/runs/48027870859) failed with 652 errors and 2,032 warnings. All 397 files with parsed diagnostics were unchanged between that PR's original base and head. The standard build's final local lint also exited 1: 652 errors and 2023 warnings. No error was on a changed line or added in the task files; all reported error-source files matched the current upstream base. Of 13 warnings in the nine task files, one existing UseKtx suggestion fell on the preference write now guarded by a successful result. The diagnostic fingerprint already existed; no warning fingerprint was added in those files. The existing local comparison report predates this PR and is not an exact fresh base build. The lint baseline, rules and workflows were not changed. F-Droid version metadata and its six validation-script tests passed separately.

Only synthetic data and isolated application IDs were used. Release builds used a test signing certificate; this is not a production-key upgrade test. No live official account, NodeWarden installation, physical ARM device or Android 17 was tested. The author's production-scale results are not part of this acceptance. Task applications and device backups were removed; the original packages, users, display settings and running emulator were retained. Per-build hashes and counts are in the [verification receipt](bitwarden-sync-identity-pr202-334.json).
