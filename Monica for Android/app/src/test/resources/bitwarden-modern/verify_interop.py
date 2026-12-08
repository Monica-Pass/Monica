"""Independent wire reader for public synthetic vectors (cbor2 + PyCryptodome).

Usage: python verify_interop.py official-vectors.json kotlin-output.json
This verifies the official framing with a separate CBOR/AEAD implementation. It is not
a live Bitwarden service or official client test. No user data is accepted or logged.
"""
import base64
import hashlib
import hmac
import json
import sys
from pathlib import Path

import cbor2
from Crypto.Cipher import AES, ChaCha20_Poly1305
from Crypto.Hash import CMAC
from Crypto.Util.Padding import unpad

TEXT = "application/x.bitwarden.utf8-padded"
DOCUMENT = "application/x.bitwarden.cbor-padded"


def b64(value):
    return base64.b64decode(value, validate=True)


def bitwarden_unpad(value):
    count = value[-1]
    assert count and count <= len(value) and value[-count:] == bytes([count]) * count
    return value[:-count]


def key(raw):
    if len(raw) == 64:
        identifier = hashlib.sha256(cbor2.dumps({1: 4, -1: raw})).digest()[:16]
        return (2, raw, identifier)
    parsed = cbor2.loads(bitwarden_unpad(raw))
    assert parsed[1] == 4 and len(parsed[-1]) == 32 and len(parsed[2]) == 16
    return (parsed[3], parsed[-1], parsed[2])


def open_cose(encoded, material, document=False):
    algorithm, raw, identifier = material
    protected, unprotected, ciphertext = cbor2.loads(encoded)
    header = cbor2.loads(protected)
    assert header[1] == (-70011 if algorithm == 2 else algorithm)
    assert header[4] == identifier
    if document:
        assert header[3] == DOCUMENT and header[-80002] == 2 and header[-80001] == 1
    nonce = unprotected[5]
    aad = cbor2.dumps(["Encrypt0", protected, b""])
    if algorithm == 2:
        encrypted, tag = ciphertext[:-32], ciphertext[-32:]
        authenticated = (b"bitwarden.aes256-cbc-hmac-sha256-aead.v1" + nonce +
                         len(encrypted).to_bytes(8, "big") + encrypted + len(aad).to_bytes(8, "big") + aad)
        assert hmac.compare_digest(hmac.digest(raw[32:], authenticated, "sha256"), tag)
        plaintext = unpad(AES.new(raw[:32], AES.MODE_CBC, nonce).decrypt(encrypted), 16)
    elif algorithm == -70000:
        cipher = ChaCha20_Poly1305.new(key=raw, nonce=nonce)
        cipher.update(aad)
        plaintext = cipher.decrypt_and_verify(ciphertext[:-16], ciphertext[-16:])
    else:
        assert algorithm in (3, -70010)
        if algorithm == -70010:
            outputs = []
            for counter in (1, 2):
                mac = CMAC.new(raw, ciphermod=AES)
                mac.update(counter.to_bytes(2, "big") + b"X\0" + nonce[:12])
                outputs.append(mac.digest())
            raw = b"".join(outputs)
        cipher = AES.new(raw, AES.MODE_GCM, nonce=nonce[-12:])
        cipher.update(aad)
        plaintext = cipher.decrypt_and_verify(ciphertext[:-16], ciphertext[-16:])
    if header[3] in (TEXT, DOCUMENT):
        # Bitwarden's minimum-length padding is PKCS#7-like, without a block-alignment rule.
        plaintext = bitwarden_unpad(plaintext)
    return plaintext, header[3]


def open_string(value, material):
    if value.startswith("7."):
        return open_cose(b64(value[2:]), material)
    assert value.startswith("2.") and material[0] == 2
    iv, ciphertext, tag = map(b64, value[2:].split("|"))
    raw = material[1]
    assert hmac.compare_digest(hmac.digest(raw[32:], iv + ciphertext, "sha256"), tag)
    return unpad(AES.new(raw[:32], AES.MODE_CBC, iv).decrypt(ciphertext), 16), None


def open_document(value, material):
    container = json.loads(value)
    assert container["format_version"] == 1
    cek_bytes, format_ = open_string(container["wrapped_cek"], material)
    if format_ == 101:
        parsed = cbor2.loads(cek_bytes)
        cek = (parsed[3], parsed[-1], parsed[2])
    else:
        assert format_ in (None, "application/x.bitwarden.legacy-key")
        cek = key(cek_bytes)
    plaintext, _ = open_cose(b64(container["envelope"]), cek, document=True)
    return cbor2.loads(plaintext)


def main():
    official = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    legacy = key(bytes(range(64)))
    assert open_string(official["cbcText"], legacy)[0].decode() == "Type 7 AES-256-CBC-HMAC test vector"
    assert open_cose(b64(official["xchacha"]), (-70000, bytes(range(32)), bytes(range(16))))[0] == b"Message test vector"
    for vector in official["documents"]:
        plaintext, _ = open_cose(b64(vector["envelope"]), key(b64(vector["key"])), document=True)
        assert cbor2.loads(plaintext)["version"] == "1"
    for vector in official["sealed"]:
        assert open_document(vector["data"], key(b64(vector["key"])))["content"]["name"] == "Test Cipher"
    samples = json.loads(Path(sys.argv[2]).read_text(encoding="utf-8"))
    for sample in samples:
        material = key(b64(sample["key"]))
        assert open_string(sample["text"], material)[0].decode("utf-8") == sample["expectedText"]
        assert open_document(sample["sealed"], material) == sample["expectedDocument"]
    print(json.dumps({"officialDocuments": len(official["documents"]),
                      "officialSealed": len(official["sealed"]), "officialPrimitiveVectors": 2,
                      "kotlinWriterSamples": len(samples), "passed": True}))


if __name__ == "__main__":
    main()
