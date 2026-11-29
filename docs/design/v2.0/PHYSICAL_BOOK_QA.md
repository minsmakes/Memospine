# Memospine 2.0 candidate verification

## Build 15 cover fixes

The Galaxy Tab S8 Ultra reproduced a lost sticker in build 14. A drag of a newly added flower removed it from the cover and from the layer list. In build 15 the gesture previews the selected layer on the model, then updates the current editable layer list when the pointer lifts. The chapter index now uses the selected front cover’s material and color.

The same tablet accepted an in-place update to QA build 15. Android kept its original first-install time of 24 November at 20:41:54. The owner's denim book displayed a denim binding after opening. A manual flower drag remained visible at its new location. The temporary edit was discarded. The captures are available locally in `app/build/outputs/reports/physical-tablet/`.

Five instrumented checks passed on this device. A test added a sticker and frame in Studio, moved them and a test photograph, sampled the rendered pixels with the pointer held and after release, and read all three saved positions from Room. Further checks sampled the index binding with two different saved colors, exercised forward and backward Journal swipes, and verified the model, animation and independent front/back textures. [Tablet test results](verification/cover-fixes/galaxy-tab-tests.txt)

Both release APKs use version 2.0, code 15 and the original application ID. SDK `apksigner verify --print-certs` matched each release APK to its distributed 1.9.2 counterpart. The installers are in `app/build/outputs/apk/release/v2.0-cover-fixes/`. [Checksums](verification/cover-fixes/SHA256SUMS.txt) · [Certificate records](verification/cover-fixes/signatures.txt)

Two disposable API 36 emulators installed the distributed 1.9.2 phone or tablet APK, saved a journal entry, then upgraded directly to the corresponding signed build 15. Both editions displayed the same saved entry and kept their first-install timestamp. [Before and after screenshots](verification/cover-fixes/upgrades.jpg) · [Upgrade results](verification/cover-fixes/upgrades.txt)

The final build-15 instrumentation runs reported 37 tests passing on each edition. A first phone run timed out waiting for the Today screen under concurrent emulator load. The affected test and the subsequent full run passed. Eight consecutive sticker drags on the Galaxy Tab produced 454 measured UI frames with 19 flagged as janky and a 95th percentile of 22 ms. Undo returned the flower to its previous position. [Phone results](verification/cover-fixes/phone-tests.txt) · [Tablet results](verification/cover-fixes/tablet-tests.txt) · [Tablet frame timing](verification/cover-fixes/galaxy-tab-drag-timing.txt)

## Build 14 verification

**Release decision — candidate.** Both release APKs build, use the original signer and pass a direct update from their corresponding distributed Pageheld 1.9.2 APK. Physical pen and sustained performance acceptance remain open.

## Installers and upgrades

The verified local installers are in `app/build/outputs/apk/release/v2.0-model-candidate/`. Distribution for this repository uses APKs. The public preview used code 13. Build 14 retains `app.pageheld` in both editions. Each APK contains the original, uncompressed GLB with its source SHA-256 intact.

| APK | SHA-256 |
| --- | --- |
| Memospine.apk | `f70409711d6132476312509360135ddd755102ad71f4263992ca9e3db9b88ed9` |
| Memospine-Tablet.apk | `1bf90c75cd86e868999a3ee2c93d3224550ca8c44210190c9435a202aa36dd42` |

Android SDK 36.0.0 `apksigner verify --print-certs` reported the same signing-certificate SHA-256 on all four APKs, `e8e19f1817016d8eb81247c36e1e6c6f3414ed907a45cdb3cb3271d0d69b0b33`. The established local credential loader signed both installers. [Certificate and package records](verification/physical-book/signatures.txt) · [Checksums](verification/physical-book/SHA256SUMS.txt)

Each upgrade test installed 1.9.2 on a dedicated API 36 emulator and saved a journal entry in the old editor. After `adb install -r` of build 14, the updated app displayed the witness entry and Android retained its original first-install timestamp.

| Edition | Witness in both versions | Device-reported first install | Captures |
| --- | --- | --- | --- |
| Phone | RC14phoneUpgrade | 2026-11-28 23:27:29 | [1.9.2](verification/physical-book/phone-192.png) · [2.0](verification/physical-book/phone-upgrade.png) |
| Tablet | RC14tabletUpgrade | 2026-11-28 23:32:14 | [1.9.2](verification/physical-book/tablet-192.png) · [2.0](verification/physical-book/tablet-upgrade.png) |

## Visual checks

The [side-by-side comparison](verification/physical-book/comparison.jpg) pairs the approved portrait Library and the supplied Studio and Journal illustrations with actual application captures.

- **Library.** At the approved 960 × 540 reference scale, the visible front-row book edges at y=155 fall at x=203–280, 442–519 and 680–755 in both images. Measurements on the second and third rows also match. The nine books retain the proportions selected by the owner. The capture contains synthetic review books with different titles, materials, photos and ornaments. [Library](verification/physical-book/library.png)
- **Studio.** The release app on a landscape emulator shows the sage board, title, flower sticker, gold border and five material swatches. The Back control displays the independently stored reverse cover. The supplied reference has stronger relief and more pronounced contact shadows. [Front](verification/physical-book/studio.png) · [Back](verification/physical-book/back.png)
- **Journal.** Text entered through the running release app appears on the left sheet. A forward swipe showed pages 3 and 4. A backward swipe returned to pages 1 and 2 with the text intact. The open model occupies a narrower part of the screen than the original landscape illustration. [Journal](verification/physical-book/journal.png) · [Phone cover](verification/physical-book/phone.png)

## Performance and remaining checks

On 29 November 2026 the connected Galaxy Tab S8 Ultra (SM-X900) accepted an in-place update from development-signed build 13 to the matching development-signed build 14 QA APK. Android retained the original first-install timestamp of 24 November 2026 at 20:41:54. Two existing Library books were visible after the update. The Korean Studio controls showed the independently selected front and back covers. The two geometry, animation and cover-texture instrumentation tests passed on the tablet. Four Studio cover flips yielded 168 measured frames, 12 janky frames, a 12 ms median, a 21 ms 95th percentile and a 105 ms 99th percentile in Android gfxinfo. This measures Android UI frames during Studio use. [Hardware model tests](verification/physical-book/galaxy-tab-model-tests.txt) · [Studio frame timing](verification/physical-book/galaxy-tab-studio-timing.txt)

Captures of the owner's tablet remain local in `app/build/outputs/reports/physical-tablet/`. Signed-release upgrade evidence above comes from the disposable emulators. The tablet's existing installation uses a different certificate from the distributed APKs.

A small API 36 emulator sample across two page turns reported 23 rendered frames, 18 janky frames, a 65 ms median and a 150 ms 95th percentile. This sample falls below the 60 fps target. Physical GPU timing, sustained thermal behavior, real S Pen pressure and palm rejection require further verification. [Timing sample](verification/physical-book/turn-timing.txt)

The 3D opening and closing transition currently shows the paper surfaces before the native editor takes over. The bend of a moving tablet sheet uses a sampled grid from the GLB. The compact single-page view retains the existing Compose fold. The physical model keeps its authored dimensions even when a legacy design has stored different proportions or binding thickness. Material lighting approximates the exported sheen and specular response. These limitations are open for production acceptance.
