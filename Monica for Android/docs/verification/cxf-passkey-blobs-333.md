# Passkey blob credential exchange (1.0.333)

The standard Android app accepts CXF `credBlob` and the CXF `largeBlob` object when the selected vault can preserve them. A nonempty PRF/hmac-secret, enabled payment credential or unknown FIDO extension still blocks that passkey. The F-Droid edition shares the storage, assertion and backup paths; it does not ship the Google Play transfer UI.

| Destination | Where the bytes go |
| --- | --- |
| Monica Local | The existing encrypted key store holds one value for the signing key and its blobs; Room holds only a non-secret reference. Plain passkeys keep their existing key/reference format. |
| KeePass | The KDBX entry's protected Monica passkey field carries the complete value. The standard KPEX private-key PEM remains an ordinary signing key. Other KeePass clients are not assumed to implement the extensions. |
| MDBX | The encrypted native payload keeps the ordinary portable signing material in `private_key_alias` and the CXF blob fields in the optional `fido2_extensions` object. A Room projection is not a substitute for a successful native write. |
| Bitwarden | A valid blob-bearing passkey is excluded from the selected vault's preview and import result; other eligible credentials from the same batch can still be imported. |

Empty is distinct from absent. The decoder accepts up to 255 bytes of credBlob and up to 64 KiB of uncompressed largeBlob, checks the raw DEFLATE stream, declared size, trailing bytes and document budget, and retains the original compressed bytes. On a verified assertion, credBlob is in signed authenticator data with ED set; the client receives uncompressed largeBlob bytes when it asks to read. Writing a largeBlob returns `written: false`. Native applications need the RP's HTTPS Digital Asset Links login delegation; delegated browser origins must pass the existing signed-browser and RP checks. Secret bytes are not embedded in public metadata or diagnostics. An older client or a transfer limited to bare signing keys (such as Nearby sync) cannot be relied on to preserve blob data. Use a blob-aware encrypted backup or compatible credential exchange.

## Repeating the cold provider test

Use a disposable secondary user on an API 34+ emulator. The test runs the actual provider Activity, password confirmation and platform request/response types; the isolated Debug APK trusts a short-lived fixture CA **only** for `rp.monica.test`. No browser or Google account is impersonated. The test client verifies the original public key, RP hash, challenge, UP/UV/ED flags, signature and extension bytes. It does not establish that Chrome forwards the extensions on every Android release.

1. From the Android project run `python scripts/cxf-rp-fixture.py setup <new-scratch-dir>` (Python with `cryptography`). Build `:app:assembleDebug :app:assembleDebugAndroidTest` with `-PincludeX86TestAbi -I <scratch-dir>/fixture.gradle`. Install the matching packages only in the disposable user.
2. Run `python scripts/cxf-rp-fixture.py serve <scratch-dir> --package <isolated-debug-package> --fingerprint <APK-signer-SHA256> --port 28761` and `adb -s <serial> reverse --no-rebind tcp:28761 tcp:28761`. Only the fixture RP's association document is served; the fixture does not proxy other traffic.
3. Use `am instrument --user <id> -w -e cxfCeremony true -e cxfProxyPort 28761 -e syntheticMasterPassword <synthetic-password> -e class <method> <test-package>/androidx.test.runner.AndroidJUnitRunner`. Invoke `takagi.ru.monica.credentialexchange.CxfProviderCeremonyTest#prepare` and `#verifyColdAssertions` (fully qualify both) in **separate** instrumentations. The second phase rejects the original PID. Also run `#verifyNativeVaultAssertions`, which imports into native KDBX and MDBX, signs with the reloaded records and exports them again.
4. Run `CxfPasskeyBlobsDeviceTest` for all four destinations and `CxfImportCompatibilityInstrumentedTest` for extension-free credentials. Stop the fixture, remove only its reverse mapping and dispose of the test user.

## Verification on MuMu

Both editions passed all 29 focused JVM tests (19 CXF, 6 backup portability, 4 transfer policy; no skips). Each edition obtained passing results for 21 distinct MuMu device methods across the runs below (the F-Droid batch required one retest): three provider fixture phases and 18 import, portability and authentication lifecycle methods. Each successful method emitted an instrumentation success code. The standard edition also reran the cold provider and three four-vault checks on the final Debug package after adding key-only export guards. See the adjacent JSON for the exact APKs exercised by each run.

For ordinary Passkeys, the provider signed a fresh challenge both with and without an extension request, using the original key and returning no extension results. For a blob-bearing Passkey the same ordinary assertion also worked; only a read request returned the blob values. KeePass and MDBX were each tested through a provider assertion and subsequent export. The four-vault test independently parsed the CXF output and compared the private key and original compressed bytes. Bitwarden skipped the blob-bearing key but imported its companion login. An ordinary supported ES256 key could be imported, re-exported and used to sign in the storage test for all four vaults.

Each edition also upgraded a separate obfuscated 1.0.332 test installation to 1.0.333 with its data intact. Before and after the upgrade, the app exported an encrypted backup through the UI; a separate reader compared eight fields of the same synthetic ordinary Passkey, including the PKCS#8 bytes. The original master password still opened the vault and the original password item. A new password item survived a cold start, and restoring the earlier encrypted backup recovered the old password item without removing the new one. These were test-signed x86_64 R8 packages; the credential-provider signature checks above used Debug packages.

Earlier runs and retests:
- An early F-Droid Debug compile overlapped the new target-specific enum edit and failed on BITWARDEN_BLOB. The frozen Debug and R8 builds succeeded.
- An early standard device batch passed 6 of 18; 12 lifecycle tests failed their isolated package-name precondition. The test APK was rebuilt with the required perf328 package marker, without weakening the tests. The standard edition passed all 18 in a single run.
- The F-Droid device batch passed 17/18. The background-stop test observed the request finishing with no selected row but timed out waiting for the result caller after Home. That same method passed separately on the identical APKs. The initial timeout was not independently diagnosed.
- The test document picker rejected an early backup filename. After applying its accepted prefix, both 332 backups exported. The Windows adb transport for a synthetic encrypted legacy fixture was retried using ASCII transport and verified byte for byte.

No real Google account, Chrome extension forwarding, user credential, physical device or OEM was exercised. The reported batch of 22 cannot be certified from these fixtures.
