# WebAuthn PRF at registration

An RP requests the [WebAuthn PRF extension](https://www.w3.org/TR/webauthn-3/#prf-extension) with `extensions: { prf: {} }`. On a supported software credential it receives `clientExtensionResults.prf.enabled: true`. If it supplies `prf.eval`, the registration response also includes `results.first` and, if requested, `results.second`. Only get requests can use `evalByCredential`. The CTAP authenticator extension name `hmac-secret` is not a substitute for the WebAuthn client extension.

Monica reads the final Credential Manager request and verifies its caller and RP before preparing the credential’s PRF. Each new PRF credential has two independent 32-byte secrets in its protected key bundle. The web-facing operation uses only the UV secret, with the same evaluation as an assertion: HMAC-SHA-256 over SHA-256 of the UTF-8 bytes of `WebAuthn PRF`, one zero byte, and the raw input. The RP never receives the secrets.

Local, KeePass and MDBX storage can preserve the bundle. The Bitwarden sync format used by Monica cannot, so registration there returns `prf.enabled: false` and stores an ordinary passkey. A registration without `prf` stores no seeds and returns no PRF output. Existing credentials are not modified.

Regression coverage:

- `PasskeyRegistrationPrfTest` checks independent credential secrets, unsupported and omitted requests, rejected inputs, both output values against independent salt vectors, encrypted-backup policy, and CXF export/import.
- The opt-in Android provider fixture `CxfProviderCeremonyTest.registerSoftwareCredentialsWithAndWithoutPrf` drives the creation Activity with a platform request, a synthetic native RP and master-password verification. It checks the final request against a different candidate query, rejects an unassociated caller without creating a row, and checks the real registration response.
- In a separate process, `registeredPrfWorksAfterColdStartAndBothPortableTransfers` verifies signed assertions for the original local credential, a CXF import into KDBX, and an encrypted ZIP restored to MDBX. Both PRF outputs must match the registration outputs for the same inputs; the original public key must verify every signature.

The device fixture exercises Monica's provider Activities and Android's request/response envelopes. It does not measure which browsers forward the extension through their credential picker, or test a physical CTAP authenticator. This change does not add a signing algorithm.

Both editions passed 57 targeted JVM tests and six device tests on Android 15 (API 35, x86_64). The three existing assertion lookup tests for cancellation, lock and timeout require their own isolated package identity. They passed there; the initial attempt in the registration fixture was rejected by the package guard before exercising lookup.
