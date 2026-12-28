import json
import os
import tempfile
import unittest
from pathlib import Path

from stage_ci_metadata import COMMON, MERGER, MAX_METADATA, stage

SHA = "a" * 40


class MetadataStagingTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.source = self.root / "unsigned"
        self.source.mkdir()
        self.dex = self.root / "dex-report.json"
        self.output = self.root / "metadata"
        for name in (*COMMON, MERGER[0]):
            (self.source / name).write_text("synthetic metadata\n", encoding="utf-8")
        (self.source / "PROVENANCE.txt").write_text("merger_report=CAPTURED\n", encoding="utf-8")
        self.dex.write_text(json.dumps({
            "source_sha": SHA,
            "authority": "SOURCE_ONLY_ESTIMATE_NOT_PLAY_VERIFIED",
            "compliance_status": "NOT_VERIFIED",
            "artifact_scope": "INTERNAL_UNSIGNED_QA_APK",
            "store_ready": False,
            "artifact_sha256": "b" * 64,
        }), encoding="utf-8")
        (self.source / "Rotate180-release-UNSIGNED.apk").write_bytes(b"APK\x00")
        (self.source / "Rotate180-release-UNSIGNED.aab").write_bytes(b"AAB\x00")

    def run_stage(self):
        stage(self.source, self.dex, self.output, SHA)

    def rejected(self):
        with self.assertRaises((ValueError, OSError, UnicodeError)):
            self.run_stage()
        self.assertFalse(self.output.exists())

    def test_exact_members_and_fresh_output(self):
        self.run_stage()
        self.assertEqual({p.name for p in self.output.iterdir()},
                         {*COMMON, MERGER[0], "dex-report.json"})
        with self.assertRaises(FileExistsError):
            self.run_stage()

    def test_preexisting_output_symlink_rejected(self):
        before = {p.name for p in self.source.iterdir()}
        self.output.symlink_to(self.source, target_is_directory=True)
        with self.assertRaises(FileExistsError):
            self.run_stage()
        self.assertEqual({p.name for p in self.source.iterdir()}, before)

    def test_missing_merger_receipt_is_valid_alternative(self):
        (self.source / MERGER[0]).unlink()
        (self.source / MERGER[1]).write_text("NOT_VERIFIED\n", encoding="utf-8")
        (self.source / "PROVENANCE.txt").write_text("merger_report=NOT_VERIFIED\n", encoding="utf-8")
        self.run_stage()
        self.assertEqual({p.name for p in self.output.iterdir()},
                         {*COMMON, MERGER[1], "dex-report.json"})

    def test_both_merger_receipts_rejected(self):
        (self.source / MERGER[1]).write_text("NOT_VERIFIED\n", encoding="utf-8")
        self.rejected()

    def test_inconsistent_merger_provenance_rejected(self):
        (self.source / "PROVENANCE.txt").write_text("merger_report=NOT_VERIFIED\n", encoding="utf-8")
        self.rejected()

    def test_no_merger_receipt_rejected(self):
        (self.source / MERGER[0]).unlink()
        self.rejected()

    def test_symlink_disguise_rejected(self):
        path = self.source / COMMON[0]
        path.unlink()
        path.symlink_to(self.source / "Rotate180-release-UNSIGNED.apk")
        self.rejected()

    def test_hardlink_disguise_rejected(self):
        path = self.source / COMMON[0]
        path.unlink()
        os.link(self.source / "Rotate180-release-UNSIGNED.apk", path)
        self.rejected()

    def test_nonregular_directory_rejected(self):
        path = self.source / COMMON[0]
        path.unlink()
        path.mkdir()
        self.rejected()

    def test_fifo_rejected_without_opening(self):
        path = self.source / COMMON[0]
        path.unlink()
        os.mkfifo(path)
        self.rejected()

    def test_nul_and_invalid_utf8_disguise_rejected(self):
        path = self.source / COMMON[0]
        for data in (b"text\x00binary", b"text\xff"):
            path.write_bytes(data)
            self.rejected()

    def test_oversize_and_empty_rejected(self):
        path = self.source / COMMON[0]
        for data in (b"x" * (MAX_METADATA + 1), b""):
            path.write_bytes(data)
            self.rejected()

    def test_malformed_and_wrong_source_dex_rejected(self):
        old = json.loads(self.dex.read_text())
        self.dex.write_text("not JSON")
        self.rejected()
        old["source_sha"] = "c" * 40
        self.dex.write_text(json.dumps(old))
        self.rejected()

    def test_dex_symlink_rejected(self):
        self.dex.unlink()
        self.dex.symlink_to(self.source / COMMON[0])
        self.rejected()


if __name__ == "__main__":
    unittest.main()
