#!/usr/bin/env python3
"""Synthetic fixtures only: never fetch an XAPK or run Android/AV commands."""
import argparse
from contextlib import redirect_stderr
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("xapk_gate", Path(__file__).with_name("verify-x1252-xapk.py"))
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


def make_module(arm64=False):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as z:
        z.writestr("AndroidManifest.xml", "not a real manifest; the CLI is mocked")
        if arm64:
            z.writestr("lib/arm64-v8a/libfixture.so", "not executable; fixture entry only")
    return buffer.getvalue()


class XapkInput(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(dir=Path(__file__).resolve().parent)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        fixture_repo = self.root / "fixture-repo"
        fixture_repo.mkdir()
        p_repo = patch.object(gate, "REPO", fixture_repo)
        p_repo.start()
        self.addCleanup(p_repo.stop)
        self.xapk = self.root / "example-unmodified.xapk"
        self.dest = self.root / "verified"
        self.base = make_module()
        self.make_archive()
        p_hash = patch.object(gate, "PUBLISHED_SHA256", gate.sha256(self.xapk))
        p_hash.start()
        self.addCleanup(p_hash.stop)
        self.calls = []
        self.signer = gate.CERT_SHA
        self.split = gate.ARM64_SPLIT
        self.code = gate.CODE
        self.pkg = gate.PACKAGE
        self.version = gate.VERSION
        self.skip_scanner_ack = False
        self.args = argparse.Namespace(
            xapk=self.xapk, output=self.dest, published_filename=self.xapk.name,
            aapt2="aapt2", apksigner="apksigner", clamscan="clamscan",
        )
        p = patch.object(gate, "command", side_effect=self.fake_command)
        self.commands = p.start()
        self.addCleanup(p.stop)

    def make_archive(self, arm64=True, nested=False, duplicate_split=False):
        with zipfile.ZipFile(self.xapk, "w") as z:
            # Base uses the package-name convention, not base.apk.
            z.writestr("com.twitter.android.apk", self.base)
            split_path = "config.arm64_v8a.apk"
            z.writestr(("splits/" if nested else "") + split_path, make_module(arm64))
            if duplicate_split:
                z.writestr("different-filename.apk", make_module(True))
            z.writestr("manifest.json", '{"package_name":"untrusted metadata, not an identity proof"}')

    def fake_command(self, app, *args):
        self.calls.append((app, *args))
        if app == "clamscan":
            if args == ("--version",):
                return "ClamAV fixtures-only"
            paths = [arg for arg in args if isinstance(arg, Path)]
            if self.skip_scanner_ack:
                paths = paths[:-1]
            return "\n".join(f"{path}: OK" for path in paths)
        if app == "apksigner":
            return ("Verified using v2 scheme (APK Signature Scheme v2): true\n"
                    f"Signer #1 certificate SHA-256 digest: {self.signer}\n")
        if app == "aapt2":
            split = "" if args[-1].name == "module000.apk" else f" split='{self.split}'"
            return f"package: name='{self.pkg}' versionCode='{self.code}' versionName='{self.version}'{split}\n"
        raise AssertionError(f"Unexpected executable {app}")

    def test_valid_original_preserved_and_all_parts_checked(self):
        receipt = gate.verify(self.args)
        self.assertEqual(json.loads((self.dest / "input-xapk.json").read_text()), receipt)
        self.assertEqual((self.dest / "original" / self.xapk.name).read_bytes(), self.xapk.read_bytes())
        self.assertEqual((self.dest / "base.apk").read_bytes(), self.base)
        self.assertEqual(receipt["apkCount"], 2)
        self.assertEqual(receipt["avCount"], 3)
        self.assertEqual(receipt["arm64SplitId"], "config.arm64_v8a")
        self.assertEqual([c[0] for c in self.calls].count("apksigner"), 2)
        self.assertEqual([c[0] for c in self.calls].count("aapt2"), 2)
        self.assertEqual([c[0] for c in self.calls].count("clamscan"), 2)

    def test_missing_original_filename_stops_at_cli(self):
        with redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as cm:
            gate.main([str(self.xapk), str(self.dest)])
        self.assertEqual(cm.exception.code, 2)
        self.commands.assert_not_called()

    def test_wrong_hash_and_renamed_file_never_reach_tools(self):
        self.args.published_filename = "different-name.xapk"
        with self.assertRaisesRegex(ValueError, "filename differs"):
            gate.verify(self.args)
        self.args.published_filename = self.xapk.name
        gate.PUBLISHED_SHA256 = "a" * 64
        with self.assertRaisesRegex(ValueError, "published checksum"):
            gate.verify(self.args)
        self.commands.assert_not_called()
        self.assertFalse(self.dest.exists())

    def test_absent_published_checksum_blocks_without_tools(self):
        gate.PUBLISHED_SHA256 = ""
        with self.assertRaisesRegex(ValueError, "published SHA-256 not configured"):
            gate.verify(self.args)
        self.commands.assert_not_called()

    def test_mismatched_product_or_code_or_version_rejected(self):
        for field, wrong, expected in (("pkg", "com.example.other", "package or versionCode"),
                                        ("code", "312520000", "package or versionCode"),
                                        ("version", "12.51.0-prod.01", "versionName")):
            with self.subTest(field=field):
                original = getattr(self, field)
                setattr(self, field, wrong)
                with self.assertRaisesRegex(ValueError, expected):
                    gate.verify(self.args)
                setattr(self, field, original)
        self.assertFalse(self.dest.exists())

    def test_foreign_signer_rejected(self):
        self.signer = "a" * 64
        with self.assertRaisesRegex(ValueError, "single X signing certificate"):
            gate.verify(self.args)
        self.assertFalse(self.dest.exists())

    def test_arm64_split_and_its_libraries_are_both_required(self):
        self.split = "config.en"
        with self.assertRaisesRegex(ValueError, "arm64-v8a split"):
            gate.verify(self.args)
        self.split = gate.ARM64_SPLIT
        self.make_archive(arm64=False)
        gate.PUBLISHED_SHA256 = gate.sha256(self.xapk)
        with self.assertRaisesRegex(ValueError, "arm64-v8a split"):
            gate.verify(self.args)
        self.assertFalse(self.dest.exists())

    def test_nested_apk_and_duplicate_split_do_not_pass(self):
        self.make_archive(nested=True)
        gate.PUBLISHED_SHA256 = gate.sha256(self.xapk)
        with self.assertRaisesRegex(ValueError, "top-level files"):
            gate.verify(self.args)
        self.commands.assert_not_called()
        self.make_archive(duplicate_split=True)
        gate.PUBLISHED_SHA256 = gate.sha256(self.xapk)
        with self.assertRaisesRegex(ValueError, "duplicate APK split"):
            gate.verify(self.args)
        self.assertFalse(self.dest.exists())

    def test_verified_output_cannot_be_written_inside_repo(self):
        self.args.output = gate.REPO / "unsafe-output"
        with self.assertRaisesRegex(ValueError, "outside the repo"):
            gate.verify(self.args)
        self.commands.assert_not_called()
        self.assertFalse(self.args.output.exists())

    def test_scanner_must_acknowledge_every_file(self):
        self.skip_scanner_ack = True
        with self.assertRaisesRegex(ValueError, "did not clear every input"):
            gate.verify(self.args)
        self.assertNotIn("apksigner", [c[0] for c in self.calls])
        self.assertFalse(self.dest.exists())


if __name__ == "__main__":
    unittest.main()
