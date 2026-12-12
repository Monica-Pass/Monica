"""Read Android's synthetic test files independently (Python 3.10+, PyKeePass, cryptography, mdbx CLI).

Example: python verify-cross-vault-samples.py SAMPLES --mdbx-cli /path/to/mdbx --extract-to NEW_DIRECTORY
The encrypted MDBX and its blob directory are kept together there. Do not run on a personal vault.
"""
import argparse
import base64
import hashlib
import hmac
import io
import json
import re
import subprocess
import time
import zipfile
from importlib.metadata import version
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from pykeepass import PyKeePass


ASSETS = Path(__file__).resolve().parents[1] / "app/src/androidTest/assets/cross-vault"
PASSWORD = "Synthetic transfer fixture password"
BINARY = bytes([0, 1, 2, 9, 10, 13, 127, 128, 255])


def asset(name):
    return json.loads((ASSETS / (name + ".json")).read_text("utf-8"))


def b64(value):
    return base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))


def wallet_cases():
    wallets = asset("portability")["wallet"]
    for kind, fields in wallets.items():
        yield "-" + kind, kind, fields
    for variant in asset("wallet-variants"):
        if not variant.get("unresolved"):
            kind = variant["type"]
            yield "-variant-" + variant["case"], kind, wallets[kind] | variant["fields"]


def check_properties(actual, expected, label):
    for key, value in expected.items():
        assert key in actual and json.dumps(actual[key], sort_keys=True) == json.dumps(value, sort_keys=True), (label, key)


def check_keepass_wallet(row, kind, expected):
    assert row.get_custom_property("MonicaItemType") == kind
    if kind != "BANK_CARD":
        assert row.is_custom_property_protected("MonicaItemData")
        check_properties(json.loads(row.get_custom_property("MonicaItemData")), expected, row.title)
        if expected.get("otpType") == "STEAM":
            uri = urlsplit(row.otp)
            params = parse_qs(uri.query, strict_parsing=True)
            assert (uri.scheme, uri.netloc, params["encoder"]) == ("otpauth", "totp", ["steam"])
            assert params["secret"] == [expected["secret"]] and params["digits"] == ["5"]
            assert params.get("period", ["30"]) == ["30"] and params.get("algorithm", ["SHA1"]) == ["SHA1"]
        return
    names = {
        "cardNumber": "Card Number", "cardholderName": "Card Holder", "expiryMonth": "Expiry Month",
        "expiryYear": "Expiry Year", "cvv": "Card CVV", "bankBranch": "Bank Branch", "pin": "PIN",
        "bankName": "Bank Name", "brand": "Brand", "cardType": "Card Type", "billingAddress": "Billing Address",
        "nickname": "Nickname", "validFromMonth": "Valid From Month", "validFromYear": "Valid From Year",
        "iban": "IBAN", "swiftBic": "SWIFT/BIC", "routingNumber": "Routing Number", "accountNumber": "Account Number",
        "branchCode": "Branch Code", "currency": "Currency", "customerServicePhone": "Customer Service Phone",
        "cardholderFirstName": "Cardholder First Name", "cardholderMiddleName": "Cardholder Middle Name",
        "cardholderLastName": "Cardholder Last Name",
    }
    assert set(expected) - {"customFields", "editorSectionOrder"} == set(names)
    for key, name in names.items():
        assert row.get_custom_property(name) == expected[key], (row.title, name)
    for key in ("cardNumber", "cvv", "pin", "iban", "swiftBic", "routingNumber", "accountNumber"):
        assert row.is_custom_property_protected(names[key]), key
    for field in expected["customFields"]:
        assert row.get_custom_property(field["label"]) == field["value"]
        assert row.is_custom_property_protected(field["label"]) == (field["type"] == "HIDDEN")
    if "editorSectionOrder" in expected:
        magic = "monica-card-presentation-v1:"
        raw = row.get_custom_property("MonicaItemData")
        assert row.is_custom_property_protected("MonicaItemData") and raw.startswith(magic)
        presentation = json.loads(base64.b64decode(raw[len(magic):], validate=True))
        assert presentation["editorSectionOrder"] == expected["editorSectionOrder"]


def check_signing_key(key, public):
    point = key.public_key().public_numbers()
    # Canonical COSE EC2 P-256 key written by this fixture.
    assert b64(public) == bytes.fromhex("a5010203262001215820") + point.x.to_bytes(32, "big") + bytes.fromhex("225820") + point.y.to_bytes(32, "big")
    challenge = b"synthetic cross-vault readback"
    key.public_key().verify(key.sign(challenge, ec.ECDSA(hashes.SHA256())), challenge, ec.ECDSA(hashes.SHA256()))


