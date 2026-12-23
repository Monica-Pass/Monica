"""Reject changed runtime inputs while accepting equivalent Git line endings."""

import json
import unittest
from pathlib import Path
from unittest.mock import patch

from verify_mdbx3_bundled_runtime import verify


ROOT = Path(__file__).resolve().parents[2]
ENGINE = ROOT / "Monica for Android/mdbx-engine"
PROVENANCE = ENGINE / "MDBX3_RUNTIME_PROVENANCE.json"


class RuntimeProvenanceTest(unittest.TestCase):
    def test_current_runtime_and_all_abis_match(self):
        verify(ROOT)

    def test_git_crlf_checkout_preserves_source_hashes(self):
        original = Path.read_bytes

        def crlf(path):
            data = original(path)
            return data.replace(b"\r\n", b"\n").replace(b"\n", b"\r\n") if path.suffix in {".json", ".kt", ".patch"} else data

        with patch.object(Path, "read_bytes", crlf):
            verify(ROOT)

    def reject_changed_bytes(self, relative, message):
        original = Path.read_bytes
        target = ENGINE / relative

        def changed(path):
            data = original(path)
            return data + b"changed" if path == target else data

        with patch.object(Path, "read_bytes", changed), self.assertRaisesRegex(ValueError, message):
            verify(ROOT)

    def test_binding_tamper_is_rejected(self):
        self.reject_changed_bytes("src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt", "binding SHA-256 mismatch")

    def test_manifest_tamper_is_rejected(self):
        self.reject_changed_bytes("MDBX3_SOURCE_MANIFEST.json", "manifest SHA-256 mismatch")

    def test_overlay_tamper_is_rejected(self):
        self.reject_changed_bytes("patches/native-mdbx3.patch", "overlay SHA-256 mismatch")

    def test_each_native_binary_tamper_is_rejected(self):
        for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
            with self.subTest(abi=abi):
                self.reject_changed_bytes(f"src/main/jniLibs/{abi}/libmdbx_ffi.so", "size mismatch")

    def reject_changed_provenance(self, modify, message):
        original = Path.read_text

        def changed(path, *args, **kwargs):
            text = original(path, *args, **kwargs)
            if path == PROVENANCE:
                value = json.loads(text)
                modify(value)
                return json.dumps(value)
            return text

        with patch.object(Path, "read_text", changed), self.assertRaisesRegex(ValueError, message):
            verify(ROOT)

    def test_changed_build_id_is_rejected(self):
        self.reject_changed_provenance(lambda p: p["main_native_artifacts"]["x86_64"].update(build_id="00" * 20), "build-id mismatch")

    def test_historical_validation_cannot_be_claimed(self):
        self.reject_changed_provenance(lambda p: p.update(historical_validation_applies_to_current_binary=True), "historical validation")

    def test_source_and_runtime_must_agree(self):
        for field in ("base_commit", "android_tree"):
            with self.subTest(field=field):
                self.reject_changed_provenance(lambda p: p.update({field: "0" * 40}), "source revision")

    def test_current_runtime_requires_mdbx3(self):
        self.reject_changed_provenance(lambda p: p["runtime"].update(storage_format="MDBX-2"), "storage format")

    def test_current_android_profiles(self):
        self.reject_changed_provenance(lambda p: p["runtime"]["android_profiles"].append("Glitter"), "profiles")

    def test_unknown_schema_is_rejected(self):
        self.reject_changed_provenance(lambda p: p.update(schema="future-unsupported"), "unexpected provenance schema")


if __name__ == "__main__":
    unittest.main()
