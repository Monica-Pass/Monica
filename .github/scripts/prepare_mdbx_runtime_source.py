#!/usr/bin/env python3
"""Reconstruct the Android runtime source from its pinned base and verified overlay."""

import argparse
import json
import subprocess
from pathlib import Path

from verify_mdbx3_bundled_runtime import sha256, source_sha256, verify


def prepare(root: Path, source: Path) -> None:
    verify(root)
    engine = root / "Monica for Android/mdbx-engine"
    provenance = json.loads((engine / "MDBX3_RUNTIME_PROVENANCE.json").read_text(encoding="utf-8"))
    manifest = json.loads((engine / provenance["source_manifest"]).read_text(encoding="utf-8"))
    native = provenance["schema"] == "monica-mdbx-native-integration-provenance-v3"
    base = manifest["baseCommit" if native else "base_commit"]
    expected_patch = manifest["patchSha256" if native else "patch_sha256"]
    current = provenance["schema"] == "monica-android-mdbx3-runtime-v1"
    files = manifest["inputs" if native or current else "files"]
    head = subprocess.check_output(["git", "-C", str(source), "rev-parse", "HEAD"], text=True).strip()
    if head != base:
        raise ValueError("MDBX checkout does not match the Android source manifest")
    if subprocess.check_output(["git", "-C", str(source), "status", "--porcelain"], text=True).strip():
        raise ValueError("Apply the runtime overlay only to a clean, isolated checkout")
    patch = (engine / manifest["patch"]).resolve()
    if not patch.is_relative_to(engine) or source_sha256(patch) != expected_patch:
        raise ValueError("MDBX source overlay SHA-256 mismatch")
    subprocess.run(["git", "-C", str(source), "apply", "--check", str(patch)], check=True)
    subprocess.run(["git", "-C", str(source), "apply", "--index", str(patch)], check=True)
    if current:
        tree = subprocess.check_output(["git", "-C", str(source), "write-tree"], text=True).strip()
        if tree != manifest["android_tree"]:
            raise ValueError(f"Reconstructed MDBX source tree mismatch: {tree}")
    for name, expected in files.items():
        path = (source / name).resolve()
        digest = sha256 if current and path.suffix == ".mdbx" else source_sha256
        if not path.is_relative_to(source) or digest(path) != expected:
            raise ValueError(f"Reconstructed MDBX source mismatch: {name}")
    print(f"Verified {len(files)} MDBX source files for the current Android bindings")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--source", type=Path, required=True)
    args = parser.parse_args()
    prepare(args.root.resolve(), args.source.resolve())