def check_passkey(key, public, seeds):
    check_signing_key(key, public)
    assert seeds["algorithm"] == "hmac-sha256" and b64(seeds["credWithoutUV"]) == bytes(range(64, 96))

    def prf(salt):
        return hmac.digest(b64(seeds["credWithUV"]), hashlib.sha256(b"WebAuthn PRF\0" + salt).digest(), "sha256")

    assert prf(b"") == b64("SL7OONb8mzsRO8wpQgyw9XXCWKg9NzMMJS_1R32uQZo")
    ciphertext = b64("ICnOl_YOr44-wY1IZio6_TWak2RxpktpGV6KeUZqyQ9qb1pe6xnocVbNztLkugfgfpE")
    assert AESGCM(prf(bytes(range(160, 192)))).decrypt(bytes(range(12)), ciphertext, b"rp.monica.test") == b"Before transfer: a readable vault."


def keepass(path):
    kp = PyKeePass(path, password=PASSWORD)

    def entry(suffix):
        found, = (e for e in kp.entries if e.title.endswith(suffix))
        return found

    login = entry("-vendor-fields")

    def decode(name, signature):
        raw = login.get_custom_property(name)
        assert login.is_custom_property_protected(name) and raw.startswith(signature)
        return json.loads(base64.b64decode(raw[len(signature):], validate=True))

    fields = []
    for name in decode("Monica.PortableMap.v1.0", "monica-map-v1:"):
        if name.startswith("Monica.PortableField."):
            fields.append(decode(name, "monica-custom-v1:"))
        else:
            fields.append([name, login.get_custom_property(name), login.is_custom_property_protected(name)])
    assert fields == [[f["name"], f["value"], f["hidden"]] for f in asset("vendor-fields")]
    assert login.password == asset("portability")["login"]["password"]
    a, = login.attachments
    assert (a.filename, a.data) == ("sample.bin", BINARY)
    alias = entry("Synthetic native aliases")
    assert alias.get_custom_property("pwd") == "independent secondary secret" and alias.is_custom_property_protected("pwd")
    plugin = entry("Synthetic native plug-in")
    native = asset("native-fields")["keepass"]
    assert plugin.get_custom_property(native["pluginName"]) == native["pluginValue"] and plugin.get_custom_property("Reference") == native["reference"]
    ssh, expected = entry("-SSH_KEY"), asset("special-logins")["SSH_KEY"]["sshKey"]
    for k, s in [("MonicaSshPublicKey", "publicKey"), ("MonicaSshPrivateKey", "privateKey"), ("MonicaSshFingerprint", "keyFingerprint")]:
        assert ssh.get_custom_property(k) == expected[s]
    assert ssh.is_custom_property_protected("MonicaSshPrivateKey")
    mafile, = (a for e in kp.entries for a in e.attachments if a.filename.endswith(".maFile"))
    assert asset("synthetic-mafile").items() <= json.loads(mafile.data).items()
    for suffix, kind, fields in wallet_cases():
        check_keepass_wallet(entry(suffix), kind, fields)
    special = asset("special-logins")
    for kind in ("GPG_KEY", "API_KEY"):
        check_properties(entry("-" + kind).custom_properties, special[kind]["fields"], kind)
    assert entry("-SSO").get_custom_property("SSO Provider") == special["SSO"]["fields"]["monica_sso_provider"]
    assert json.loads(entry("-WIFI").get_custom_property("MonicaWifiData")) == json.loads(special["WIFI"]["fields"]["monica_wifi_data"])
    assert entry("-BARCODE").password == "0012345678905"
    pk = entry("[Passkey]")
    record = json.loads(pk.get_custom_property("MonicaPasskeyData"))
    seeds = json.loads(record["privateKeyAlias"].split(":", 2)[2])["hmacCredentials"]
    key = serialization.load_pem_private_key(pk.get_custom_property("KPEX_PASSKEY_PRIVATE_KEY_PEM").encode(), None)
    check_passkey(key, record["publicKey"], seeds)
    return len(kp.entries), b64(record["publicKey"])


