# Play Console handoff — Rotate 180° (draft; no submission)

**Current frozen INTERNAL RC (24/12/2026):** `f24811273af09c8dffe596480f9b0ac4e8be43e6`, `com.flipcharge.app`, version `0.8.4` / code `14`, min API 26, target API 36. Paid upfront €4.99 confirmed by owner; no ads, IAP, UMP or accounts. Play Console preflight observed package available (no app created, track/upload/submission or approval). Historical 0.8.3/code13 evidence below is retained for lineage and cannot authorize the next build.

## Current exact candidate and remaining gates
- [Development checks](https://github.com/riccardopinato/180FlipCharge/actions/runs/51339670226) SUCCESS; [direct APK workflow](https://github.com/riccardopinato/180FlipCharge/actions/runs/51339670168) SKIPPED. [Build signed release](https://github.com/riccardopinato/180FlipCharge/actions/runs/51565866838) SUCCESS, exact source; existing private APK SHA-256 `76530ae3a2b302d82b237ebf29c13f272633fd1a43ecda9de4c5d2ad0a8215d5`, AAB SHA-256 `c6cbed680271b89e0b49136d74d0b525cd83682ad80e42f5370fda6802ea54cb`, historical certificate SHA-256 `1d4be8f08662b151779c5495288d8d8d168231fcfd27044e33b3746ec1c17948`. INTERNAL, not Play signing or production acceptance.
- The approved app-specific [Legal Portal privacy page](https://rp-digital-legal-portal.web.app/rotate-180.html) is public and is the URL proposed for future source/Store candidates. The frozen INTERNAL code 14 above still opens [its historical Vercel policy](https://rotate180-privacy.vercel.app/); preserve that page and its receipt. The future source link migration is not a new APK/AAB or a change to the frozen candidate. Offline IT/EN copy and the existing GitHub contact action are unchanged; reconcile both against the public policy and verify the actual next commercial candidate before entering declarations. No app-ads.txt required because no ads on this candidate.
- Owner states documented versionCode history only; 14 already issued. Re-check actual Console/device before any new code or signing.
- Prepared listing, art candidates, FGS storyboard and M1–M8 physical protocol below remain applicable; physical QA, screenshots/video, Play Signing, Data Safety, price/regions, promo eligibility and closed-test access are not certified. Use real current candidate and record evidence. Do not mark any required gate PASS based on this documentation delta.

## Historical v0.8.3 artifact boundary (superseded)
- [Current source CI](https://github.com/riccardopinato/180FlipCharge/actions/runs/50009024715) builds unsigned APK/AAB and checks unit tests, lint, R8/size, merged permissions, runtime dependencies and DEX; evidence is for this source, not a distributable candidate.
- [Historical signed v0.8.3](https://github.com/riccardopinato/180FlipCharge/actions/runs/43311222983) is from `05bc1e2a13f37563ec1ee52874855a8b52d168b1`; its [existing public prerelease](https://github.com/riccardopinato/180FlipCharge/releases/tag/v0.8.3-apk-test) records APK SHA-256 `d2d4bafeb869a0bd5fa45095293111ae37da851dc066f4d6bb9da64498fdbcc4`. This is already issued code 13, **not** today's signed source or a Play upload. Keep the approved INTERNAL identity; for an installable newer candidate agree an unused higher versionCode after checking Console/device history. Do not overwrite an existing release or advise uninstalling. Compare signing certificates before any update; distinguish upload certificate from Google-distributed app certificate.

### Independent provenance check (Cycle 08)
The existing [APK asset](https://github.com/riccardopinato/180FlipCharge/releases/download/v0.8.3-apk-test/Rotate-180-v0.8.3-internal.apk) is 1,181,087 bytes. Its recomputed SHA-256 above matches [SHA256SUMS](https://github.com/riccardopinato/180FlipCharge/releases/download/v0.8.3-apk-test/SHA256SUMS.txt). The APK v2 signing block contained a signer with certificate SHA-256 `1d4be8f08662b151779c5495288d8d8d168231fcfd27044e33b3746ec1c17948`, matching [SIGNING.md](../SIGNING.md) and [the run receipt](https://github.com/riccardopinato/180FlipCharge/releases/download/v0.8.3-apk-test/RELEASE_EVIDENCE.txt). Verified the embedded public key against the certificate, RSA PKCS#1 v1.5 / SHA-512 signature over signed data, and APK v2 chunked content digest. To independently reproduce: compare `sha256sum` and `apksigner verify --verbose --print-certs` on these bytes. This is not a device test. The old AAB SHA-256 `cfe6d92b35cc54ec49a486b50cc1d366d1310bb840a13b4f1c6c290f45cd70ee` is receipt-only, not a separately verified bundle.

## Console-ready drafts (not approvals)
- Listing copy: six prepared [locales](listings/) with supporting actual app behavior: only portrait 0°↔180°, optional Usage Access; no universal OEM claim. Candidate [512×512 icon](assets/c07-icon-candidate.png) and [1024×500 feature graphic](assets/c07-feature-candidate.png). The graphic is an illustration, not a screenshot. Authentic device captures remain required under [asset spec](ASSETS_SPEC.md). No published rating or category decision; select Tools, complete actual IARC questions, confirm target audience and app access; no account required.
- Historical frozen-candidate [public HTTPS privacy](https://rotate180-privacy.vercel.app/) returned HTTP 200, 9,293 bytes, SHA-256 `4f936d7fe7b89f84c9a700f374b9fef14321b7f02a3021d40e56877079bd792a` (byte-identical to [the audited source](../docs/privacy/index.html)), names app/package and links the support issue form; the developer must confirm public identity and privacy/support channel before approval. An independent reachability recheck in this pass also returned HTTP 200 and the Rotate 180° privacy title; do not infer current byte identity from that check. Settings includes offline IT/EN privacy text. Do not paste logs or private installed-app inventory into a public issue.
- Data Safety: source has no INTERNET, advertising, analytics, sign-in or billing SDK. Usage Access reads foreground app for optional exceptions; launchable apps are listed on device; exclusions, app settings and health status may persist locally. `allowBackup=true`: explicitly disclose Android-managed backup; do not infer backup behavior from no INTERNET permission. Draft answer for **app-controlled** collection/sharing: none established in source; before submitting, cross-check actual release merged manifest/SDKs, on-device transfer observations and platform backup/exemptions in the live form. Account-deletion journey is not applicable because no account creation; local settings may be removed via OS Clear storage only if the device owner wants deletion (not a QA or upgrade step).
- FGS answer: `specialUse` provides user-enabled continuous reverse portrait while using other apps, including while charging. Deferral breaks immediate orientation; the ongoing notification provides STOP when notifications are visible. Do not rely on notification visibility after denial; verify in-app stop and system controls separately. Overlay applies rotation, optional Usage Access powers exceptions, notifications expose service controls, boot receiver attempts to restore previously opted-in modes subject to Android/OEM. Attach a real demo; [storyboard and limits](../docs/PLAY_FGS_DECLARATION_V081.md). A declared manifest type is not review approval.
- Release notes IT: «Controlla il ritratto capovolto a 180°, anche durante la ricarica. Comando rapido, eccezioni facoltative e informativa privacy nelle impostazioni.» EN: “Control 180° reverse portrait, including while charging. Quick Settings, optional app exclusions, and an in-app privacy notice.”

- ES: Controla la orientación vertical invertida a 180°, también durante la carga. Incluye un botón en los ajustes rápidos, exclusiones opcionales y un aviso de privacidad en la aplicación.
- DE: Drehen Sie das Display im Hochformat um 180°, auch beim Laden. Mit Kachel in den Schnelleinstellungen, optionalen App-Ausnahmen und Datenschutzhinweisen in der App.
- FR: Retournez l’écran à 180° en mode portrait, même pendant la charge. Profitez du raccourci dans les réglages rapides, des exceptions facultatives et des informations sur la confidentialité dans l’application.
- PT: Rode o ecrã 180° na vertical, mesmo durante o carregamento. Inclui um atalho nas Definições rápidas, exclusões opcionais e um aviso de privacidade na aplicação.

### Review evidence and limits
- [Manifest](../app/src/main/AndroidManifest.xml): six declared permissions. The [orientation service](../app/src/main/java/com/flipcharge/app/ReversePortraitService.kt) uses a 1×1 non-touchable, non-focusable application overlay; no Accessibility service, screen capture or full app-inventory permission is declared. Demonstrate user action, denial and revocation without blocking the rest of the app.
- [Foreground tracking](../app/src/main/java/com/flipcharge/app/ForegroundAppTracker.kt) uses UsageStats events and, if necessary, the most recently used package in a 24 h fallback. The service schedules checks at 2 s intervals while active with the screen on, exclusions and access. Revoke mid-session, check no further usage reads, re-grant access, and verify switching apps after screen-off/restart. [Android can return null before user unlock](https://developer.android.com/reference/android/app/usage/UsageStatsManager); the receiver is not direct-boot aware. No reproducible locked-user crash established by static review.
- [Boot and app replacement](../app/src/main/java/com/flipcharge/app/BootReceiver.kt) restore only if a mode needs service. [Startup rejection](../app/src/main/java/com/flipcharge/app/RotationController.kt) is recorded, not proof of automatic recovery. Demonstrate interruption, restart and STOP on the candidate. Confirm denied-notification behavior against [Android guidance](https://developer.android.com/develop/ui/views/notifications/notification-permission).
- [Paid testing](https://support.google.com/googleplay/android-developer/answer/9845334): internal Play testing is free to testers; closed/open testers normally need to buy the paid app. Confirm eligibility and a no-spend path before invitations. Do not make it free as a workaround; [a free app cannot later become paid under the same package](https://support.google.com/googleplay/android-developer/answer/6334373).

## Historical unsigned candidate (superseded): independent artifact reconciliation

[CI 50009024715](https://github.com/riccardopinato/180FlipCharge/actions/runs/50009024715) passed exact-source checkout, manifest structure, store/locale claims, unit tests, release lint, APK/AAB size checks and DEX evidence. The [archive](https://github.com/riccardopinato/180FlipCharge/actions/runs/50009024715/artifacts/17093174823) expires 31 December 2026 at 08:23 UTC. The downloaded ZIP passed CRC; SHA-256 `bdff6419e10327ea50ce3e7e51b6be4f07a6183cc0f70157d64e90dede080085`. Its receipt says `release-unsigned-QA`, exact source and workflow SHA as above, and `store_ready=NOT_VERIFIED`. Independently verified:

| Output | Bytes | SHA-256 |
| --- | ---: | --- |
| Unsigned AAB | 2,732,413 | `e8db3a35f9ab789f8540eaa0a56fd4dddd81ae5b26a3415acb7e8f71a4a81de8` |
| Unsigned APK | 1,174,679 | `d8a424a9edba1d219338b6e1b8970e123a48c846a4a5afef90c5a77fb60fa228` |

The bundle has no JAR signer entries. Its single uncompressed DEX entry is 1,713,376 bytes; that is not runtime memory or Play download size. Both archives include `libandroidx.graphics.path.so` for ARM64, ARMv7, x86 and x86_64; all ELF load segments report 16 KiB alignment. All four stored libraries in the candidate APK also start on 16 KiB ZIP boundaries. This does **not** substitute for checking APK splits generated from the signed bundle or for 16 KiB device QA. The merged APK permission inventory lists the six app-declared permissions and the package-local AndroidX receiver permission; it has no INTERNET permission. Keep the system-backup caveat and review the exact commercial payload before any Data Safety submission.

No protected pipeline, signing, publish job, installation or Play Console action is part of this verification. Neither the old signed APK nor this unsigned AAB is a new Play upload candidate. Do not reuse the already-issued code 13 for an update.

## One owner session before any Store submission
1. Confirm legal publisher/contact, paid-account setup, package ownership, whether closed testing (12 continuously opted-in testers for 14 days on eligible personal accounts) applies, and authorize/select exact signed QA candidate with verified update continuity. No install requested until signer and version provenance match.
2. On Redmi and a second OEM if available, record Android/model/source/artifact/signer. Test offline onboarding, deny/grant/revoke overlay and optional Usage Access, 0°↔180° without forced landscape, quick tile, charger disconnect, STOP, reboot/screen-off/battery saver, font scaling and six locales. Test update in place without resetting existing settings. Record failures/OEM differences. Capture real screens and one FGS demo in the same session, redacting app inventory.
3. Use a disposable device profile or test phone; if the currently installed package, certificate or version cannot be established, record UPDATE_NOT_TESTED rather than reinstalling. For each of these checks record exact build/source/cert, Android/OEM, permission state, expected and actual: M1 manual 180° and STOP; M2 auto 0°/180° in portrait; M3 charging connect/disconnect and restoration; M4 Quick Settings with overlay/notification denied, granted and revoked; M5 optional app exceptions with Usage Access denied/granted/revoked (redact app inventory); M6 restart with active/inactive modes; M7 screen-off, battery-saver, service kill and user-visible recovery; M8 offline privacy via Settings plus explicit outbound browser link. On an Android 16 tablet/foldable (smallest width ≥600 dp), verify the actual overlay behavior on the inner display and separately record app/system orientation behavior; do not infer support from a phone. [Android 16 large-screen behavior](https://developer.android.com/about/versions/16/behavior-changes-16). No cases in this list were run on physical devices in this pass.
4. Reconcile report with the exact signed AAB. Only then enter privacy / Data Safety / Ads / IARC / FGS and assets, choose paid pricing/regions and request track/testing authorization. No production submission until gates close.

Official: [target API](https://support.google.com/googleplay/android-developer/answer/11926878), [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756), [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469), [FGS](https://support.google.com/googleplay/android-developer/answer/13392821), [assets](https://support.google.com/googleplay/android-developer/answer/9866151), [testing](https://support.google.com/googleplay/android-developer/answer/14151465).

## Historical 0.8.3 → 0.8.4 approval and version proposal (fulfilled; not reusable)
1. [#28](https://github.com/riccardopinato/180FlipCharge/pull/28) is already integrated at the source RC above. For future changes keep the merge message free of signing/publication triggers. Ordinary pushes to main run Development checks; the signed-build job is manual-dispatch only; the distinct direct-APK publication workflow remains separate and must not be invoked for private QA. No automatic Store upload was observed for this RC.
2. Confirm highest issued/reserved Android versionCode across all tracks, drafts, historical APKs and supported devices, plus installed package and signing certificate. Approve an unused code higher than all of these and the proposed version name. Never infer availability from GitHub alone. If a Google-signed install has a different signer without verified lineage, stop: do not sideload over it.
3. Only after approval, prepare the synchronized change below on a reviewed branch. Preserve historical release URLs, evidence, and the pinned direct-publish workflow; no keys, application ID or distribution changes. Re-run Development checks on the exact new SHA and compare the release manifest, dependencies, sizes, DEX and claim guard.
4. Separately authorize one [Build signed release](../.github/workflows/build-signed-release.yml) manual dispatch on the approved ref using only the existing INTERNAL identity. Confirm exact run SHA before accepting APK/AAB, independently check both signatures and package/code, retain hashes and run evidence before artifact expiry. If credentials or signer are missing/mismatched, stop; no fallback key. No direct-publish workflow, device installation or Play upload is part of this approval.

<details>
<summary>Unapplied version preview: 0.8.4 / 14 only if 14 is free and higher than every issued code</summary>

This is a proposal, not a reservation. Recompute the patch if the code or source changes. At the time of this historical proposal, the active source was 0.8.3 / 13. Version 0.8.4 / 14 is now issued and this diff must not be used for a later candidate.

```diff
--- a/app/build.gradle.kts
+++ b/app/build.gradle.kts
@@ -23,6 +23,6 @@
         minSdk = 26
         targetSdk = 36
-        versionCode = 13
-        versionName = "0.8.3"
+        versionCode = 14
+        versionName = "0.8.4"
     }
 
--- a/README.md
+++ b/README.md
@@ -7,5 +7,5 @@
 - Display name: `Rotate 180°`
 - Legacy package identity: `com.flipcharge.app`
-- Version: `0.8.3` (`versionCode 13`)
+- Version: `0.8.4` (`versionCode 14`)
 - Native Kotlin + Jetpack Compose
 - Android `minSdk 26`, `targetSdk 36`
--- a/.github/workflows/build-signed-release.yml
+++ b/.github/workflows/build-signed-release.yml
@@ -119,6 +119,6 @@
 
           mkdir -p release-artifacts
-          cp "$APK" release-artifacts/Rotate-180-v0.8.3-internal.apk
-          cp "$AAB" release-artifacts/Rotate-180-v0.8.3-internal.aab
+          cp "$APK" release-artifacts/Rotate-180-v0.8.4-internal.apk
+          cp "$AAB" release-artifacts/Rotate-180-v0.8.4-internal.aab
           sha256sum release-artifacts/*.apk release-artifacts/*.aab > release-artifacts/SHA256SUMS.txt
           printf 'source_sha=%s\nworkflow_run=%s\ncertificate_sha256=%s\n' \
@@ -131,5 +131,5 @@
         with:
           name: Rotate-180-signed-apk
-          path: release-artifacts/Rotate-180-v0.8.3-internal.apk
+          path: release-artifacts/Rotate-180-v0.8.4-internal.apk
           if-no-files-found: error
           retention-days: 30
@@ -139,5 +139,5 @@
         with:
           name: Rotate-180-signed-aab
-          path: release-artifacts/Rotate-180-v0.8.3-internal.aab
+          path: release-artifacts/Rotate-180-v0.8.4-internal.aab
           if-no-files-found: error
           retention-days: 30
--- a/scripts/verify_release_readiness.py
+++ b/scripts/verify_release_readiness.py
@@ -23,7 +23,7 @@
 
 require('applicationId = "com.flipcharge.app"' in gradle, "Package changed")
-require("versionCode = 13" in gradle and 'versionName = "0.8.3"' in gradle, "Version mismatch")
-require("0.8.3" in readme and "versionCode 13" in readme, "README stale version")
-require("Rotate-180-v0.8.3-internal.apk" in signed and "Rotate-180-v0.8.3-internal.aab" in signed, "Release artifact labels stale")
+require("versionCode = 14" in gradle and 'versionName = "0.8.4"' in gradle, "Version mismatch")
+require("0.8.4" in readme and "versionCode 14" in readme, "README stale version")
+require("Rotate-180-v0.8.4-internal.apk" in signed and "Rotate-180-v0.8.4-internal.aab" in signed, "Release artifact labels stale")
 require('jarsigner -verify "$AAB"' in signed and 'keytool -printcert -jarfile "$AAB"' in signed, "Independent AAB signature check missing")
 require('if [ "$AAB_CERT" != "$EXPECTED" ]' in signed and 'aab_certificate_sha256=' in signed, "AAB signer evidence missing")
```
</details>
