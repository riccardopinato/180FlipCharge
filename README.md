# Rotate 180°

Lightweight Android utility that adds reliable reverse portrait / 180° rotation controls.

## Current baseline

- Display name: `Rotate 180°`
- Legacy package identity: `com.flipcharge.app`
- Source version: `0.8.4` (`versionCode 15`); the frozen signed INTERNAL candidate remains code 14.
- Native Kotlin + Jetpack Compose
- Android `minSdk 26`, `targetSdk 36`
- Manual fixed 180° mode
- Permanent portrait flip with 0° / 180° only — never 90° / 270°
- Charging automation
- Quick Settings Tile
- App Exceptions using Usage Access
- Boot restore
- Foreground-service based background reliability
- Release R8 + resource shrinking
- Release APK budget: **8 MiB**
- Release AAB budget: **10 MiB**
- Commercial model: **paid upfront €4.99; no ads**
- Minimal dark `180°` launcher icon (store asset redesign pending review)

## Signing

Release builds use a persistent INTERNAL signing identity supplied only through GitHub Actions Secrets. No private key or password belongs in the repository. See `SIGNING.md`.

## Build

GitHub Actions is the canonical build path. `Development checks` validates test/lint/release/size. `Build signed release` is manual-dispatch only on exact reviewed protected main, using the latest successful exact-main Development checks unsigned artifact, the existing historical INTERNAL signing identity and private custody. No signed publication is triggered by an ordinary merge.

## Google Play release readiness

- Production remains **NO-GO** until device QA and Play Console review.
- **Privacy Policy in-app**: Settings → Privacy Policy opens a dedicated offline native Compose screen (IT/EN), with optional online version and contact. Future source candidates point to the [app-specific Legal Portal](https://rp-digital-legal-portal.web.app/rotate-180.html); the already-issued INTERNAL 0.8.4/code 14 retains its [historical Vercel policy](https://rotate180-privacy.vercel.app/). No new binary, version or signing authority is implied. Review the matching offline copy/contact and exact commercial candidate before Play submission.
- [48-item historical audit checklist and current evidence delta](RELEASE_CHECKLIST.md) and [test runbook](docs/PREPUBLICATION_AUDIT_V081_2026-11-12.md).
- The Auto 180° orientation engine supports **upright 0° and reverse portrait 180° only**; never promises landscape modes.
- [Store listing drafts](store/listings/) and [ASO asset plan](store/ASSETS_SPEC.md) — not Play-approved.

## Factory baseline

App Factory Core baseline used for this fix: `1b4d39a558bff76d08ea7ccc1ce44d6cdb398e1e`.


## Template Notion

[Catalogo di ricerca](docs/TEMPLATE_NOTION/README.md): nessun template assegnato in questa fase.

## Factory Release Kit v1 (pilot)

[Manifest e stato dei gate di pubblicazione](release-kit/README.md): dichiarazioni per-app e verifica strutturale condivisa con App-Factory-Core; **non è una certificazione Play**.