def mdbx(path, cli, directory, expected_public):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        assert len(set(names)) == len(names) and 3 <= len(names) < 100
        assert {"vault.mdbx", "vault.mdbx.backup.json"} <= set(names)
        assert sum(i.file_size for i in archive.infolist()) < 16 * 1024**2
        directory.mkdir(exist_ok=False)
        for name in names:
            assert name in ("vault.mdbx", "vault.mdbx.backup.json") or re.fullmatch(r"vault\.mdbx\.blobs/[0-9a-f]{2}/[0-9a-f]{2}/[0-9a-f]{64}", name)
            p = directory / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_bytes(archive.read(name))

    def run(*args):
        return subprocess.check_output([cli, "--vault", directory / "vault.mdbx", "--unlock-password", PASSWORD, *args])

    assert b"OK" in run("health")
    projects = run("project", "list").decode().splitlines()
    project, = (p.split()[0] for p in projects if p.endswith(".monica-root"))
    entries = [line.split("  ", 2) for line in run("entry", "list", project).decode().splitlines()]

    def entry(suffix):
        eid, = (eid for eid, _, title in entries if title.endswith(suffix))
        payload = run("entry", "get", eid, "--reveal").decode().replace("\r\n", "\n").rstrip("\n").split("Payload:\n", 1)[1]
        fields = dict(re.findall(r"(?ms)^  (\w+): (.*?)(?=\n  \w+: |\Z)", payload))
        return eid, fields

    eid, login = entry("-vendor-fields")
    assert login["password_plain"] == asset("portability")["login"]["password"]
    assert json.loads(login["custom_fields"]) == [
        dict(title=f["name"], value=f["value"], is_protected=f["hidden"], sort_order=i) for i, f in enumerate(asset("vendor-fields"))
    ]
    attachment, = run("attach", "list", "--entry-id", eid).decode().splitlines()
    assert "sample.bin" in attachment and hashlib.sha256(BINARY).hexdigest() in attachment
    # The CLI renders non-text to stdout as a preview. Compare its binary file export.
    exported = directory / "sample.bin"
    run("attach", "get", attachment.split()[0], "--output", exported)
    assert exported.read_bytes() == BINARY

    for suffix, _, expected in wallet_cases():
        payload = json.loads(entry(suffix)[1]["item_data"])
        check_properties(payload, expected, suffix)
    special = asset("special-logins")
    assert json.loads(entry("-WIFI")[1]["wifi_metadata"]) == json.loads(special["WIFI"]["fields"]["monica_wifi_data"])
    assert entry("-SSO")[1]["sso_provider"] == special["SSO"]["fields"]["monica_sso_provider"]
    assert entry("-BARCODE")[1]["password_plain"] == special["BARCODE"]["password"]
    for kind in ("API_KEY", "GPG_KEY"):
        fields = {f["title"]: f["value"] for f in json.loads(entry("-" + kind)[1]["custom_fields"])}
        assert special[kind]["fields"].items() <= fields.items()
    ssh = json.loads(entry("-SSH_KEY")[1]["ssh_key_data"])
    keys = special["SSH_KEY"]["sshKey"]
    assert [ssh[k] for k in ("privateKeyOpenSsh", "publicKeyOpenSsh", "fingerprintSha256")] == [keys[k] for k in ("privateKey", "publicKey", "keyFingerprint")]
    steam = json.loads(entry("portability-fixture")[1]["mafile_json"])
    assert asset("synthetic-mafile").items() <= steam.items()
    assert json.loads(entry("Synthetic native MDBX extension")[1]["vendorExtension"]) == asset("native-fields")["mdbx"]["vendorExtension"]
    pk = entry("-exchange")[1]
    assert b64(pk["public_key"]) == expected_public
    check_passkey(serialization.load_der_private_key(b64(pk["private_key_alias"]), None), pk["public_key"],
                  json.loads(pk["fido2_extensions"])["hmacCredentials"])
    return len(entries)


def local_backup(path):
    envelope = path.read_bytes()
    assert envelope.startswith(b"MONICA_ENC_V1") and 73 <= len(envelope) < 256 * 1024
    key = hashlib.pbkdf2_hmac("sha256", b"Synthetic ZIP password", envelope[13:45], 100000)
    plain = AESGCM(key).decrypt(envelope[45:57], envelope[57:], None)
    with zipfile.ZipFile(io.BytesIO(plain)) as z:
        assert sum(i.file_size for i in z.infolist()) < 1024 * 1024
        payload = "attachments_portable/payload.bin"
        manifest = "attachments_portable/attachments_portable.json"
        assert sorted(z.namelist()) == sorted(["passwords/password.json", "notes/note.json", "passkeys/key.json", manifest, payload])
        password = json.loads(z.read("passwords/password.json"))
        assert password["username"] == '  user:with;delimiters,"quoted"  '
        assert password["password"] == '  p;word:next,"quoted"\r\n换行\U0001f511  '
        assert password["customFields"] == [{"title": "Extra", "value": "field-LOCAL", "isProtected": True}]
        assert (password["creditCardExpiry"], password["notes"]) == ("09/2030", "第一行\n  缩进与空格  \n")
        note = json.loads(z.read("notes/note.json"))
        assert json.loads(note["itemData"])["content"] == note["notes"] == "Synthetic note"
        pk = json.loads(z.read("passkeys/key.json"))
        assert pk["boundPasswordId"] == password["id"] and pk["rpId"] == "login.example.invalid"
        assert pk["publicKeyAlgorithm"] == -7 and pk["signCount"] == 7
        signing = serialization.load_der_private_key(base64.b64decode(pk["privateKeyAlias"], validate=True), None)
        check_signing_key(signing, pk["publicKey"])
        attachment, = json.loads(z.read(manifest))["entries"]
        assert attachment["parentPasswordId"] == password["id"] and attachment["payloadPath"] == payload
        body = z.read(payload)
        assert len(body) == attachment["sizeBytes"] == 8192 and body == bytes(i * 37 % 256 for i in range(8192))
        assert hashlib.sha256(body).hexdigest() == attachment["sha256Hex"]
    return {"decrypted": True, "credentialTypes": ["login", "note", "passkey"], "attachmentBytes": len(body)}


