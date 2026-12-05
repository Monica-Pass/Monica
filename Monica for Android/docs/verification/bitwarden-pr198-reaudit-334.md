# Bitwarden PR 198: second review

Version 1.0.334 remains unreleased. This review integrates main `bad5d48e240a24913f41abdf3bb37f529f005260` into PR `908db9d550475ceefe102373a24c59596da389f0`.

## Corrected findings

- The existing symmetric key represents authenticated type-2 encryption, but the decryptor accepted type-0 ciphertext or a parsed object without a MAC. The official SDK downgrade vector reproduced this defect. Decryption now requires type 2, a full MAC, a 16-byte IV and valid ciphertext block length, before constant-time MAC comparison and AES decryption.
- Cipher parsing accepted trailing segments and string decoding silently replaced invalid UTF-8. Exact segment counts and strict decoding now reject these cases. Independent Python cryptography vectors cover parent/item key wrapping, Unicode and empty text; a wrong key must fail. Standard encrypted writes and database schema are unchanged.
- Partial custom-field projection missed compound `monica.content.*` metadata, passkey bindings and URL rules. Readable reserved names and existing local compound metadata now prevent an incomplete record from replacing a complete credential, including unchanged revisions and opaque remote names. The generated local URL-rule row alone does not block all ordinary logins.
- Unsupported encryption formats were incorrectly treated as optional damaged fields. They now report unsupported and retain the old record/source revision. Unknown or unauthenticated formats never become successful partial downloads.

Ordinary-login partial reads remain useful: authenticated readable content can be shown with a warning, complete original encrypted source and prior readable fields retained, and updates blocked until the full fetched remote baseline validates. Fully opaque metadata on a first download cannot reveal a credential type; the source remains retained and uploads blocked. This is not recovery of the opaque plaintext.

## Current upstream comparison

Compared the current [Keyguard source](https://github.com/AChep/keyguard-app/tree/ed7d29d1bf79d994adcc3e4d6d2267b0d9cdabca), [official Android](https://github.com/bitwarden/android/tree/1862658f0766728c3ff9fae66ab022beb80b764d), and [SDK](https://github.com/bitwarden/sdk-internal/tree/f946b437c9c99f1f598d5a22d0596a704538ffc4) snapshots retrieved on 2026-12-05. Android actually pins SDK `4.0.0-10594-fb5bf50a`; its relevant source was checked separately at `fb5bf50aa28648ebb590edcba88c21395f668476`.

Both upstreams use the owner key, then unwrap the item key when present. Monica retains that behavior without falling back after a failed item/organization authentication. Official SDK `cipher/field.rs` distinguishes lenient optional field projection from strict decryption; Keyguard's field transformation propagates errors. Neither behavior recovers missing original keys.

The SDK [symmetric cipher implementation](https://github.com/bitwarden/sdk-internal/blob/f946b437c9c99f1f598d5a22d0596a704538ffc4/crates/bitwarden-crypto/src/enc_string/symmetric.rs) supplies the public downgrade vector and strict UTF-8 reference. Upstreams also support type-7 COSE and sealed documents; Monica's current key/model path remains legacy type 2. Unsupported v2 formats are retained/rejected, not repaired by this PR. Historical MAC-failure reports do not establish a v2 cause or prove the original corruption mechanism.

## Verification

The pre-fix targeted JVM run produced 17 tests: 11 passed and six failed as expected (four authentication/parser/text cases, compound metadata, unsupported-format classification). Exact negative source snapshots and raw XML remain in local evidence.

The final Debug build passed 96 targeted JVM tests. MuMu Android 35/x86_64 passed 28 service/HTTP/Room instrumentation methods, including per-item and organization key behavior, remote source preservation, ordinary partial reads, compound credential retention, session cancellation, and blocked uploads. Invalid-core upload cases use the matching remote revision to exercise authentication rather than merely a revision conflict.

Three separate process phases created synthetic records and an encrypted backup on the pre-fix Debug app, installed the fixed app with retained data, unlocked with the original password, read old local/Bitwarden ciphertext, rejected an incorrect backup password, restored the original encrypted backup through the real restore applier, wrote a new record, and read old/new records after another cold start.

The pre-fix and final R8 Release apps built successfully; the final build took 512.826 seconds. External instrumentation repeatedly referenced Kotlin/coroutine bridge methods removed by production shrinking. Test-only harness repairs did not change the production APK or add keep rules, but did not establish a valid R8 runtime run. Those failures are retained and are not counted as passes. Upgrade/restore results above are Debug results, not R8 results.

All build artifacts and caches reside physically on D:. Original users/data/display and the running MuMu instance are preserved; only owned test packages are removed at cleanup. The companion JSON contains final hashes and measured results. Private user logs/screenshots are excluded.

## Limits

No user database or live Bitwarden/Vaultwarden account was modified. No physical-device, final Release/R8 runtime or F-Droid validation is claimed. Type-7/COSE support and recovery of already opaque historical fields remain outside this PR. F-Droid integration is deferred while the PR remains unmerged. The earlier review report remains as historical evidence.

## Subsequent integration

PR #198 has now been merged. F-Droid validation and the completed ordinary Release UI upgrade/backup and mapped crypto checks are documented in [the merge follow-up](bitwarden-pr198-merge-334.md). Earlier failures and limitations above are historical evidence and remain preserved.
