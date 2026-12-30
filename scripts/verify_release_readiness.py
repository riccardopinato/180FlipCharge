#!/usr/bin/env python3
"""Static release claim guard. No external packages, credentials or web calls."""
import json
import re
import sys
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
failures = []
def require(check, message):
    if not check:
        failures.append(message)

gradle = (ROOT / "app/build.gradle.kts").read_text()
readme = (ROOT / "README.md").read_text()
settings = (ROOT / "app/src/main/java/com/flipcharge/app/SettingsActivity.kt").read_text()
settings_ui = (ROOT / "app/src/main/java/com/flipcharge/app/SettingsScreen.kt").read_text()
privacy_activity = (ROOT / "app/src/main/java/com/flipcharge/app/PrivacyPolicyActivity.kt").read_text()
manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text()
signed = (ROOT / ".github/workflows/build-signed-release.yml").read_text()
engine = (ROOT / "app/src/main/java/com/flipcharge/app/RotationOrientationEngine.kt").read_text()
policy = (ROOT / "docs/privacy/index.html").read_text()
release_kit = json.loads((ROOT / "release-kit/manifest.json").read_text())

require('applicationId = "com.flipcharge.app"' in gradle, "Package changed")
# Local manual language changes must not depend on downloading a Play language split.
# Kotlin permits nested block comments; a commented-out bundle block is not evidence.
gradle_active = gradle
while True:
    without_block_comments = re.sub(r"/\*(?:(?!/\*|\*/)[\s\S])*\*/", "", gradle_active)
    if without_block_comments == gradle_active:
        break
    gradle_active = without_block_comments
gradle_active = re.sub(r"//[^\n]*", "", gradle_active)
require("/*" not in gradle_active and re.search(r"(?m)^\s*bundle\s*\{\s*language\s*\{\s*enableSplit\s*=\s*false\s*\}\s*\}", gradle_active) is not None, "Language splits must be disabled for the offline in-app picker")
require("versionCode = 15" in gradle and 'versionName = "0.8.4"' in gradle, "Version mismatch")
require("0.8.4" in readme and "versionCode 15" in readme, "README stale version")
require("Rotate-180-v0.8.4-internal.apk" in signed and "Rotate-180-v0.8.4-internal.aab" in signed, "Release artifact labels stale")
require('jarsigner -verify "$AAB"' in signed and 'keytool -printcert -jarfile "$AAB"' in signed, "Independent AAB signature check missing")
require('if [ "$AAB_CERT" != "$EXPECTED" ]' in signed and 'aab_certificate_sha256=' in signed, "AAB signer evidence missing")
require(not re.search(r'(?m)^\s{2}push\s*:', signed) and 'workflow_dispatch:' in signed, 'Signed lane must be manual only')
require('actions/upload-artifact' not in signed and 'gh release create' not in signed, 'Public signed distribution forbidden')
require('github.ref_protected' in signed and 'github.workflow_sha == github.sha' in signed and 'inputs.expected_source_sha == github.sha' in signed, 'Exact protected reviewed source gate missing')
require('previous_max_version_code' in signed and '13 <= int(previous) < int(code)' in signed, 'Monotonic version floor gate missing')
require('scripts/verify_unsigned_candidate.py' in signed and 'actions/artifacts/$UNSIGNED_ARTIFACT_ID/zip' in signed and 'setup-gradle' not in signed and 'gradle :app:' not in signed, 'Signing must reuse verified unsigned exact-main artifact, not run Gradle with keys')
require('scripts/private_release_custody.py --canary' in signed and 'scripts/private_release_custody.py --app rotate' in signed and 'FACTORY_PRIVATE_DELIVERY_TOKEN' in signed, 'Private custody contract missing')
require(0 <= signed.find('scripts/private_release_custody.py --canary') < signed.find('Restore and verify existing historical private-key entry'), 'Custody must qualify before historical key access')
require('java scripts/VerifyPlayBundle.java "$AAB" "${EXPECTED^^}"' in signed and '1d4be8f08662b151779c5495288d8d8d168231fcfd27044e33b3746ec1c17948' in signed, 'Historical single AAB signer verification missing')

