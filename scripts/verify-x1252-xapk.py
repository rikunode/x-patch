#!/usr/bin/env python3
"""Verify an untouched Uptodown XAPK for X 12.52.0-prod.01, offline.

Only the checksum independently seen on the selected public Uptodown listing
is accepted. Supply the original filename from the download receipt, not a
renamed APK/APKM. The cited page is not fetched. This gate is separate from
the pinned APKMirror APKM gate.
"""
import argparse
import json
from pathlib import Path
import re
import runpy
import shutil
import stat
import tempfile
import zipfile

# Reuse the exact product/certificate and tool checks without changing the APKM gate.
_common = runpy.run_path(str(Path(__file__).with_name("verify-x1252-input.py")))
PACKAGE = _common["PACKAGE"]
VERSION = _common["VERSION"]
CODE = _common["CODE"]
CERT_SHA = _common["CERT_SHA"]
check, command, sha256, signer = (_common[k] for k in ("check", "command", "sha256", "signer"))

SCHEMA = "x1252-uptodown-xapk-input-v1"
PUBLISHED_SHA256_SOURCE = "https://twitter.en.uptodown.com/android/download/1253914288-x"
PUBLISHED_SHA256 = "720b9d941a96c206829af49c57e79230b9add472dd42c29b8805525dca3c5e26"
ARM64_SPLIT = "config.arm64_v8a"
MAX_ARCHIVE = 1024**3
MAX_MEMBER = 512 * 1024**2
REPO = Path(__file__).resolve().parents[1]


def check_source(apk, published_name):
    check(not apk.is_symlink() and apk.is_file() and apk.suffix.lower() == ".xapk",
          "provide the original XAPK file, not a link or a renamed APK/APKM")
    check(published_name == apk.name, "filename differs from the published original")
    check(0 < apk.stat().st_size <= MAX_ARCHIVE, "bad archive size")


def checked_members(archive):
    entries = archive.infolist()
    check(2 <= len(entries) <= 128, "unexpected number of ZIP members")
    seen = set()
    result = []
    for entry in entries:
        name = entry.filename.rstrip("/")
        parts = name.split("/")
        check(all(x not in {"", ".", ".."} for x in parts) and
              not re.search(r"[\\:\x00-\x1f]", name) and len(name) <= 240,
              "unsafe ZIP member name")
        check(name.casefold() not in seen, "ambiguous ZIP member names")
        seen.add(name.casefold())
        mode = stat.S_IFMT(entry.external_attr >> 16)
        check(mode in {0, stat.S_IFDIR if entry.is_dir() else stat.S_IFREG} and
              not (entry.flag_bits & 1) and 0 <= entry.file_size <= MAX_MEMBER,
              "unexpected member type, encryption, or size")
        if name.lower().endswith(".apk"):
            check(len(parts) == 1 and not entry.is_dir() and entry.file_size > 0,
                  "APK members must be regular top-level files")
            result.append(entry)
    check(2 <= len(result) and sum(x.file_size for x in entries) <= MAX_ARCHIVE,
          "not a bounded split archive")
    return result


def check_local_av(scanner, files):
    version = command(scanner, "--version").strip()
    check(version.startswith("ClamAV ") and "\n" not in version, "local ClamAV not identified")
    lines = command(scanner, "--stdout", "--no-summary", "--alert-exceeds-max=yes",
                    "--max-filesize=512M", "--max-scansize=2G", *files).splitlines()
    def normalized(path):
        # Paths here are newly generated local files, never archive paths.
        return str(Path(path).resolve())
    clean = {normalized(line[:-4]) for line in lines if line.endswith(": OK")}
    check(all(normalized(path) in clean for path in files), "ClamAV did not clear every input")
    return version


def inspect_manifest(aapt2, file):
    s = command(aapt2, "dump", "badging", file)
    line = next((l for l in s.splitlines() if l.startswith("package: ")), "")
    pairs = re.findall(r"([\w]+)='([^']*)'", line)
    fields = dict(pairs)
    check(len(fields) == len(pairs), "ambiguous package manifest fields")
    split = fields.get("split", "")
    check(fields.get("name") == PACKAGE and fields.get("versionCode") == CODE,
          "unexpected package or versionCode")
    check(fields.get("versionName") == VERSION or (split and not fields.get("versionName")),
          "unexpected versionName")
    return split


