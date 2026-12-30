#!/usr/bin/env python3
"""Capture actual Rotate Android UI on a disposable standard-runner emulator."""
import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
import zlib

PACKAGE = "com.flipcharge.app"
DEVICE_SIZE = (1080, 1920)
SCREENSHOTS = {
    "01-home-permission.png": ("home", "overlay_not_granted", ".MainActivity",
        ("Rotate 180°", "CURRENT ORIENTATION", "PERMISSION", "Open settings")),
    "02-home-ready.png": ("home", "permissions_granted_controls_off", ".MainActivity",
        ("Rotate 180°", "CURRENT ORIENTATION", "INACTIVE", "Open settings")),
    "03-settings.png": ("settings", "language_and_preferences", ".SettingsActivity",
        ("Settings", "Language", "English")),
}
REMOTE_WINDOW_XML = "/sdcard/rotate-visual-window.xml"
MAX_TOTAL_BYTES = 12 * 1024 * 1024
PNG_MAGIC = b"\x89PNG\r\n\x1a\n"


def run(*args, timeout=30):
    return subprocess.run(args, check=True, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE, timeout=timeout).stdout


def adb(*args, timeout=30):
    return run("adb", *args, timeout=timeout)


def shell(*args, timeout=30):
    return adb("shell", *args, timeout=timeout).decode("utf-8", "replace").strip()


def eligible_bounds(node, size=DEVICE_SIZE):
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if node.get("package") != PACKAGE or not match:
        return None
    left, top, right, bottom = map(int, match.groups())
    if not (0 <= left < right <= size[0] and 0 <= top < bottom <= size[1]):
        return None
    return (left, top, right, bottom)


def matching_nodes(root, label):
    result = []
    for node in root.iter("node"):
        bounds = eligible_bounds(node)
        if bounds and label in (node.get("text"), node.get("content-desc")):
            result.append(bounds)
    return result


def tap_center(root, label):
    matches = matching_nodes(root, label)
    if len(matches) != 1:
        raise ValueError(f"Expected one app accessibility node for {label!r}, found {len(matches)}")
    x1, y1, x2, y2 = matches[0]
    return (x1 + x2) // 2, (y1 + y2) // 2


def normal_component(value):
    package, component = value.split("/", 1)
    if component.startswith("."):
        component = package + component
    return f"{package}/{component}"


def foreground_component(dump, preferred, fallback=None):
    """Use only the actual top-resumed/focused marker, never history records."""
    lines = dump.splitlines()

    def selected(marker):
        return [line for line in lines if re.search(
            rf"^\s*{marker}\s*[:=]", line, re.I)]

    matches = selected(preferred)
    if not matches and fallback:
        matches = selected(fallback)
    components = []
    for line in matches:
        component = re.search(
            r"\bu\d+\s+([A-Za-z0-9_.]+/[A-Za-z0-9_.$]+)(?=\s|})", line)
        if not component:
            return None
        components.append(normal_component(component.group(1)))
    return components[0] if components and len(set(components)) == 1 else None


def require_foreground(activity):
    expected = normal_component(f"{PACKAGE}/{activity}")
    resumed = foreground_component(
        shell("dumpsys", "activity", "activities"),
        r"(?:m)?topResumedActivity", r"mResumedActivity")
    focused = foreground_component(
        # Android stores mCurrentFocus on DisplayContent, not its window list.
        shell("dumpsys", "window", "displays"), r"mCurrentFocus")
    if resumed != expected or focused != expected:
        # Only known booleans in public CI; never dump screen or package data.
        raise RuntimeError(f"Foreground guard {activity}: resumed_match={resumed == expected}, "
                           f"focused_match={focused == expected}, "
                           f"resumed_marker={resumed is not None}, focus_marker={focused is not None}")


def fresh_visible(labels, activity):
    require_foreground(activity)
    # Delete the previous dump before each attempt. A failed uiautomator
    # invocation cannot return a stale XML from an earlier screen.
    shell("rm", "-f", REMOTE_WINDOW_XML)
    shell("uiautomator", "dump", REMOTE_WINDOW_XML, timeout=15)
    raw = adb("exec-out", "cat", REMOTE_WINDOW_XML, timeout=10)
    root = ET.fromstring(raw)
    missing = tuple(label for label in labels if not matching_nodes(root, label))
    if root.tag != "hierarchy" or missing:
        # Only known contract labels, not arbitrary XML or UI text.
        raise RuntimeError(f"Accessibility guard: hierarchy={root.tag == 'hierarchy'}, missing={missing!r}")
    require_foreground(activity)
    return root


