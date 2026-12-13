# Bitwarden v2 personal account changes and transfers

Tested both Android 1.0.335 Debug editions on MuMu Android 15 (API 35, x86_64) in a disposable Android user. The installed application and test package hashes matched the builds. Each edition passed the following final checks.

| Suite | Passed per edition |
| --- | ---: |
| JVM crypto, metadata, account, document and upload tests | 189 |
| Account management repository | 14 |
| Account management UI, one instrumentation process per case | 12 |
| Authentication, sync, documents, SSH and history | 89 |
| Cross-vault transfers, imports, attachments and folders | 115 |

## What the tests exercise

`BitwardenAccountManagementRepositoryInstrumentedTest` uses synthetic accounts, Room, Android local encryption and a MockWebServer fixture. It checks the password and KDF request payloads, lost responses, rejected changes, reauthentication and preservation of the user key, existing local records and queued work. It switches from Argon2id to PBKDF2 and back.

The original return trip failed after successful decryption because the transfer guard rejected every sealed item. The new copy and move tests upload a login with a protected custom field, change the password and KDF, then decrypt the original ciphertext. They remove the synthetic cache row, sync the item back and check the returned password, username, URL, notes, field value and protection flag. Copy leaves the source intact. Move checks local soft deletion after upload and the exact revision queued for remote deletion on return. The test stops at the queue and does not certify remote deletion.

The document suite also checks a sealed record with an unknown member. Cross-vault transfer stops before destination writes, while a folder move in the same account retains the original document. The account UI tests cover explicit review, cancellation, backgrounding, lock, account changes and large text.

## Limits and earlier failures

One combined build exhausted host memory. Packaging and JVM tests ran separately. A main-edition registration test failed once with a generic account error. The final full JVM suite passed without changes to registration, and the original failure remains unexplained. Running multiple Compose cases in one process intermittently timed out waiting for the initial dialog. Both editions passed all UI cases in isolated processes with the same assertions and timeout. The cause of the shared-process timeout remains open.

The main-edition transfer run completed after its host console disconnected. Android TestRunner recorded 115 tests with zero failures or ignored cases. The F-Droid release metadata checks also passed. No production cloud account, official-client interoperability, or signed Release upgrade was tested.
