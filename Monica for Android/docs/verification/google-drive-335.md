# Google Drive verification — regular Android 1.0.335

Tested on 2026-12-12 with a debug application ID suffix, MuMu API 35 x86_64, an isolated Android user and synthetic data. Drive responses came from local HTTP fixtures. No Google account, cloud vault or production OAuth grant was used.

| Check | Result |
| --- | --- |
| Debug application and instrumentation packaging | Passed |
| 11 targeted JVM suites | 152 passed, no failures or skips |
| MuMu instrumentation | 8 distinct methods passed in both orders (18.407 s and 17.186 s) |
| Resource consistency | 8 strings in each of 19 configurations |

The JVM suites cover paginated duplicate names, incomplete searches, 401 handling, upload destination validation, cancellation and damaged downloads, stale or ignored conditional writes, account/file identity, backup markers, MDBX transport and existing repository guards. The device runs exercised encrypted archive upload and recovery (including a wrong password, corruption and account change), two native MDBX replicas exchanging an incremental commit, the management and filtering routes, disconnected forms, and hiding the backup page when locked. The archive fixture uses the real archive codec and calls the publisher directly; it does not automate the entire backup wizard.

Earlier runs exposed a test form argument mismatch, an outdated guard for unsupported Bitwarden wallet types, and an ambiguous title/button selector. After those corrections, separate runs exposed a rotating UI host and a foreground change while restoring an archive. The final tests wait for the portrait window and use a foreground activity for restoration instead of forcing the foreground flag. The production session checks remain active.

The live KDBX round trip, Google consent, account switching, server support for conditional updates, physical devices and release/R8 builds were not verified. See [configuration and live checks](../development/google-drive.md) before distribution.