def check_arm64(file):
    with zipfile.ZipFile(file) as module:
        return any(not x.is_dir() and x.file_size > 0 and
                   re.fullmatch(r"lib/arm64-v8a/[^/\\]+\.so", x.filename)
                   for x in module.infolist())


def verify(a):
    check_source(a.xapk, a.published_filename)
    expected_sha = PUBLISHED_SHA256
    check(re.fullmatch(r"[0-9a-f]{64}", expected_sha) is not None,
          "independently published SHA-256 not configured")
    src, dest = a.xapk.resolve(), a.output.resolve()
    check(not dest.exists() and dest.parent.is_dir(), "output must be a new directory")
    check(dest != REPO and REPO not in dest.parents, "output must be outside the repo")

    with tempfile.TemporaryDirectory(prefix="morphe-x1252-xapk-", dir=dest.parent) as temp:
        temp = Path(temp)
        # Preserve the exact archive filename, and pass only generated names for extracted APKs.
        original = temp / "_archive" / src.name
        original.parent.mkdir()
        shutil.copyfile(src, original)
        check(sha256(original) == expected_sha, "XAPK SHA-256 differs from the published checksum")

        modules = []
        with zipfile.ZipFile(original) as archive:
            for i, entry in enumerate(checked_members(archive)):
                path = temp / f"module{i:03}.apk"
                with archive.open(entry) as f, path.open("xb") as to:
                    shutil.copyfileobj(f, to)
                modules.append((entry.filename, path))
        scanned = [original] + [path for _, path in modules]
        av_version = check_local_av(a.clamscan, scanned)

        by_split, manifest_records = {}, []
        for zip_name, path in modules:
            signer(command(a.apksigner, "verify", "--verbose", "--print-certs", path))
            split = inspect_manifest(a.aapt2, path)
            check(split not in by_split, "duplicate APK split declaration, including base")
            by_split[split] = path
            manifest_records.append({"archiveEntry": zip_name, "splitId": split or None, "sha256": sha256(path)})
        check("" in by_split, "exactly one base APK is required")
        check(ARM64_SPLIT in by_split and check_arm64(by_split[ARM64_SPLIT]), "signed arm64-v8a split with libraries required")

        evidence = {
            "schema": SCHEMA, "xapkSha256": expected_sha,
            "originalFilename": src.name, "publishedSha256Source": PUBLISHED_SHA256_SOURCE,
            "baseSha256": sha256(by_split[""]), "signerSha256": CERT_SHA,
            "packageName": PACKAGE, "versionName": VERSION, "versionCode": CODE,
            "apkCount": len(modules), "arm64SplitId": ARM64_SPLIT, "entries": manifest_records,
            "av": "ClamAV", "avVersion": av_version, "avResult": "clean", "avCount": len(scanned),
        }
        dest.mkdir(mode=0o700, exist_ok=False)
        (dest / "original").mkdir(mode=0o700)
        preserved = dest / "original" / original.name
        base = dest / "base.apk"
        shutil.copyfile(original, preserved)
        shutil.copyfile(by_split[""], base)
        check(sha256(preserved) == expected_sha and sha256(base) == evidence["baseSha256"], "copy changed")
        # Write evidence last: an incomplete output never has a verification receipt.
        (dest / "input-xapk.json").write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")
    return evidence


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("xapk", type=Path, help="untouched, publisher-named XAPK")
    parser.add_argument("output", type=Path, help="new directory inside an already private location, outside Git")
    parser.add_argument("--published-filename", required=True, help="original filename from the Uptodown download receipt")
    for name in ("apksigner", "aapt2", "clamscan"):
        parser.add_argument("--" + name, default=name, help="already installed local tool")
    verify(parser.parse_args(argv))
    print("XAPK input verified. Patching, signing and device acceptance have NOT been run.")


if __name__ == "__main__":
    main()