def wait_visible(labels, activity):
    deadline = time.monotonic() + 90
    last_failure = "no attempt"
    while time.monotonic() < deadline:
        try:
            # XML remains in host memory only; never uploaded or logged.
            return fresh_visible(labels, activity)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError) as error:
            last_failure = type(error).__name__
        except RuntimeError as error:
            last_failure = str(error)
        time.sleep(1)
    raise RuntimeError(f"Native app Activity and labels not confirmed: {activity}; last guard: {last_failure}")


def png_info(data, size=DEVICE_SIZE):
    if not data.startswith(PNG_MAGIC):
        raise ValueError("Not a native PNG")
    pos = 8
    dimensions = None
    saw_data = False
    saw_end = False
    while pos < len(data):
        if pos + 12 > len(data):
            raise ValueError("Truncated PNG chunk")
        length, kind = struct.unpack_from(">I4s", data, pos)
        end = pos + 12 + length
        if end > len(data):
            raise ValueError("Truncated PNG contents")
        payload = data[pos + 8:pos + 8 + length]
        crc, = struct.unpack_from(">I", data, pos + 8 + length)
        if zlib.crc32(kind + payload) & 0xFFFFFFFF != crc:
            raise ValueError("PNG CRC mismatch")
        if kind == b"IHDR":
            if pos != 8 or length != 13:
                raise ValueError("Invalid PNG header")
            dimensions = struct.unpack_from(">II", payload)
        elif kind == b"IDAT":
            saw_data = saw_data or bool(payload)
        elif kind == b"IEND":
            if length or end != len(data):
                raise ValueError("Invalid PNG ending")
            saw_end = True
            break
        pos = end
    if dimensions != size or not saw_data or not saw_end:
        raise ValueError("Unexpected screenshot dimensions or incomplete PNG")
    return {"width": dimensions[0], "height": dimensions[1],
            "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}


def capture(path, labels, activity):
    wait_visible(labels, activity)
    require_foreground(activity)
    # Capture original emulator pixels; no compositing, fake overlays, or crops.
    data = adb("exec-out", "screencap", "-p")
    require_foreground(activity)
    info = png_info(data)
    if not 1024 <= len(data) <= MAX_TOTAL_BYTES:
        raise ValueError("Unexpected screenshot size")
    # Fail on a changed surface rather than waiting for the old page to
    # reappear. This second dump must also be freshly produced.
    fresh_visible(labels, activity)
    path.write_bytes(data)
    return info


def signer_fingerprint(output):
    fingerprints = re.findall(r"^Signer #\d+ certificate SHA-256 digest:\s*([0-9A-Fa-f]{64})\s*$",
                              output, re.M)
    if len(fingerprints) != 1:
        raise RuntimeError("Expected exactly one verified APK certificate")
    return fingerprints[0].lower()


def debug_store_from_report(report):
    blocks = re.split(r"(?m)^\s*Variant:\s*", report)
    debug_blocks = [block for block in blocks[1:] if block.splitlines() and block.splitlines()[0].strip() == "debug"]
    if len(debug_blocks) != 1:
        raise RuntimeError("AGP report does not identify exactly one debug variant")
    debug = debug_blocks[0]

    def field(name):
        values = re.findall(rf"(?m)^\s*{re.escape(name)}:\s*([^\r\n]+)$", debug)
        if len(values) != 1:
            raise RuntimeError(f"AGP debug report has missing/ambiguous {name}")
        return values[0].strip()

    if field("Config").lower() != "debug":
        raise RuntimeError("AGP build is not using the debug signing config")
    store = Path(field("Store"))
    alias = field("Alias")
    fingerprint = field("SHA-256").replace(":", "").lower()
    if not store.is_absolute() or store.name != "debug.keystore" or alias.lower() != "androiddebugkey":
        raise RuntimeError("AGP debug store/alias does not match the default debug identity")
    if not re.fullmatch(r"[a-f0-9]{64}", fingerprint):
        raise RuntimeError("AGP debug certificate fingerprint malformed")
    return store, alias, fingerprint


def verify_debug_build():
    source = run("git", "rev-parse", "HEAD").decode().strip()
    if source != os.environ["EXPECTED_SOURCE"]:
        raise RuntimeError("Source changed before debug receipt")
    apk = Path(os.environ["ROTATE_APK_PATH"])
    report = Path(os.environ["ROTATE_SIGNING_REPORT"])
    if not apk.is_file() or apk.suffix != ".apk" or not report.is_file():
        raise RuntimeError("Missing APK or AGP signing report")
    store, alias, reported_fingerprint = debug_store_from_report(report.read_text(encoding="utf-8"))
    if not store.is_file():
        raise RuntimeError("AGP-reported disposable debug keystore unavailable during build")
    apksigner = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0/apksigner"
    signer = signer_fingerprint(run(str(apksigner), "verify", "--print-certs", str(apk)).decode())
    debug_certificate = run("keytool", "-exportcert", "-keystore", str(store),
                            "-alias", alias, "-storepass", "android")
    if hashlib.sha256(debug_certificate).hexdigest() != signer or reported_fingerprint != signer:
        raise RuntimeError("Exact APK signer, AGP report and disposable debug certificate do not agree")
    receipt = {"source_sha": source, "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
               "variant": "debug", "debug_certificate_sha256": signer}
    # This file contains only digests, no path, password, key or certificate.
    # It remains on the same runner, not in the screenshot artifact.
    Path(os.environ["ROTATE_DEBUG_RECEIPT"]).write_text(json.dumps(receipt), encoding="utf-8")
    print("PASS: exact debug APK signer matches AGP debug report and disposable debug certificate")


def installed_version(output):
    codes = set(re.findall(r"^\s*versionCode=(\d+)\b", output, re.M))
    names = set(re.findall(r"^\s*versionName=([^\r\n]+)", output, re.M))
    if len(codes) != 1 or len(names) != 1:
        raise RuntimeError("Installed package version not unambiguous")
    return next(iter(codes)), next(iter(names)).strip()


def self_test():
    assert signer_fingerprint("Signer #1 certificate SHA-256 digest: " + "a" * 64) == "a" * 64
    report = "Variant: debug\nConfig: debug\nStore: /tmp/fixture/debug.keystore\nAlias: AndroidDebugKey\nSHA-256: " + ":".join(["AA"] * 32) + "\n----------\nVariant: release\nConfig: null\nStore: null\n"
    store, alias, fingerprint = debug_store_from_report(report)
    assert store == Path("/tmp/fixture/debug.keystore") and alias == "AndroidDebugKey" and fingerprint == "a" * 64
    for bad in (report.replace("Config: debug", "Config: release"), report.replace("debug.keystore", "production.keystore"), report + report):
        try:
            debug_store_from_report(bad)
        except RuntimeError:
            pass
        else:
            raise AssertionError("Unexpected signing report incorrectly accepted")
    assert installed_version("    versionCode=14 minSdk=26 targetSdk=36\n    versionName=0.8.4") == ("14", "0.8.4")
    xml = ET.fromstring(
        '<hierarchy><node package="com.flipcharge.app" text="Settings" bounds="[10,20][50,80]"/>'
        '<node package="android" text="Settings" bounds="[0,0][100,100]"/>'
        '<node package="com.flipcharge.app" text="Ghost" bounds="[0,0][0,0]"/>'
        '<node package="com.flipcharge.app" content-desc="Open settings" bounds="[20,40][60,80]"/>'
        '</hierarchy>')
    assert matching_nodes(xml, "Settings") == [(10, 20, 50, 80)]
    assert not matching_nodes(xml, "Ghost")
    assert tap_center(xml, "Open settings") == (40, 60)
    main = "com.flipcharge.app/com.flipcharge.app.MainActivity"
    resumed = "topResumedActivity=ActivityRecord{abc u0 com.flipcharge.app/.MainActivity t7}"
    stale = "mResumedActivity: ActivityRecord{def u0 com.flipcharge.app/.SettingsActivity t8}"
    focus = "mCurrentFocus=Window{abc u0 com.flipcharge.app/com.flipcharge.app.MainActivity}"
    assert foreground_component(resumed + "\n" + stale, r"(?:m)?topResumedActivity", r"mResumedActivity") == main
    assert foreground_component(focus, r"mCurrentFocus") == main
    assert foreground_component("topResumedActivity=null\n" + stale, r"(?:m)?topResumedActivity", r"mResumedActivity") is None
    assert foreground_component(resumed + "\n" + resumed.replace("MainActivity", "SettingsActivity"),
                                r"(?:m)?topResumedActivity") is None
    assert foreground_component("history: " + resumed, r"(?:m)?topResumedActivity") is None
    # Android 15 per-display focus is emitted in the displays dump; the
    # ordinary window-list dump can omit it entirely. Retain strict exact
    # component and no-history behavior.
    display_dump = "WINDOW MANAGER DISPLAY CONTENTS (dumpsys window displays)\n  Display: mDisplayId=0\n    " + focus
    assert foreground_component(display_dump, r"mCurrentFocus") == main
    assert foreground_component("WINDOW MANAGER WINDOWS (dumpsys window windows)\n  Window #0: " + focus, r"mCurrentFocus") is None
    assert foreground_component(display_dump + "\n  mCurrentFocus=null", r"mCurrentFocus") is None

    def chunk(kind, payload):
        return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF)

    # Internal validator fixture only; not a screenshot or uploaded artifact.
    fixture = PNG_MAGIC + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0))
    fixture += chunk(b"IDAT", zlib.compress(b"\x00\x01\x02\x03")) + chunk(b"IEND", b"")
    assert png_info(fixture, (1, 1))["width"] == 1
    for bad in (fixture[:-1], fixture[:-5] + b"oops!"):
        try:
            png_info(bad, (1, 1))
        except ValueError:
            pass
        else:
            raise AssertionError("Corrupt PNG incorrectly accepted")
    print("PASS: synthetic accessibility bounds and strict PNG validator")