def keepassxc(path, cli, directory):
    def run(*args):
        return subprocess.run([cli, *args], input=(PASSWORD + "\n").encode(), capture_output=True,
                              check=True, timeout=20).stdout

    titles = run("ls", "-q", "-R", "-f", path).decode("utf-8").splitlines()

    def title(suffix):
        value, = (name for name in titles if name.endswith(suffix))
        return value

    assert run("show", "-q", "-s", "-a", "PIN", path, title("-BANK_CARD")).decode().rstrip("\r\n") == "0000"
    # File export is binary-safe on Windows, unlike console output on some builds.
    binary = directory / "keepassxc-sample.bin"
    assert not binary.exists()
    run("attachment-export", "-q", path, title("-vendor-fields"), "sample.bin", binary)
    assert binary.read_bytes() == BINARY
    tested = []
    for suffix, kind, data in wallet_cases():
        if kind != "TOTP" or suffix not in {"-TOTP", "-variant-sha1", "-variant-sha512", "-variant-steam-standard"}:
            continue
        steam = data.get("otpType") == "STEAM"
        secret = base64.b32decode(data["secret"])
        if steam:
            assert secret == base64.b64decode(data["steamSharedSecretBase64"], validate=True)
        def code(counter):
            digest = hmac.digest(secret, counter.to_bytes(8, "big"), data["algorithm"].lower())
            offset = digest[-1] & 15
            number = int.from_bytes(digest[offset:offset + 4], "big") & 0x7fffffff
            if not steam:
                return str(number % 10**data["digits"]).zfill(data["digits"])
            alphabet = "23456789BCDFGHJKMNPQRTVWXY"
            chars = []
            for _ in range(5):
                number, symbol = divmod(number, len(alphabet))
                chars.append(alphabet[symbol])
            return "".join(chars)
        start = int(time.time()) // data["period"]
        actual = run("show", "-q", "-t", path, title(suffix)).decode().strip()
        end = int(time.time()) // data["period"]
        assert any(code(n) == actual for n in range(start, end + 1)), ("KeePassXC code mismatch", suffix)
        tested.append("Steam" if steam else data["algorithm"])
    assert set(tested) == {"SHA1", "SHA256", "SHA512", "Steam"}
    return {"version": run("--version").decode().strip(), "codesVerified": sorted(tested), "binaryAttachment": True}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("samples", type=Path)
    parser.add_argument("--mdbx-cli", required=True, type=Path)
    parser.add_argument("--keepassxc-cli", type=Path, help="Also compare real KeePassXC OTP codes and binary attachment export.")
    parser.add_argument("--extract-to", required=True, type=Path)
    args = parser.parse_args()
    if not __debug__:
        parser.error("Run with assertions enabled")
    names = ["cross-vault.kdbx", "cross-vault.mdbx.zip", "monica-local.enc.zip", "bitwarden-mixed.json"]
    def hashes_of_inputs():
        return {name: hashlib.sha256((args.samples / name).read_bytes()).hexdigest() for name in names}
    before = hashes_of_inputs()
    count, public = keepass(args.samples / names[0])
    objects = mdbx(args.samples / names[1], args.mdbx_cli, args.extract_to, public)
    xc = keepassxc(args.samples / names[0], args.keepassxc_cli, args.extract_to) if args.keepassxc_cli else None
    local = local_backup(args.samples / names[2])
    mixed = json.loads((args.samples / names[3]).read_text("utf-8"))["items"]
    assert len(mixed) == 7 and [entry["type"] for entry in mixed[1:-1]] == [1, 2, 3, 4, 5]
    assert mixed[0]["vendorExtension"] == "unmapped" and mixed[-1]["reprompt"] == 1
    assert hashes_of_inputs() == before
    print(json.dumps(dict(pykeepass=version("pykeepass"), kdbxEntries=count, mdbxEntries=objects,
                          mdbxCli=subprocess.check_output([args.mdbx_cli, "-V"]).decode().strip(),
                          attachmentBytes=len(BINARY), localBackup=local, keepassxc=xc,
                          inputsUnchanged=True, sha256=before), indent=2))
