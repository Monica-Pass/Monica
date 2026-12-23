#!/usr/bin/env python3
"""Verify the checked-in MDBX3 Android libraries against their provenance file."""

from __future__ import annotations

import argparse
import hashlib
import json
import struct
import sys
from pathlib import Path


EXPECTED_MACHINES = {
    "arm64-v8a": 183,  # EM_AARCH64
    "armeabi-v7a": 40,  # EM_ARM
    "x86_64": 62,  # EM_X86_64
}
LIBRARY_NAME = "libmdbx_ffi.so"


def align4(value: int) -> int:
    return (value + 3) & ~3


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def source_sha256(path: Path) -> str:
    # Source descriptors and Kotlin bindings may be checked out with CRLF on Windows.
    return hashlib.sha256(path.read_bytes().replace(b"\r\n", b"\n")).hexdigest()


def build_ids(data: bytes) -> list[str]:
    if data[:4] != b"\x7fELF" or len(data) < 20:
        raise ValueError("library is not a complete ELF shared object")
    byte_order = {1: "<", 2: ">"}.get(data[5])
    if byte_order is None:
        raise ValueError("ELF has an unsupported byte order")

    results: list[str] = []
    cursor = 0
    while True:
        cursor = data.find(b"GNU\x00", cursor)
        if cursor < 12:
            break
        header = cursor - 12
        try:
            namesz, descsz, note_type = struct.unpack_from(
                f"{byte_order}III", data, header
            )
        except struct.error:
            break
        name_offset = header + 12
        desc_offset = name_offset + align4(namesz)
        end = desc_offset + descsz
        if (
            namesz == 4
            and descsz == 20
            and note_type == 3
            and data[name_offset:desc_offset].startswith(b"GNU\x00")
            and end <= len(data)
        ):
            results.append(data[desc_offset:end].hex())
        cursor += 4
    return results


