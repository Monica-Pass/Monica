# KeePass WebDAV connection state — 1.0.334

Ordinary and canonical F-Droid editions now revoke the browser's connection, directory and pending confirmations whenever the server URL, username or password changes. Reconnecting starts at the root. This fixes the reproduced case where a directory browsed on server A was used for a folder creation on newly entered server B before B had been connected or browsed. The existing visual design is preserved. PR #201 is outside this change.

Each explicit connection owns an immutable credential snapshot kept only in memory. A distinct object identity separates connections even when the user changes a value and changes it back. Credential edits and dismissal cancel pending browser work and invalidate that identity. Connection, listing and folder-creation results check the identity before publishing. Navigation and confirmation callbacks verify the connection they displayed; accepted operations use its snapshot and displayed path.

Already dispatched HTTP requests cannot reliably be recalled: a folder creation already sent to A may finish on A, but cannot be redirected to B or restore A's directory. Database creation/attachment retains the existing ViewModel-owned execution after the browser closes. No persistence format, cryptography, authentication policy, dependency or provider implementation changes.

## Verification

- Both Debug main APKs were rebuilt from the changed production source. Selected JVM tests: **24/24 per edition**, no failures or skips. Later builds changed only test fixtures and reused those same main APKs; hashes are in the accompanying results JSON.
- MuMu Android 15 / API 35 / x86_64: **10/10 new device regressions per edition**. Real Compose browser, ViewModel, in-memory Room and loopback HTTP servers cover URL/account/password edits, changing back to old credentials, delayed connection failures and directory responses, an in-flight folder creation, queued stale actions and confirmations, reconnecting/creating at root and dismissal.
- Previous ordinary main APK with the new assertions: **three expected failures**, at the missing NotConnected state after account/password/ABA edits. The preceding audit also recorded `MKCOL /Projects/AuditOnly` on B with a path browsed only on A.
- Existing retry/navigation/cancel and real manager routing tests passed on both editions. The separate keyboard reachability case failed because MuMu's accessibility API did not provide the expected IME window. A bounded ordinary diagnostic reported an IME surface/input view while screenshots still did not show a keyboard. This is **not counted as passed**, and its test assertions were not weakened.
- Bilingual unreleased 334 notes and both F-Droid code 42 changelogs updated. F-Droid metadata validation and six script tests passed.

Earlier failed fixtures are retained locally: the first new suite incorrectly counted the browser sheet itself as a confirmation and attempted to scroll a non-scrollable field (0/10); the second invoked detached Compose click wrappers (6/10). The final fixture identifies only confirmation windows and delivers queued callbacks within the same UI turn, before the old nodes detach. Production code and timeout/assertion requirements were not relaxed. The initial create-name selector was also corrected before its final use.

## Real Jianguoyun acceptance

The user supplied a dedicated Jianguoyun WebDAV test account after synthetic validation. Credentials were transferred through stdin into a private file inside the isolated test package, consumed and deleted by the test, and excluded from source, artifacts and this report. No existing vault was opened, attached or modified.

Final real-server acceptance passed on **both editions**: one end-to-end method each, covering all three credential edits and reconnects (ordinary 44.551 s; F-Droid 19.092 s including runner/ADB overhead). Results and milestones are recorded in the accompanying JSON. The test browses a task-owned empty directory, edits each credential without submitting invalid credentials, restores it and requires an explicit reconnect at the root. The external acceptance harness is intentionally kept local so unattended CI cannot contact a real account.

Provider constraints encountered during fixture setup: an overlong root folder name was rejected with HTTP 400 (`sandbox name is too long`); a shorter task-owned root sandbox was created successfully, but Jianguoyun returns 403 for HEAD/deletion there while PROPFIND succeeds. The initial HEAD/cleanup assertions were therefore unsuitable for this provider. Subsequent acceptance reuses that single empty sandbox and performs only connection tests and listings. The user explicitly elected to remove the empty root sandbox in Jianguoyun later; its exact name is recorded only in the local task handoff.

One earlier read-only ordinary run passed the endpoint edit but timed out during the account reconnect. Its cause remains unconfirmed. The harness then gained redacted terminal-error detection without extending its 30-second timeout; both final runs passed on the unchanged production APKs. This is a later successful acceptance, not a claim that every real-server run passed.

## Cleanup and limits

Only isolated acceptance packages and synthetic local data are removed; the original MuMu user, settings, configuration and disk are preserved, with MuMu left running. The previously removed advertising store remains absent. Failed diagnostics and source snapshots remain local; superseded test APKs are replaced in place, with their hashes retained. No APK delivery, tag or release is part of this change.

Coverage is API35/x86_64/Debug, synthetic loopback data and the authorized Jianguoyun scenario. It does not establish physical OEM, Release/R8, old-release upgrade, other providers, real vault writes or arbitrary network-failure behavior.
