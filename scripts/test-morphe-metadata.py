#!/usr/bin/env python3
"""Validate Morphe remote-source manifests before publishing.

Morphe's created_at uses kotlinx.datetime.LocalDateTime: never include a timezone suffix.
Stable and opt-in beta manifests may target different released bundle versions.
"""
import argparse
import datetime
import hashlib
import json
import pathlib
import re
from urllib.parse import urlparse

root = pathlib.Path(__file__).resolve().parents[1]
patches = json.loads((root / "patches-list.json").read_text(encoding="utf-8"))
gradle = (root / "gradle.properties").read_text(encoding="utf-8")
match = re.search(r"(?m)^version\s*=\s*(\S+)\s*$", gradle)
assert match is not None, "gradle.properties must declare a version"
build_version = match.group(1)
slug = re.search(r"(?m)^sourceRepository\s*=\s*(\S+)\s*$", gradle)
assert slug is not None, "gradle.properties must declare sourceRepository"
repository = slug.group(1)
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--candidate", action="store_true", help="Validate the X 12.52 experimental working-branch candidate as well as the unchanged published manifests.")
args = parser.parse_args()
if not __debug__:
    raise SystemExit("Run metadata validation without Python optimization")

# The experimental bundle and published source intentionally have different versions.
# Preserve the published lane's original equality, URL and LocalDateTime checks.
published_build_version = build_version
if args.candidate:
    metadata = json.loads((root / "verification/x1252-candidate-metadata.json").read_text(encoding="utf-8"))
    assert repository == "rikunode/x-patch", "Wrong candidate source repository"
    assert build_version == "0.0.0-x1252-local", "Only the local X 12.52 build can use candidate mode"
    assert metadata.get("experimental") is True and metadata.get("published") is False and metadata.get("device_verified") is False, "Candidate status flags must be literal booleans"
    assert metadata == {
        "schema": "x1252-experimental-candidate-v1",
        "source_repository": repository,
        "version": build_version,
        "experimental": True,
        "published": False,
        "device_verified": False,
        "download_url": None,
        "package": "com.twitter.android",
        "app_version": "12.52.0-prod.01",
        "app_version_code": 312520001,
        "min_sdk": 29,
        "patches": ["Strict lists only", "Copy media URL"],
    }, "X 12.52 local candidate metadata does not match its build or experimental scope"
    # The exact published metadata is frozen at the candidate's audited base
    # 263243f44bbc9507a11189ed7916d7c20a6c955a. Normalize Git's Windows text endings only.
    for name, digest in {
        "patches-list.json": "1c55399392e050cb39c9ff4856f1e08f7b3d738250dc13fd75ffd64f0d6a7a08",
        "patches-bundle.json": "e9c150e4eebc9a387a585bc49fa8ea1f89c6134b2d1fbfa2e24656a6b5530295",
    }.items():
        published_bytes = (root / name).read_bytes().replace(b"\r\n", b"\n")
        assert hashlib.sha256(published_bytes).hexdigest() == digest, name + ": published metadata changed on candidate branch"
    assert not (root / "patches-bundle-beta.json").exists(), "Unexpected beta metadata on the candidate branch"
    published_build_version = "1.12.2-x.8"
    print(f"Experimental candidate {build_version}: scope metadata PASS (not a release or device test)")

assert patches["version"] == published_build_version, "Patches list and Gradle versions differ"

beta = root / "patches-bundle-beta.json"
manifest_paths = [root / "patches-bundle.json"] + ([beta] if beta.is_file() else [])
for filename in manifest_paths:
    manifest = json.loads(filename.read_text(encoding="utf-8"))
    version = manifest["version"]
    created = manifest["created_at"]
    assert re.fullmatch(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?", created), (
        f"{filename.name}: created_at must be timezone-free LocalDateTime, got {created!r}"
    )
    datetime.datetime.strptime(created.split(".")[0], "%Y-%m-%dT%H:%M:%S")
    parsed = urlparse(manifest["download_url"])
    assert parsed.scheme == "https" and parsed.netloc == "github.com", filename
    assert parsed.path == (
        f"/{repository}/releases/download/v{version}/patches-{version}.mpp"
    ), f"{filename.name}: download URL does not match version"
    assert isinstance(manifest.get("description"), str), filename
    assert manifest.get("signature_download_url") in (None, ""), filename
    print(f"{filename.name}: {version} metadata PASS")

candidate = json.loads((root / "patches-bundle.json").read_text(encoding="utf-8"))
assert candidate["version"] == published_build_version, (
    "Stable manifest, patch list and Gradle versions must agree"
)
print(f"Published bundle {published_build_version}: PASS")