require("SCREEN_ORIENTATION_REVERSE_PORTRAIT" in engine and "SCREEN_ORIENTATION_PORTRAIT" in engine, "Orientation engine changed")
require("SCREEN_ORIENTATION_LANDSCAPE" not in engine, "Engine unexpectedly requests landscape")
require("android.permission.INTERNET" not in manifest, "Unexpected Internet permission (check privacy inventory)")
require("foregroundServiceType=\"specialUse\"" in manifest, "Unexpected FGS type")
require("startActivity(Intent(this, PrivacyPolicyActivity::class.java))" in settings, "Settings does not open internal privacy Activity")
require('android:name=".PrivacyPolicyActivity"' in manifest, "Privacy Activity missing in manifest")
privacy_url = "https://rp-digital-legal-portal.web.app/rotate-180.html"
require(f'const val PRIVACY_URL = "{privacy_url}"' in privacy_activity, "Future online policy link missing")
require(re.search(r"onOpenOnline\s*=\s*\{\s*openExternal\(PRIVACY_URL\)\s*\}", privacy_activity) is not None, "Online policy must open the canonical URL without locale query")
require("onOpenOnline: () -> Unit" in privacy_activity and "onClick = onOpenOnline," in privacy_activity and "?lang=" not in privacy_activity, "Privacy button must not send the offline language preference")
require(release_kit.get("links", {}).get("privacy_policy") == privacy_url, "Future store privacy URL does not match app source")
require("rememberSaveable" in privacy_activity and "LazyColumn" in privacy_activity, "Offline policy screen missing")
require("items(copy.sections.size)" in privacy_activity and 'PolicySection("7. Updates"' in privacy_activity, "Offline policy sections incomplete")
require("Intent.ACTION_VIEW" in privacy_activity, "Online policy action missing")
require("privacy_policy_title" in settings_ui and "onOpenPrivacyPolicy" in settings_ui, "Privacy link UI missing")
require("Informativa sulla privacy" in policy and "Privacy Policy" in policy, "Privacy HTML missing")
require("riccardopinato" in policy and "GitHub" in policy, "Privacy identity/contact missing")
require((ROOT / "docs/fonts/manrope-OFL.txt").exists(), "Manrope OFL missing")
require((ROOT / "docs/fonts/space-grotesk-OFL.txt").exists(), "Space Grotesk OFL missing")

required_keys = ["permanent_180_description", "permanent_180_short", "privacy_policy_title", "privacy_policy_description", "usage_access_description"]
for locale in ("values", "values-it", "values-es", "values-fr", "values-pt", "values-de"):
    path = ROOT / "app/src/main/res" / locale / "strings.xml"
    entries = {s.get("name"): ("".join(s.itertext())) for s in ET.parse(path).getroot().findall("string")}
    for k in required_keys:
        require(bool(entries.get(k, "").strip()), f"{locale}: missing {k}")
    for k in ("permanent_180_description", "permanent_180_short"):
        require("90°" not in entries.get(k, "") and "270°" not in entries.get(k, ""), f"{locale}: false landscape claim in {k}")
        require("180°" in entries.get(k, "") and "0°" in entries.get(k, ""), f"{locale}: portrait angles not documented")

for locale in ("en-US", "it-IT", "es-ES", "fr-FR", "pt-PT", "de-DE"):
    path = ROOT / "store/listings" / (locale + ".md")
    require(path.exists(), f"Missing Play listing {locale}")
    if not path.exists():
        continue
    content = path.read_text(encoding="utf-8")
    short = re.search(r"^Short \(\d+/80\): (.+)$", content, re.M)
    title = re.search(r"^Title \(\d+/30\): (.+)$", content, re.M)
    require(short is not None and len(short.group(1)) <= 80, f"{locale}: short desc invalid")
    require(title is not None and len(title.group(1)) <= 30, f"{locale}: title invalid")

# These are source candidates only: PNG layout is not Store or artwork approval.
def check_store_png(filename, width, height, color_type, limit=None):
    raw = (ROOT / "store/assets" / filename).read_bytes()
    header = (b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
              + width.to_bytes(4, "big") + height.to_bytes(4, "big")
              + bytes([8, color_type]))
    require(raw.startswith(header), f"{filename}: unexpected PNG dimensions/depth/color type")
    if limit is not None:
        require(len(raw) <= limit, f"{filename}: exceeds size limit")

check_store_png("c07-icon-candidate.png", 512, 512, 6, 1024 * 1024)  # RGBA
check_store_png("c07-feature-candidate.png", 1024, 500, 2)  # RGB, no alpha

if failures:
    for item in failures:
        print("::error::" + item)
    sys.exit(1)
print("Release-readiness static checks PASS: 6 locale XML, 6 store listing drafts, 2 Store PNG headers, 0/180-only, privacy link and signed artifact identity.")
