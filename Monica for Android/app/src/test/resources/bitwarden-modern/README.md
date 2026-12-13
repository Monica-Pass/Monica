# Bitwarden modern-format vectors

`official-vectors.json` extracts public synthetic test vectors from Bitwarden SDK, copyright Bitwarden Inc. The applicable upstream license outside `bitwarden_license/` is a choice of GPL-3.0 or Bitwarden SDK License; these vectors are used under GPL-3.0. Monica's repository retains the GPL license. No account data or user keys are included.

Sources:

- [Current audited SDK](https://github.com/bitwarden/sdk-internal/tree/29f91beeaebfce2ca8f9ff5da106c3ed0e3ff6cc), `crates/bitwarden-crypto/src/enc_string/symmetric.rs` and `crates/bitwarden-vault/src/cipher/cipher.rs` and their COSE/envelope modules.
- [User-pinned SDK](https://github.com/bitwarden/sdk-internal/tree/f946b437c9c99f1f598d5a22d0596a704538ffc4); the sealed example is retained separately to verify compatibility with that revision.
- [Upstream license](https://github.com/bitwarden/sdk-internal/blob/29f91beeaebfce2ca8f9ff5da106c3ed0e3ff6cc/LICENSE) and [GPL-3.0](https://github.com/bitwarden/sdk-internal/blob/29f91beeaebfce2ca8f9ff5da106c3ed0e3ff6cc/LICENSE_GPL.txt).

`verify_interop.py` is an independent reader using cbor2 and PyCryptodome (not Monica's CBOR or crypto implementation). Run it with this fixture and JSON emitted by `BitwardenModernCryptoTest` via the `monica.modern.interop.output` JVM system property. It checks official messages and Kotlin-generated Type 2, XChaCha and XAES text/sealed messages. Eight primitive document vectors include upstream types that Monica does not expose; this does not imply app support for types 6–8. This is protocol interoperability evidence, not a real official-client/account round trip.

`account-v2.json` contains the public synthetic v2 fixture from
[Bitwarden SDK test_accounts.rs](https://github.com/bitwarden/sdk-internal/blob/3bc960095e35f0adfcfe4d24079a9cebe1b10481/crates/bitwarden-core/src/client/test_accounts.rs)
(`test_bitwarden_com_account_v2`, copyright Bitwarden Inc., GPL-3.0). The five values are unmodified.

To check the other direction, set the JVM test property `monica.account.v2.output` to an output file
while running `BitwardenAccountV2Test`. Run `python verify_account_v2.py <output-file>` with
`argon2-cffi`, `cbor2`, `pycryptodome` and `dilithium-py` installed. The script accepts the synthetic
test registration and checks its password derivation, account keys, signed state and sealed login
independently of the Android implementation.
