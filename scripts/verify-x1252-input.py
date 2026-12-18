#!/usr/bin/env python3
"""Offline-only: verify one published X APKM before sharing its base with the patch tests.
Run with local Android SDK build-tools and ClamAV. Never fetch, submit, install, or sign an APK.
The exported receipt is evidence about these input bytes, not about patch or mobile behavior.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

# This exact arm64 + armv7, minAPI32, 120-480dpi variant only. Do not rename XAPK to APKM.
# https://www.apkmirror.com/apk/x-corp/twitter/x-12-52-0-prod-01-release/x-12-52-0-prod-01-3-android-apk-download/
APKM_SHA = "6faa29dbd776ec241a2e714c15033fead2d0c8bc48c8a20efa08bafdbad3dbd6"
# https://x.com/.well-known/assetlinks.json : com.twitter.android; same cert listed on this variant.
CERT_SHA = "0fd9a0cfb07b65950997b4eaebdc53931392391aa406538a3b04073bc2ce2fe9"
PACKAGE, VERSION, CODE = "com.twitter.android", "12.52.0-prod.01", "312520001"


def check(condition, message):
    if not condition:
        raise ValueError(message)


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def command(*args):
    # Windows SDK includes apksigner.bat. Only run caller-selected installed tools, never bundle code.
    # Input paths passed to SDK wrappers below point to our generated ASCII filenames.
    out = subprocess.run([str(arg) for arg in args], check=True,
                         stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
                         errors="replace", timeout=900)
    return out.stdout


def checked_members(z):
    names = [x.filename for x in z.infolist()]
    check(len(names) == len(set(names)), "ambiguous ZIP member names")
    members = [x for x in z.infolist() if x.filename.lower().endswith(".apk")]
    check(len(members) == 33 and names.count("base.apk") == 1, "wrong APK set")
    check(all(not x.is_dir() and not (x.flag_bits & 1)
              and 0 < x.file_size <= 512 * 1024 * 1024 for x in members)
          and sum(x.file_size for x in members) <= 1024**3, "unexpected/encrypted/oversize splits")
    return members


def manifest(stdout, is_base):
    line = next((x for x in stdout.splitlines() if x.startswith("package: ")), "")
    fields = dict(re.findall(r"([\w]+)='([^']*)'", line))
    check(fields.get("name") == PACKAGE and fields.get("versionCode") == CODE,
          "incorrect package or version code")
    if is_base or fields.get("versionName"):
        check(fields.get("versionName") == VERSION, "wrong versionName")
    split = fields.get("split", "")
    check(is_base == (not split), "base/split declaration mismatch")
    return split


def signer(stdout):
    checks = re.findall(r"(?im)^Signer #\d+ certificate SHA-256 digest:\s*([a-f0-9:]+)\s*$", stdout)
    check(len(checks) == 1 and checks[0].replace(":", "").lower() == CERT_SHA,
          "not the expected single X signing certificate")
    check(re.search(r"(?im)^Verified using v(?:2|3(?:\.\d+)?) scheme[^\n]*?: true\s*$", stdout),
          "no verified v2/v3 signature")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("apkm", type=Path)
    p.add_argument("output", type=Path, help="new, private output directory outside Git")
    for name in ("apksigner", "aapt2", "clamscan"):
        p.add_argument("--" + name, default=name, help="already installed local tool")
    a = p.parse_args()
    src, dest = a.apkm.resolve(), a.output.resolve()
    check(src.is_file() and src.suffix.lower() == ".apkm", "expected original .apkm")
    check(not dest.exists() and dest.parent.is_dir(), "output must be a new directory")
    check(Path(__file__).resolve().parents[1] not in dest.parents, "output must be outside repo")
    with tempfile.TemporaryDirectory(prefix="morphe-x1252-") as tmp:
        tmp = Path(tmp)
        candidate = tmp / "source.apkm"
        shutil.copyfile(src, candidate)
        check(sha256(candidate) == APKM_SHA, "APKM SHA-256 differs from selected published variant")
        scans = [candidate]
        roots = []
        with zipfile.ZipFile(candidate) as archive:
            for i, entry in enumerate(checked_members(archive)):
                base = entry.filename == "base.apk"
                part = tmp / ("base.apk" if base else f"split{i}.apk")
                with archive.open(entry) as fin, part.open("xb") as fout:
                    shutil.copyfileobj(fin, fout)
                scans.append(part)
                roots.append((base, part))
        av = command(a.clamscan, "--version").strip()
        check(av.startswith("ClamAV ") and "\n" not in av, "local ClamAV version not identified")
        scanlog = command(a.clamscan, "--stdout", "--no-summary", "--alert-exceeds-max=yes",
                          "--max-filesize=512M", "--max-scansize=2G", *scans)
        ok_paths = {os.path.normcase(os.path.normpath(line[:-4])) for line in scanlog.splitlines()
                    if line.endswith(": OK")}
        check(all(os.path.normcase(os.path.normpath(str(f))) in ok_paths for f in scans),
              "scanner did not explicitly clear every input")
        split_ids = set()
        for base, part in roots:
            signer(command(a.apksigner, "verify", "--verbose", "--print-certs", part))
            sid = manifest(command(a.aapt2, "dump", "badging", part), base)
            check(sid not in split_ids, "duplicate split declaration")
            split_ids.add(sid)
        body = {"schema": "x1252-input-v1", "apkmSha256": APKM_SHA,
                "baseSha256": sha256(tmp / "base.apk"), "signerSha256": CERT_SHA,
                "packageName": PACKAGE, "versionName": VERSION, "versionCode": CODE,
                "apkCount": str(len(roots)), "av": "ClamAV", "avVersion": av, "avResult": "clean"}
        dest.mkdir(mode=0o700, exist_ok=False)
        shutil.copyfile(tmp / "base.apk", dest / "base.apk")
        (dest / "input.properties").write_text("".join(f"{k}={v}\n" for k, v in body.items()),
                                                encoding="utf-8")
    print("Input verified. Patching, signing and device acceptance have NOT been run.")


if __name__ == "__main__":
    main()