def main():
    source = run("git", "rev-parse", "HEAD").decode().strip()
    if source != os.environ["EXPECTED_SOURCE"]:
        raise RuntimeError("Source changed before capture")
    apk = Path(os.environ["ROTATE_APK_PATH"])
    output = Path(os.environ["ROTATE_PNG_OUTPUT"])
    output.mkdir(parents=False, exist_ok=False)
    if not apk.is_file() or apk.suffix != ".apk":
        raise RuntimeError("Missing ephemeral debug APK")
    apk_hash = hashlib.sha256(apk.read_bytes()).hexdigest()
    aapt = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0/aapt2"
    badging = run(str(aapt), "dump", "badging", str(apk)).decode()
    match = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
    if not match or match.group(1) != PACKAGE:
        raise RuntimeError("Unexpected APK package identity")
    # Re-verify the actual APK after the emulator action starts. Its signer
    # and hash must match the preceding exact-source AGP/debug-key receipt;
    # do not guess a keystore location from the emulator's environment.
    apksigner = aapt.with_name("apksigner")
    signer = signer_fingerprint(run(str(apksigner), "verify", "--print-certs", str(apk)).decode())
    receipt = json.loads(Path(os.environ["ROTATE_DEBUG_RECEIPT"]).read_text(encoding="utf-8"))
    if receipt != {"source_sha": source, "apk_sha256": apk_hash,
                   "variant": "debug", "debug_certificate_sha256": signer}:
        raise RuntimeError("APK changed after its exact-source debug signing verification")

    # This job only operates on an isolated freshly booted emulator. Never
    # capture or clear a preexisting app, a connected physical phone or account.
    if not adb("get-serialno").decode().strip().startswith("emulator-"):
        raise RuntimeError("Not a disposable emulator")
    if shell("getprop", "ro.build.version.sdk") != "35":
        raise RuntimeError("Unexpected Android API")
    existing = subprocess.run(("adb", "shell", "pm", "path", PACKAGE),
                              stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=20)
    if b"package:" in existing.stdout:
        raise RuntimeError("Rotate already installed; refusing nonfresh profile")

    shell("wm", "size", "1080x1920")
    shell("wm", "density", "360")
    shell("settings", "put", "system", "font_scale", "1.0")
    shell("cmd", "uimode", "night", "yes")
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    adb("install", "-t", str(apk), timeout=120)
    version_code, version_name = installed_version(shell("dumpsys", "package", PACKAGE))
    if (version_code, version_name) != (match.group(2), match.group(3)):
        raise RuntimeError("Installed version does not match exact APK")
    shell("cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "en")
    if "en" not in shell("cmd", "locale", "get-app-locales", PACKAGE, "--user", "0"):
        raise RuntimeError("English locale not confirmed")

    shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    records = []
    for name in ("01-home-permission.png",):
        screen_id, state, activity, labels = SCREENSHOTS[name]
        records.append({"file": name, "screen_id": screen_id, "state": state,
                        "foreground_activity": activity, "asserted_ui_labels": labels,
                        **capture(output / name, labels, activity)})

    # Explicit, genuine permission fixture only in this throwaway emulator:
    # default rotation toggles remain off; do not simulate physical orientation.
    shell("cmd", "appops", "set", PACKAGE, "SYSTEM_ALERT_WINDOW", "allow")
    if "allow" not in shell("cmd", "appops", "get", PACKAGE, "SYSTEM_ALERT_WINDOW"):
        raise RuntimeError("Overlay fixture not confirmed")
    shell("pm", "grant", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    shell("am", "force-stop", PACKAGE)
    shell("am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    name = "02-home-ready.png"
    screen_id, state, activity, labels = SCREENSHOTS[name]
    records.append({"file": name, "screen_id": screen_id, "state": state,
                    "foreground_activity": activity, "asserted_ui_labels": labels,
                    **capture(output / name, labels, activity)})

    # SettingsActivity is deliberately nonexported: open via the actual
    # MainScreen accessibility-labelled icon, not am start of private Activity.
    x, y = tap_center(wait_visible(labels, ".MainActivity"), "Open settings")
    shell("input", "tap", str(x), str(y))
    name = "03-settings.png"
    screen_id, state, activity, labels = SCREENSHOTS[name]
    records.append({"file": name, "screen_id": screen_id, "state": state,
                    "foreground_activity": activity, "asserted_ui_labels": labels,
                    **capture(output / name, labels, activity)})

    if len({record["sha256"] for record in records}) != len(SCREENSHOTS):
        raise RuntimeError("Duplicate screenshot pixels")
    manifest = {
        "app": "Rotate 180°", "target_repo": os.environ["GITHUB_REPOSITORY"],
        "source_sha": source, "source_branch_or_pr": os.environ["GITHUB_REF"],
        "workflow_sha": os.environ["GITHUB_WORKFLOW_SHA"],
        "event_sha": os.environ["GITHUB_SHA"], "run_id": os.environ["GITHUB_RUN_ID"],
        "run_attempt": os.environ["GITHUB_RUN_ATTEMPT"],
        "test_run_url": f'{os.environ["GITHUB_SERVER_URL"]}/{os.environ["GITHUB_REPOSITORY"]}/actions/runs/{os.environ["GITHUB_RUN_ID"]}',
        "approved_design_ref": "current exact-source dark-first native V2 UI; capture only",
        "platform": "Android native", "device_or_viewport": "pixel_7_pro emulator, API35, x86_64, 1080x1920, density360",
        "android_build_fingerprint": shell("getprop", "ro.build.fingerprint"),
        "locale": "en", "font_scale": shell("settings", "get", "system", "font_scale"),
        "theme": "source-defined dark-first", "package": PACKAGE,
        "version_code": match.group(2), "version_name": match.group(3),
        "apk_sha256": apk_hash, "apk_variant": "ephemeral_debug_not_distributed",
        "debug_certificate_sha256": signer, "installed_version_code": version_code,
        "installed_version_name": version_name,
        "status": "CAPTURED", "screenshots": records,
        "reviewer_decision": "NOT_VERIFIED", "visual_findings": "NOT_VERIFIED",
        "technical_findings": "native screen identity and PNG integrity only",
        "runtime_gate": "screenshot-only; rotation/service/physical not certified",
        "physical_gate": "NOT_VERIFIED", "store_ready": False,
        "notes": "Synthetic empty profile. No account, personal files or production credentials. Overlay/notification permissions set only for second home fixture. No APK/AAB, XML or logcat uploaded. Fresh screenshots are not automatic aesthetic acceptance."
    }
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    expected = set(SCREENSHOTS) | {"manifest.json"}
    if {p.name for p in output.iterdir() if p.is_file()} != expected or any(not p.is_file() for p in output.iterdir()):
        raise RuntimeError("Unexpected artifact contents")
    if sum(p.stat().st_size for p in output.iterdir()) > MAX_TOTAL_BYTES:
        raise RuntimeError("Screenshot artifact exceeds 12 MiB budget")
    print("CAPTURED: three genuine emulator PNGs and bounded provenance only")


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        self_test()
    elif sys.argv[1:] == ["--verify-debug-build"]:
        verify_debug_build()
    elif not sys.argv[1:]:
        main()
    else:
        raise SystemExit("usage: capture-rotate-screenshots.py [--self-test|--verify-debug-build]")
