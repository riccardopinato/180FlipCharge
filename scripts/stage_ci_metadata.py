#!/usr/bin/env python3
"""Stage narrowly scoped public CI metadata, never APK/AAB bytes."""
import argparse
import json
import os
import re
import stat
from pathlib import Path

COMMON = ("SHA256SUMS.txt", "APK_PERMISSIONS.txt",
          "GRADLE_RELEASE_RUNTIME.txt", "PROVENANCE.txt")
MERGER = ("MANIFEST_MERGER_RELEASE.txt", "MANIFEST_MERGER_MISSING.txt")
MAX_METADATA = 2 * 1024 * 1024


def require(condition, message):
    if not condition:
        raise ValueError(message)


def directory(path):
    require(stat.S_ISDIR(path.lstat().st_mode), "Metadata directory must be real")


def read_text(path, max_bytes=MAX_METADATA):
    # lstat and O_NOFOLLOW reject symbolic links; O_NONBLOCK also avoids
    # waiting on a nonregular file if the source changes between checks.
    before = path.lstat()
    require(stat.S_ISREG(before.st_mode) and before.st_nlink == 1,
            "Metadata input must be a regular, nonlinked file")
    require(0 < before.st_size <= max_bytes, "Metadata size out of bounds")
    fd = os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK)
    with os.fdopen(fd, "rb") as stream:
        opened = os.fstat(stream.fileno())
        require(stat.S_ISREG(opened.st_mode) and opened.st_nlink == 1 and
                (opened.st_dev, opened.st_ino) == (before.st_dev, before.st_ino),
                "Metadata file changed before open")
        data = stream.read(max_bytes + 1)
        after = os.fstat(stream.fileno())
    require(len(data) == before.st_size == after.st_size and
            before.st_mtime_ns == after.st_mtime_ns,
            "Metadata file changed during read")
    require(b"\x00" not in data, "Metadata contains NUL")
    return data, data.decode("utf-8", errors="strict")


def present(path):
    try:
        path.lstat()
        return True
    except FileNotFoundError:
        return False


def stage(source, dex, output, expected_sha):
    require(re.fullmatch(r"[0-9a-f]{40}", expected_sha) is not None,
            "Invalid source SHA")
    directory(source)
    directory(dex.parent)
    directory(output.parent)
    merger = [name for name in MERGER if present(source / name)]
    require(len(merger) == 1, "Exactly one merger result required")
    files = {}
    provenance = ""
    for name in (*COMMON, *merger):
        data, text = read_text(source / name)
        files[name] = data
        if name == "PROVENANCE.txt":
            provenance = text
    expected_status = "CAPTURED" if merger[0] == MERGER[0] else "NOT_VERIFIED"
    require([line for line in provenance.splitlines() if line.startswith("merger_report=")] ==
            ["merger_report=" + expected_status], "Merger metadata status mismatch")
    dex_bytes, dex_text = read_text(dex)
    report = json.loads(dex_text)
    require(isinstance(report, dict) and
            report.get("source_sha") == expected_sha and
            report.get("authority") == "SOURCE_ONLY_ESTIMATE_NOT_PLAY_VERIFIED" and
            report.get("compliance_status") == "NOT_VERIFIED" and
            report.get("artifact_scope") == "INTERNAL_UNSIGNED_QA_APK" and
            report.get("store_ready") is False and
            isinstance(report.get("artifact_sha256"), str) and
            re.fullmatch(r"[0-9a-f]{64}", report["artifact_sha256"]) is not None,
            "DEX metadata receipt mismatch")
    files["dex-report.json"] = dex_bytes
    # Validate everything before creating an exclusive, fresh destination.
    # No directory-wide upload: the workflow uses the explicit member paths.
    output.mkdir(mode=0o700)
    for name, data in files.items():
        with (output / name).open("xb") as stream:
            stream.write(data)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--dex", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-sha", required=True)
    args = parser.parse_args()
    try:
        stage(args.source, args.dex, args.output, args.expected_sha)
    except (OSError, ValueError, UnicodeError) as exc:
        # Never echo metadata contents or paths from untrusted input.
        raise SystemExit("CI metadata staging failed: " + type(exc).__name__)
    print("CI_METADATA_ONLY_STAGE_PASS")


if __name__ == "__main__":
    main()
