# WebAuthn PRF for new passkeys (1.0.335)

In **Settings → Autofill & passkeys**, **Enable PRF for new passkeys** is off on a fresh installation. The provider's own settings page uses the same preference. The preference is read only during software registration. Enabling it never adds secrets to an existing credential; disabling it never removes them or stops an existing credential from using PRF.

| New registration | What the relying party receives |
| --- | --- |
| No standard `extensions.prf` request (including raw CTAP `hmac-secret` alone) | No PRF output, no seeds stored |
| PRF requested but the switch is off, or the target is a Bitwarden vault | `prf.enabled: false`; an ordinary signing credential, no seeds |
| PRF requested, switch on, supported local, KeePass or MDBX storage | `prf.enabled: true`; `results.first` and optionally `results.second` if `prf.eval` was requested |

The provider uses the final Credential Manager request, checks user verification and the caller/RP, and generates two independent 32-byte secrets in the protected key bundle. Assertions use the UV secret. The [WebAuthn PRF calculation](https://www.w3.org/TR/webauthn-3/#prf-extension) is HMAC-SHA-256 over SHA-256 of the UTF-8 bytes of `WebAuthn PRF`, one zero byte, and the raw input. Only results are returned to the RP. This is an extension to the signing credential, not a new signing algorithm.

The badge **PRF · Cannot transfer to Bitwarden** describes the destination's limitation. The details also explain restrictions belonging to the signing key itself. Mixed selections and individual transfers are checked before writing: a PRF credential cannot be moved or copied to a Bitwarden vault or folder. A Bitwarden login can link to an eligible local credential without moving its private key. Other signing-key restrictions, including device-bound legacy keys, still apply.

Monica's encrypted backup and full CXF serialization preserve the signing key and both seeds. Local → supported KeePass or MDBX writes and native MDBX → MDBX transfers retain the entire bundle. Do not infer support for the reverse direction or every target from the file format name. Bitwarden imports omit the incompatible credential instead of creating a signing-only replacement.

The ordinary Android edition can also send credentials to another password manager. Android identifies the receiving app and the requested credential types but does not attest that the receiver retains PRF. Monica omits the whole PRF credential from that handoff and reports the skip before sending; ordinary credentials remain eligible. This does not change the full CXF codec or the encrypted backup.

## Verification

- JVM: independent salt vectors, seed validation and independence, omitted/unsupported/malformed requests, both PRF outputs, transfer planning, backup policy, CXF, portability cache and settings search.
- Android: toggle the real switch; register with the switch off and on; register without an extension and to a synthetic Bitwarden vault. Reject an unassociated caller without saving a row. After disabling the switch, restart the provider, sign with the same public key and compare both PRF outputs after local use, CXF into KeePass and encrypted ZIP restore into MDBX.
- Storage: attempt a Bitwarden move and copy, verify the original remains, read real KDBX and MDBX targets, compare the public key and both PRF results after transfer. Test a mixed ordinary/PRF export to a receiver without verified PRF support.
- UI: follow the settings search result without toggling the preference; check the PRF badge and the original signing-key restriction independently.

The device fixture uses Android 15 (API 35, x86_64) on MuMu, platform request/response envelopes, a synthetic native RP and an isolated test profile. Its TLS trust is scoped to that RP and debug package. It does not certify any particular browser's extension forwarding, a live Bitwarden account, release minification, or a physical authenticator.

On 2026-12-11 each edition passed 78 targeted JVM tests and a complete 10-method device run. In a separate in-place upgrade, the pre-switch build created a PRF credential and populated a synthetic corpus. Without clearing app data, the new build defaulted the switch to off, used the old ordinary and PRF credentials, verified signatures and both PRF outputs, and repeated the CXF/KDBX and encrypted ZIP/MDBX checks. Earlier QA runs included a MuMu orientation relaunch and a badge assertion on the container instead of its text child; they are not counted as passes.
