#!/usr/bin/env python3
"""Fixture-only tests for fail-closed input handling, not proof about a real APK."""
import importlib.util
import io
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("x1252input", HERE / "verify-x1252-input.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class X1252Verification(unittest.TestCase):
    def test_wrong_checksum_is_rejected_before_scanners_or_output(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            fixture = root / "X.apkm"
            fixture.write_bytes(b"not a real APK")
            out = root / "accepted"
            p = subprocess.run([sys.executable, str(HERE / "verify-x1252-input.py"),
                                str(fixture), str(out), "--clamscan", "must-not-run"],
                               capture_output=True, text=True, timeout=15)
            self.assertNotEqual(p.returncode, 0)
            self.assertIn("APKM SHA-256 differs", p.stderr)
            self.assertFalse(out.exists())

    def test_exact_manifest(self):
        m = "package: name='com.twitter.android' versionCode='312520001' versionName='12.52.0-prod.01'"
        self.assertEqual(mod.manifest(m, True), "")
        self.assertEqual(mod.manifest(m + " split='config.ja'", False), "config.ja")
        for bad in [m.replace("prod.01", "beta.01"), m.replace("com.twitter.android", "com.twitter.android.lite"),
                    m.replace("312520001", "312520101"), m + " split='config.ja'"]:
            with self.assertRaises(ValueError):
                mod.manifest(bad, True)

    def test_all_splits_must_be_signed_only_by_expected_key(self):
        sig = "Verified using v3 scheme (APK Signature Scheme v3): true\n"
        cert = "Signer #1 certificate SHA-256 digest: " + mod.CERT_SHA
        mod.signer(sig + cert)
        for bad in [sig + cert.replace(mod.CERT_SHA, "1" * 64),
                    sig + cert + "\nSigner #2 certificate SHA-256 digest: " + "a" * 64,
                    sig.replace("true", "false") + cert]:
            with self.assertRaises(ValueError):
                mod.signer(bad)

    def test_incomplete_package_is_rejected(self):
        archive = io.BytesIO()
        with zipfile.ZipFile(archive, "w") as z:
            z.writestr("base.apk", "not an APK")
        archive.seek(0)
        with zipfile.ZipFile(archive) as z, self.assertRaises(ValueError):
            mod.checked_members(z)


if __name__ == "__main__":
    unittest.main()
