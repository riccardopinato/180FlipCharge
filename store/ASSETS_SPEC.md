# Google Play artwork — Rotate 180° (candidate artwork)

**Status:** ASSET PLAN / NOT YET APPROVED. The production screenshots must be captured from the actual signed Android build on a physical device. The approved Vercel web design is NOT an authentic Android screenshot.

## Required exports
- High-resolution store icon: 32-bit PNG with alpha, 512×512, max 1024 KB (separate from the small adaptive launcher icon).
- Feature graphic: PNG/JPEG 1024×500, sRGB, no alpha, communicates the real 0°↔180° cable problem, not a fake feature.
- At least two real phone screenshots: supported PNG/JPEG dimensions according to current Play Console validation.
- Any screenshot with personally identifying installed apps must be redacted.
- The language of the caption must match the listed Play Store locale.
- Keep original unaltered capture, edited-caption copy, device/OS metadata, tested release SHA, tester and timestamp.

## Priority screen captures
1. Charging cable blocks comfortable portrait grip — real cable and phone, photo only if actual use case passes QA.
2. Manual 180° active and OFF — native Neo Tactile Dark home, not browser.
3. Auto 180° normal/reverse portrait. **Never show 90°/270° rotation as supported.**
4. Charging automation connected/disconnected.
5. Quick Settings tile on/off.
6. Exceptions list with permission explanation; hide private installed-app details.
7. Settings with Privacy Policy link.
8. No ads / lightweight copy only after release dependency, merged Manifest and crash checks.

## Caption proposals (IT / EN)
| Visual | IT | EN |
|---|---|---|
| Hero | Quando il cavo dà fastidio, ruota di 180° | Flip 180° when the cable gets in the way |
| Manual | Comando manuale immediato | Manual control when you need it |
| Auto | Rotazione automatica verticale 0°↔180° | Automatic portrait 0°↔180° |
| Charging | Rotazione intelligente mentre ricarichi | Flip while charging |
| Exceptions | Le app escluse restano normali | Choose apps to exclude |
| Tile | Controllo dalle Impostazioni rapide | Quick Settings control |
| Privacy | Permessi chiari e gestibili | Clear, manageable permissions |

### Additional localized captions for phone captures 2–7 (draft)
| Visual | es-ES | de-DE | fr-FR | pt-PT |
|---|---|---|---|---|
| Manual | Control manual | Manuelle Steuerung | Commande manuelle | Controlo manual |
| Auto | Rotación vertical automática de 0° a 180° | Automatischer Wechsel zwischen 0° und 180° im Hochformat | Bascule automatique en mode portrait : 0° ou 180° | Rotação vertical automática entre 0° e 180° |
| Charging | Gira la pantalla durante la carga | Bildschirm beim Laden drehen | Retournez l’écran pendant la charge | Rode o ecrã durante o carregamento |
| Tile | Control desde los ajustes rápidos | Über die Schnelleinstellungen steuern | Commande dans les réglages rapides | Controlo nas Definições rápidas |
| Exceptions | Elige las aplicaciones que quieres excluir | Apps von der Drehung ausnehmen | Choisissez les applications à exclure | Escolha as aplicações a excluir |
| Privacy | Gestiona los permisos | Berechtigungen verwalten | Gérez les autorisations | Faça a gestão das permissões |

## Artwork validation
- [Icon](assets/c07-icon-candidate.png): 12,991 bytes, SHA-256 `e15c2018560944d9c705174320a80386a6f6d681a87e42fa4287e1bb1a53be49`. Lossless 24-bit → 32-bit re-encoding of [source](https://github.com/riccardopinato/180FlipCharge/blob/da8d2b9c02e66cde279968a1833a39cef759b605/store/assets/c07-icon-candidate.png), original SHA-256 `463c3f2ea1687fb2bee7d690842d2c8e6c65e38870f9e4c43b65cc45f52ce5db`. All 262,144 decoded RGB triples identical, alpha 255 throughout.
- [Feature graphic](assets/c07-feature-candidate.png): unchanged 1024×500 RGB, SHA-256 `20c210d4447fae2111e7222809609ec39b1d96954f1b98c7194b5e448c2c3e42`. Not an Android screenshot.
- CI checks PNG headers and icon byte ceiling. Review originals, visual quality and rights separately; keep Manrope and Space Grotesk OFL notices in [docs/fonts](../docs/fonts/).
- No web preview shown as installed app.
- No fake devices, mock notifications, fake Google Play ratings/reviews or unverifiable OEM compatibility logos.
- Review these two Neo Tactile Dark artwork candidates before use.
- Verify trademark/licensing rights and avoid copying Design-App references directly.

Google official asset requirements: https://support.google.com/googleplay/android-developer/answer/9866151
