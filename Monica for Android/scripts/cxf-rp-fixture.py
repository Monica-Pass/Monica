"""Local HTTPS Digital Asset Links fixture for CxfProviderCeremonyTest (never for release builds)."""
from argparse import ArgumentParser
from datetime import datetime, timedelta, timezone
import json
from pathlib import Path
import re
import socketserver
import ssl

HOST = "rp.monica.test"


def setup(output, project):
    # The CA private key is ephemeral. The isolated APK trusts its public certificate only for HOST.
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import rsa
    from cryptography.x509.oid import ExtendedKeyUsageOID, NameOID

    original = (project / "app/src/debug/AndroidManifest.xml").read_text(encoding="utf8")
    if original.count("<application>") != 1:
        raise ValueError("Unexpected Debug manifest; merge the domain-specific fixture config manually")
    output.mkdir(parents=True, exist_ok=False)
    ca, key = (rsa.generate_private_key(public_exponent=65537, key_size=2048) for _ in range(2))
    now = datetime.now(timezone.utc)

    def name(value):
        return x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, value)])

    def cert(subject, public, is_ca):
        builder = (x509.CertificateBuilder().subject_name(name(subject)).issuer_name(name("CXF fixture"))
                   .public_key(public).serial_number(x509.random_serial_number())
                   .not_valid_before(now - timedelta(days=1)).not_valid_after(now + timedelta(days=3))
                   .add_extension(x509.BasicConstraints(ca=is_ca, path_length=0 if is_ca else None), critical=True))
        if not is_ca:
            builder = (builder.add_extension(x509.SubjectAlternativeName([x509.DNSName(HOST)]), critical=False)
                       .add_extension(x509.ExtendedKeyUsage([ExtendedKeyUsageOID.SERVER_AUTH]), critical=False))
        return builder.sign(ca, hashes.SHA256()).public_bytes(serialization.Encoding.PEM)

    raw, xml = output / "res/raw", output / "res/xml"
    raw.mkdir(parents=True)
    xml.mkdir()
    (raw / "cxf_test_ca.pem").write_bytes(cert("CXF fixture", ca.public_key(), True))
    (output / "cert.pem").write_bytes(cert(HOST, key.public_key(), False))
    (output / "key.pem").write_bytes(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                                      serialization.NoEncryption()))
    (xml / "cxf_fixture_trust.xml").write_text(
        '<network-security-config><base-config cleartextTrafficPermitted="true"><trust-anchors>'
        '<certificates src="system"/></trust-anchors></base-config><domain-config><domain>' + HOST +
        '</domain><trust-anchors><certificates src="@raw/cxf_test_ca"/></trust-anchors></domain-config></network-security-config>')
    (output / "debug-manifest.xml").write_text(original.replace("<application>",
        '<application android:networkSecurityConfig="@xml/cxf_fixture_trust">'), encoding="utf8")
    folder = output.resolve().as_posix().replace("'", "\\'")
    (output / "fixture.gradle").write_text("""
gradle.beforeProject { p -> if (p.path == ':app') p.plugins.withId('com.android.application') {
    p.extensions.getByName('androidComponents').finalizeDsl { a ->
        a.buildTypes.debug.applicationIdSuffix = '.cxfperf328.localedebug'
        a.sourceSets.debug.manifest.srcFile('%s/debug-manifest.xml')
        a.sourceSets.debug.res.srcDir('%s/res')
    }
} }
""" % (folder, folder), encoding="utf8")


def serve(output, packages, fingerprint, port):
    if not packages or not all(re.fullmatch(r'[a-zA-Z0-9_.]+\.localedebug', p) for p in packages):
        raise ValueError("Use isolated Debug package IDs")
    digest = fingerprint.replace(":", "").upper()
    if not re.fullmatch("[A-F0-9]{64}", digest):
        raise ValueError("Expected APK signer SHA-256")
    fingerprint = ":".join(digest[i:i + 2] for i in range(0, 64, 2))
    statements = json.dumps([{"relation": ["delegate_permission/common.get_login_creds"],
        "target": {"namespace": "android_app", "package_name": p, "sha256_cert_fingerprints": [fingerprint]}}
        for p in packages]).encode()
    tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    tls.load_cert_chain(output / "cert.pem", output / "key.pem")

    def request(sock):
        data = bytearray()
        while len(data) < 8192 and not data.endswith(b"\r\n\r\n"):
            b = sock.recv(1)
            if not b:
                break
            data.extend(b)
        return data.split(b"\r\n")[0]

    class Handler(socketserver.BaseRequestHandler):
        def handle(self):
            self.request.settimeout(8)
            if request(self.request) != b"CONNECT rp.monica.test:443 HTTP/1.1":
                return
            self.request.sendall(b"HTTP/1.1 200 Connection established\r\n\r\n")
            with tls.wrap_socket(self.request, server_side=True) as stream:
                if request(stream) == b"GET /.well-known/assetlinks.json HTTP/1.1":
                    stream.sendall(b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n"
                                   b"Content-Length: " + str(len(statements)).encode() + b"\r\n\r\n" + statements)
                    print("Served fixture association", flush=True)

    with socketserver.ThreadingTCPServer(("127.0.0.1", port), Handler) as server:
        server.serve_forever()


if __name__ == "__main__":
    cli = ArgumentParser(description=__doc__)
    cli.add_argument("action", choices=("setup", "serve"))
    cli.add_argument("directory", type=Path)
    cli.add_argument("--project", type=Path, default=Path.cwd())
    cli.add_argument("--package", action="append")
    cli.add_argument("--fingerprint")
    cli.add_argument("--port", type=int, default=28761)
    options = cli.parse_args()
    if options.action == "setup":
        setup(options.directory, options.project)
    else:
        serve(options.directory, options.package, options.fingerprint or "", options.port)