def verify(root: Path) -> None:
    provenance_path = root / "Monica for Android/mdbx-engine/MDBX3_RUNTIME_PROVENANCE.json"
    provenance = json.loads(provenance_path.read_text(encoding="utf-8"))
    schema = provenance.get("schema")
    expected_format = "MDBX-2"
    if schema == "monica-android-mdbx3-runtime-v1":
        expected_format = "MDBX-3"
        engine = provenance_path.parent
        if provenance.get("historical_validation_applies_to_current_binary", False) is not False:
            raise ValueError("historical validation must not be attributed to the current runtime")
        if provenance.get("source_manifest") != "MDBX3_SOURCE_MANIFEST.json":
            raise ValueError("unexpected MDBX3 source manifest")
        source = engine / provenance["source_manifest"]
        if source_sha256(source) != provenance.get("source_manifest_sha256"):
            raise ValueError("MDBX3 source manifest SHA-256 mismatch")
        manifest = json.loads(source.read_text(encoding="utf-8"))
        if (manifest.get("schema") != "monica-android-mdbx3-source-v1"
                or manifest.get("normalization") != "LF for text, raw binary fixtures"
                or manifest.get("source") != "https://github.com/Monica-Pass/Mdbx"
                or not manifest.get("inputs")):
            raise ValueError("unexpected MDBX3 source manifest contract")
        for field in ("base_commit", "android_tree"):
            if not manifest.get(field) or manifest[field] != provenance.get(field):
                raise ValueError(f"MDBX3 source revision mismatch: {field}")
        patch = engine / "patches/native-mdbx3.patch"
        if (manifest.get("patch") != "patches/native-mdbx3.patch" or not patch.resolve().is_relative_to(engine)
                or source_sha256(patch) != manifest.get("patch_sha256")):
            raise ValueError("MDBX3 overlay SHA-256 mismatch")
        binding = engine / "src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt"
        metadata = provenance["binding"]
        if metadata.get("normalization") != "LF" or source_sha256(binding) != metadata.get("sha256"):
            raise ValueError("MDBX3 Kotlin binding SHA-256 mismatch")
        runtime = provenance["runtime"]
        if runtime.get("name") != "MDBX3" or runtime.get("schema_version") != 17 or metadata.get("uniffi_contract_version") != 30:
            raise ValueError("unexpected MDBX3 runtime or binding version")
        if runtime.get("android_profiles") != ["Sky", "Multi", "Power"]:
            raise ValueError("unexpected MDBX3 Android profiles")
        artifacts = provenance["main_native_artifacts"]
    elif schema == "monica-mdbx3-runtime-provenance-v1":
        if provenance.get("status") != "preview":
            raise ValueError("bundled MDBX3 runtime must remain marked preview")
        if provenance.get("runtime", {}).get("native_library") != LIBRARY_NAME:
            raise ValueError("unexpected MDBX3 native library name")
        artifacts = provenance.get("artifacts", {})
    elif schema == "monica-mdbx-glitter-portable-provenance-v2":
        if provenance.get("status") != "portable-implemented-validation-in-progress":
            raise ValueError("portable Glitter validation must remain marked in progress")
        if provenance.get("historical_validation_applies_to_current_binary") is not False:
            raise ValueError("historical validation must not be attributed to the current runtime")
        if provenance.get("source_manifest") != "GLITTER_SOURCE_MANIFEST.json":
            raise ValueError("unexpected portable source manifest")
        engine_root = provenance_path.parent
        if source_sha256(engine_root / "GLITTER_SOURCE_MANIFEST.json") != provenance.get("source_manifest_sha256"):
            raise ValueError("portable source manifest SHA-256 mismatch")
        binding = engine_root / "src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt"
        if source_sha256(binding) != provenance.get("binding", {}).get("sha256"):
            raise ValueError("portable Kotlin binding SHA-256 mismatch")
        artifacts = provenance.get("main_native_artifacts", {})
    elif schema == "monica-mdbx-native-integration-provenance-v3":
        if provenance.get("status") != "android-gap-validated":
            raise ValueError("unexpected Android native integration validation status")
        if provenance.get("historical_validation_applies_to_current_binary") is not False:
            raise ValueError("historical validation must not be attributed to the current runtime")
        if provenance.get("source_manifest") != "NATIVE_INTEGRATION_332_SOURCE_MANIFEST.json":
            raise ValueError("unexpected native integration source manifest")
        engine_root = provenance_path.parent
        manifest_path = engine_root / provenance["source_manifest"]
        if source_sha256(manifest_path) != provenance.get("source_manifest_sha256"):
            raise ValueError("native integration source manifest SHA-256 mismatch")
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        if manifest.get("schema") != "monica-mdbx-native-integration-332-source-v2" or manifest.get("hashNormalization") != "LF":
            raise ValueError("unexpected native integration source hash encoding")
        patch = (engine_root / manifest["patch"]).resolve()
        if not patch.is_relative_to(engine_root) or source_sha256(patch) != manifest.get("patchSha256"):
            raise ValueError("native integration overlay SHA-256 mismatch")
        binding = engine_root / "src/main/java/uniffi/mdbx_ffi/mdbx_ffi.kt"
        if source_sha256(binding) != provenance.get("binding", {}).get("sha256") or source_sha256(binding) != manifest.get("bindingSha256"):
            raise ValueError("native integration Kotlin binding SHA-256 mismatch")
        artifacts = provenance.get("main_native_artifacts", {})
    else:
        raise ValueError("unexpected provenance schema")
    runtime = provenance.get("runtime", {})
    if runtime.get("storage_format") != expected_format:
        raise ValueError(f"MDBX3 bundled runtime must keep the {expected_format} storage format")
    if set(artifacts) != set(EXPECTED_MACHINES):
        raise ValueError("provenance must contain exactly the three Android ABIs")

    library_root = root / "Monica for Android/mdbx-engine/src/main/jniLibs"
    for abi, expected_machine in EXPECTED_MACHINES.items():
        record = artifacts[abi]
        path = library_root / abi / LIBRARY_NAME
        if not path.is_file():
            raise ValueError(f"missing bundled library: {path}")
        data = path.read_bytes()
        if len(data) != int(record["bytes"]):
            raise ValueError(f"size mismatch for {abi}")
        actual_hash = hashlib.sha256(data).hexdigest()
        if actual_hash != record["sha256"]:
            raise ValueError(f"SHA-256 mismatch for {abi}")
        if data[:4] != b"\x7fELF":
            raise ValueError(f"{abi} is not an ELF shared object")
        machine = int.from_bytes(data[18:20], "little" if data[5] == 1 else "big")
        if machine != expected_machine:
            raise ValueError(f"{abi} has ELF machine {machine}, expected {expected_machine}")
        ids = build_ids(data)
        if ids != [record["build_id"]]:
            raise ValueError(f"GNU build-id mismatch or duplicate note for {abi}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    args = parser.parse_args()
    try:
        verify(args.root.resolve())
    except (OSError, ValueError, KeyError, json.JSONDecodeError) as error:
        print(f"MDBX3 bundled runtime verification failed: {error}", file=sys.stderr)
        return 1
    print("MDBX3 bundled runtime verification passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
