# Google Drive in the regular Android app

The Drive integration uses Google Play services authorization and Google Drive REST. It is exclusive to the regular Android edition. No service account, Firebase configuration, OAuth client secret, or downloaded client JSON is part of the application.

## Enable interactive authorization

1. Enable the **Google Drive API** in the Google Cloud project. Configure the OAuth consent screen and audience. For an external application in Testing, add the Google accounts that will test it.
2. Create an **Android** OAuth client matching the installed application ID and signing certificate SHA-1. The production application ID is `takagi.ru.monica`. Register each distinct signing identity used for testing or distribution separately, including the Play App Signing certificate for a Play-distributed build. A debug or instrumentation build with an application ID suffix needs its **actual** ID, not the production one.
3. Enable the `https://www.googleapis.com/auth/drive.file` scope. Monica also uses identity scopes to verify that the authorized Google account matches the account bound to the database. Switching accounts does not revoke other accounts. Error 10 during authorization is a reason to recheck the installed package/signature pair.
4. On a device with Google Play services, open the Drive entry, select the test account and consent. Use disposable databases and an independent local backup when validating a new cloud configuration.

## What the browser can see

The browser lists files created by Monica or explicitly authorized to this OAuth application by a compatible Google Drive flow. It does not enumerate every file in the account. The Android system document picker grants a **content URI**, not Drive REST access; opening an existing file through the system file picker remains a separate operation. For full multi-device MDBX synchronization, both the bootstrap file and its companion directory must be accessible to the same OAuth application.

## File handling and live checks

New objects use Drive-generated IDs; upload completion is verified against SHA-256. A duplicate name is ambiguous for a path-based lookup. Backup records and database bindings retain the Google account and file identities; changing an account must not redirect a pending write to another account.

Drive v3 file versions and content digests are not HTTP entity tags. Before replacing a mutable database, Monica tests v2 media updates on its **own small temporary file**. It requires a matching conditional write to succeed and a subsequent write with the stale tag to return HTTP 412 without changing the bytes. It trashes the probe, then uses the real database’s current validator on the update. If the provider cannot demonstrate conditional updates, Monica stops before issuing a replacement against the database. New uploads and immutable MDBX objects do not need this capability. A network interruption or process death can leave a probe or a newly uploaded file in Drive; Monica never removes other files merely because they share a name.

A successful check is reusable for up to one hour on the same account, device boot and app installation version. Each replacement still sends the strong ETag for the expected file revision in If-Match. For a bound KDBX, Monica checks the upload response against the file ID, advancing version, size and SHA-256 of the encrypted bytes. Incomplete receipts require matching metadata for that revision. Missing size or checksum then requires a byte-for-byte download and another version check. A contradictory receipt fails verification.

Before treating a signing configuration as verified, perform interactive consent, account switch and cancel, upload and restore an encrypted archive, create and reopen a KDBX, and create and synchronize an MDBX vault from a second installation. Test an external KDBX edit between reads and writes. Local HTTP fixtures can establish how Monica handles errors and races; they cannot certify a particular Google account, Play services build, or Google Cloud configuration.

References: [Android authorization](https://developers.google.com/identity/authorization/android), [Drive scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), [upload protocols and generated IDs](https://developers.google.com/workspace/drive/api/guides/manage-uploads), [Drive v2 file metadata](https://developers.google.com/workspace/drive/api/reference/rest/v2/files).
