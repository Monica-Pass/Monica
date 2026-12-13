"""Independent reader for BitwardenAccountV2Test's encrypted synthetic output only."""
import hashlib
import hmac
import json
import sys
from pathlib import Path

import cbor2
from argon2.low_level import Type, hash_secret_raw
from Crypto.PublicKey import RSA
from dilithium_py.ml_dsa import ML_DSA_44
from verify_interop import b64, key, open_document, open_string


def signed_payload(encoded, public, kid, namespace):
    protected, unprotected, payload, signature = cbor2.loads(b64(encoded))
    assert not unprotected
    assert cbor2.loads(protected) == {1: -48, 3: 60, 4: kid, -80000: namespace}
    message = cbor2.dumps(["Signature1", protected, b"", payload])
    assert ML_DSA_44.verify(public, message, signature)
    assert not ML_DSA_44.verify(public, message + b"\0", signature)
    return cbor2.loads(payload)


def verify(sample):
    registration, cipher = sample["registration"], sample["cipher"]
    unlock = registration["masterPasswordUnlock"]
    auth = registration["masterPasswordAuthentication"]
    assert unlock["kdf"] == auth["kdf"] == {"kdfType": 1, "iterations": 6, "memory": 32, "parallelism": 4}
    assert auth["salt"] == unlock["salt"] == registration["email"] == "synthetic@example.test"
    password = b"Synthetic long Password 42!"
    master = hash_secret_raw(password, hashlib.sha256(auth["salt"].encode()).digest(), 6, 32768, 4, 32, Type.ID)
    assert hashlib.pbkdf2_hmac("sha256", master, password, 1) == b64(auth["masterPasswordAuthenticationHash"])
    stretched = b"".join(hmac.digest(master, label + b"\x01", "sha256") for label in (b"enc", b"mac"))
    user = key(open_string(unlock["masterKeyWrappedUserKey"], key(stretched))[0])
    assert user[0] == -70010 and user[2].hex() == unlock["containedKeyId"] == cipher["encryptedByKeyId"]

    keys = registration["accountKeys"]
    signing = keys["signatureKeyPair"]
    raw, content_type = open_string(signing["wrappedSigningKey"], user)
    assert content_type == 101
    akp = cbor2.loads(raw)
    public, _ = ML_DSA_44.key_derive(akp[-2])
    assert public == akp[-1] and akp[4] == [1]
    assert cbor2.loads(b64(signing["verifyingKey"])) == {1: 7, 2: akp[2], 3: -48, 4: [2], -1: public}
    assert signed_payload(keys["securityState"]["securityState"], public, akp[2], 2) == {"version": 2}
    rsa = keys["publicKeyEncryptionKeyPair"]
    secret, content_type = open_string(rsa["wrappedPrivateKey"], user)
    assert content_type == 284
    spki = RSA.import_key(secret).public_key().export_key(format="DER")
    assert spki == b64(rsa["publicKey"])
    assert signed_payload(rsa["signedPublicKey"], public, akp[2], 1) == {
        "algorithm": 0, "contentFormat": 0, "publicKey": spki
    }

    raw, content_type = open_string(cipher["key"], user)
    item = cbor2.loads(raw)
    assert content_type == 101 and item[3] == -70010 and item[2] != user[2] and item[-1] != user[1]
    document = open_document(cipher["data"], (item[3], item[-1], item[2]))
    assert document["version"] == "1" and document["content"]["name"] == "Synthetic account"
    assert document["content"]["typeData"]["password"] == "Synthetic login"


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Requires Python assertions")
    verify(json.loads(Path(sys.argv[1]).read_text(encoding="utf-8")))
    print("Verified synthetic registration, both ML-DSA signatures, RSA binding and sealed login")
