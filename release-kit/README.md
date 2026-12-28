# Factory Release Kit v1 — Rotate 180° adoption pilot

This repository declares its release-readiness inputs in manifest.json. The contract, Python structural validator and legal/inventory templates live in riccardopinato/App-Factory-Core at release-kit/v1/ (proposal PR #164).

Status: PILOT / NOT VERIFIED. Nothing in this folder authorizes a Google Play release, legal claim, technical certification or change in existing runtime behavior. The manifest is a declared snapshot of documented app features, not an independently proven Data safety or permissions assessment.

## Reused, not replaced

- Offline in-app Privacy Policy: app/src/main/java/com/flipcharge/app/PrivacyPolicyActivity.kt
- Future source candidate privacy URL: https://rp-digital-legal-portal.web.app/rotate-180.html (public app-specific policy; reconcile with the exact next commercial candidate before declaring any gate PASS).
- The frozen INTERNAL 0.8.4/code 14, source `f24811273af09c8dffe596480f9b0ac4e8be43e6`, retains its historical https://rotate180-privacy.vercel.app/ link. Both pages remain available; the migration changes only the future source link, not any issued artifact.
- Privacy/SDK data inventory: docs/PRIVACY_DATA_SAFETY_V081.md (older v0.8.1 source scope; must reconcile with current exact artifact)
- P0/P1 release checklist: RELEASE_CHECKLIST.md (historical v0.8.1 matrix, not a current all-PASS verdict)
- Google Play listing draft: store/listings/it-IT.md
- Signed INTERNAL APK/AAB is not automatically production signing.

The existing offline bilingual disclosure and contact action, license texts, billing model and Play assets are unchanged. Only the future PrivacyPolicyActivity online URL is migrated. No new dependency or app permission is introduced.

## Validate

With a local checkout of App-Factory-Core:

    python3 release-kit/v1/check_manifest.py /path/to/180FlipCharge/release-kit/manifest.json

Optional structural preflight that fails while any applicable release gate remains open:

    python3 release-kit/v1/check_manifest.py /path/to/180FlipCharge/release-kit/manifest.json --require-ready

Core PR: https://github.com/riccardopinato/App-Factory-Core/pull/164

## Remaining hands-on gates

Verify real publisher identity and support channel, up-to-date Privacy Policy and Play Data safety, merged production manifest/SDK behavior and Android-managed backups, foreground-service Play declarations, physical QA, signing/Play App Signing, commercial listing/assets and actual Console receipt. Do not mark any PASS without linked, specific evidence.

## Source reconciliation 09/12/2026

Il main `7de721f33b3013d19c48d20ee719988f232a90c8` dichiara **v0.8.3 / code 13** e comprende la PrivacyPolicyActivity accessibile dalle Impostazioni con URL HTTPS dichiarato. Il vecchio `RELEASE_CHECKLIST.md` è riferito a v0.8.1: gli errori testuali di quella versione non sono automaticamente applicabili al codice 0.8.3, ma i gate fisici/Console restano aperti. URL privacy `https://rotate180-privacy.vercel.app/` da verificare indipendentemente prima di cambiare stato, incluso il publisher e i contatti effettivi. Nessun PASS aggiunto.
