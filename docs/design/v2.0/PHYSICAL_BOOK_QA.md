# Memospine release verification

## Memospine v2.2 · build 21

The v2.1 face mask used a smoothed normal threshold. That threshold switched to bare binding inside the rounded exterior lip of both boards. The v2.2 shader uses the GLB’s outer vertex ring to carry the cover texture to the sidewall seam. The source GLB and saved layer transforms are unchanged.

On the Galaxy Tab S8 Ultra, the new pixel check failed on v2.1 and passed on v2.2. It samples 0.20 mm inside each of the four cut edges on both covers and checks that artwork stops outside the board. The Studio screenshots show a rotated, deliberately overhanging Polaroid with Classic, Simple and Botanical borders. [Six cover views](verification/v2.2/cover-styles.jpg) · [Library preview](verification/v2.2/library.jpg)

Both variants passed release lint with 14 warnings and zero errors per edition. Both use application ID `app.pageheld`. Android SDK `apksigner` matched both certificates against the corresponding published v2.1 APK. [Certificates](verification/v2.2/signatures.txt) · [APK checksums](verification/v2.2/SHA256SUMS.txt)

The phone and tablet release-variant instrumentation runners each reported OK across 43 cases, including assumption-skipped cases. Both ran on the physical Galaxy Tab. Several UI selectors require English labels, so the isolated runner apps used English. The installed production app was checked in Korean. The phone edition has no separate physical handset result. [Phone runner](verification/v2.2/phone-full.txt) · [Tablet runner](verification/v2.2/tablet-full.txt) · [Phone upgrade fixture](verification/v2.2/phone-upgrade.txt) · [Tablet upgrade fixture](verification/v2.2/tablet-upgrade.txt)

The signed v2.1 tablet APK was installed on the Galaxy Tab, populated from an encrypted backup, and updated in place with the signed v2.2 tablet APK. Android retained the installation timestamp. The installed base APK matched the release file byte for byte by SHA-256. A fresh export after migration matched the original journal content, settings and attachment digests. Both covers were also opened in the installed production app. Published screenshots use synthetic data.

## Memospine v2.1 · build 20

The v2.0 renderer sent any triangle outside the exact cover plane to the undecorated binding material. That rule hid art across the shallow exterior groove beside the spine. Both cover boards now use their authored local normals to select the decorated face. The mesh, UVs, animation, lighting and stored layer coordinates carry through. The rounded sidewalls, spine and paper keep their own surface treatment.

On the Galaxy Tab S8 Ultra, the regression reproduced the clipping on v2.0 on both covers with a rotated photo, with and without the Polaroid frame. The same points passed on v2.1 at both texture resolutions. The six GPU and model checks also passed, including the existing spine and paper isolation and opening-fold checks.

Both edition runners reported 42 cases, including cases skipped by assumption. Both ran on the Galaxy Tab using an isolated package. Upgrading that package from the v2.0 release source to v2.1 and restarting preserved both books, their cover designs, original photo bytes, a saved journal entry and a DataStore setting. The phone edition was tested on the tablet. [Tablet runner](verification/v2.1/tablet-full.txt) · [Phone runner](verification/v2.1/phone-full.txt) · [Tablet upgrade](verification/v2.1/tablet-upgrade.txt) · [Phone upgrade](verification/v2.1/phone-upgrade.txt)

A synthetic magenta photograph makes the clipping boundary visible in the hardware readbacks. The Book Studio and Library screenshots show the saved framed photo after the test upgrade. [Before and after](verification/v2.1/cover-edge-comparison.jpg) · [Front](verification/v2.1/studio-front.jpg) · [Back](verification/v2.1/studio-back.jpg) · [Library](verification/v2.1/library.jpg)

Both production APKs retain application ID `app.pageheld` and the corresponding v2.0 release signer. Release lint reported zero errors and 14 warnings per edition. An in-place install of the production APK over a development-signed v2.0 installation returned `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. The original installation remained accessible. [Release certificates](verification/v2.1/signatures.txt) · [APK checksums](verification/v2.1/SHA256SUMS.txt)

## Official tablet release · build 19

The owner’s recording showed a vertical band of cover color separating the pages late in opening and early in closing. The supplied GLB contains a flexible, double-sided binding surface along that fold. Its inward side was sampling the exterior cloth. The renderer now shades that side within the page height with the same ivory base, roughness, sheen and specular properties as the paper, with a narrow crease following the binding UV. Its reverse and exposed ends retain the exterior material. This uses the original animated vertices, camera and light.

On the connected Galaxy Tab S8 Ultra, a blue test cover made exposed binding easy to detect. The regression sampled across the inner margin at three page heights and seven positions along the forward and reverse path. Build 18 reproduced the colored band at all seven positions. Build 19 passed. The model renders below use the same book, camera and Android GPU. [Before and after](verification/paper-fold/gutter-comparison.jpg) · [Build 18 reproduction](verification/paper-fold/before-tests.txt) · [Build 19 regression](verification/paper-fold/after-tests.txt)

The tablet instrumentation runner reported 41 cases in 122.8 seconds, including two opt-in cases skipped by assumption. A separate recording of the Library opening and closing the blue test book shows the fold on both paths in the running application. [Tablet screenshots from the recording](verification/paper-fold/tablet-opening-closing.jpg) · [Tablet suite](verification/paper-fold/tablet-tests.txt)

The phone edition ran on the same physical tablet and its runner reported 41 cases, including opt-in and tablet-only skips. [Phone edition results](verification/paper-fold/phone-tests-on-tablet.txt)

Both release builds and lint tasks succeeded. Each release lint report recorded zero errors and 14 warnings. Android SDK `apksigner verify --print-certs` matched each build 19 release APK to its distributed v1.9.2 counterpart. Both editions use application ID `app.pageheld`, version 2.0, code 19. The local signed builds are `app/build/outputs/apk/release/v2.0-official/Memospine-Tablet.apk` and `app/build/outputs/apk/release/v2.0-official/Memospine.apk`. The public tablet release includes its APK and SHA-256 checksum. [Both APK checksums](verification/paper-fold/SHA256SUMS.txt) · [Signing certificates](verification/paper-fold/signatures.txt)

The release owner approved official publication with the known limitations listed in the [release notes](RELEASE_NOTES.md). The connected tablet received the development-signed build in place. Verification of a direct distributed 1.9.2-to-build-19 tablet upgrade, hands-on S Pen pressure and palm rejection, and sustained 60 FPS remains outstanding. The introductory animation shows blank paper until the interactive journal takes over.

## Build 18 framed photos and cover materials

The Galaxy Tab S8 Ultra ran five focused regression checks and reported 40 cases in the full tablet runner. Two opt-in capture and emulator-fixture cases skipped their bodies. The full run used a separate application ID on the same device to protect the installed journals. The matching development-signed build also updated the existing tablet app in place. No emulator was used for this candidate. [Focused tests](verification/studio-binding/focused-tests.txt) · [Tablet suite](verification/studio-binding/tablet-tests.txt)

In Studio, the test grabbed a photo, then grabbed its taped border, applied Undo and Redo, and saved. Room contained the original photo ID and filename at the expected final position with one attached frame. A separate, empty Polaroid and a moved flower kept their own positions. A rotated, partially transparent frame preserved the aperture after serialization. Backup restoration preserved the frame and remapped the original attachment. The v1.9.2-era database migration ran against representative saved data.

The device GPU compared marked and unmarked covers across all five materials and eight colors. Nine overlapping decorations exercised each edge and corner. With those marks confined to the front, the spine-on, back and open readbacks were identical to the undecorated controls. The five images show the rendering of one book across rotation and opening, with different artwork on the back. Magenta is a synthetic photo used for pixel checks. [Studio screenshot](verification/studio-binding/framed-studio.jpg) · [Model poses rendered on the tablet](verification/studio-binding/model-poses.jpg)

In a separate cold-start check, a book with an older two-layer framed photo was dragged nine times and saved. The test stopped the process and reopened Studio from the shelf. Its photo center before and after restart was pixel (835, 1114). The original file bytes, photo ID and a second book’s design matched. Android reported 261 frames during the drag sequence, with a 20 ms median, 31 ms at the 95th percentile and 26 janky frames. This sample exceeds the 16.7 ms frame budget for 60 FPS. [Restart and frame timing](verification/studio-binding/cold-restart-and-timing.txt)

The phone edition also ran on the Galaxy Tab in a separate installation. Its runner reported 40 cases, including tablet-only and opt-in cases skipped by assumption. A physical phone was not used. [Phone edition on tablet](verification/studio-binding/phone-tests-on-tablet.txt)

Release assembly and the Gradle test and lint tasks completed. The project contains no local JVM unit-test sources. Each edition’s release lint report contains zero errors, 14 warnings and one hint. The original model is packaged in both release APKs. Version 2.0 (18) retains the application ID `app.pageheld`. Local installers are `app/build/outputs/apk/release/v2.0-studio-candidate/Memospine.apk` and `app/build/outputs/apk/release/v2.0-studio-candidate/Memospine-Tablet.apk`. [APK hashes](verification/studio-binding/SHA256SUMS.txt) · [Signer comparison to distributed v1.9.2](verification/studio-binding/signatures.txt)

Production acceptance remains open. The owner's installation uses a development certificate, so a direct signed v1.9.2-to-build-18 tablet update would require a separate compatible installation. Real S Pen pressure and palm rejection, sustained frame pacing and saved journal content during the introductory opening animation still need verification or implementation. The editable journal and animated page turns are covered by separate tests. Previously separated legacy frame and photo layers retain their saved locations.

## Build 17 tablet interface

The default theme continues its beige header through the clock and notification area. The paper behind the shelf stays visible through opening and closing. Writing uses the expanded two-page spread with the global tabs hidden. Returning to Library restores them. Build 17 reported 38 cases on the connected Galaxy Tab. [Six stages of navigation](verification/tablet-draft/tablet-flow.jpg) · [Writing screenshot](verification/tablet-draft/writing.jpg) · [Tablet runner](verification/tablet-draft/galaxy-tab-tests.txt)

## Build 16 writing spread

For this release, perform further device operations on the owner's connected Galaxy Tab S8 Ultra. Keep its existing installation and journals in place. The Library reference uses nine portrait slots per page. The larger writing proportions apply to the open Journal.

On the connected Galaxy Tab S8 Ultra, the open book measured 2,800 × 1,446 pixels in the 2,960 × 1,848 landscape capture. The same entry in build 15 occupied 2,044 × 1,375 pixels. The measurement follows the blue binding around the two writing pages. The tablet kept its original install time during the in-place update. [Before](verification/writing-spread/before.jpg) · [After](verification/writing-spread/after.jpg) · [Reference comparison](verification/writing-spread/comparison.jpg)

The Journal fits its open-book render to the writing viewport. The editable pages, pagination and gesture coordinates follow those bounds. On phones, the render uses the right sheet of the model. The closed Library and Studio renders keep the model's original proportions. Tablet tabs use the open-book reference’s sampled paper, capsule and selected-tab colors in the default theme. Five checks passed on the Galaxy Tab, including the expanded sheet bounds, forward and backward page turns, chapter binding colors, independent cover textures, and moving stickers, photographs and frames. [Tablet test results](verification/writing-spread/galaxy-tab-tests.txt)

Both signed installers are in `app/build/outputs/apk/release/v2.0-writing-spread/`. SDK signature verification matched the phone and tablet APKs to the original 1.9.2 signer. Release lint reported zero errors, 15 warnings and one hint per edition. Build 16 remains a candidate pending physical S Pen and palm-rejection verification, sustained frame timing, and the opening-animation content limitation described below. [Checksums](verification/writing-spread/SHA256SUMS.txt) · [Signature verification](verification/writing-spread/signatures.txt)

Before the owner requested physical-tablet-only testing, the signed phone APK passed a direct 1.9.2 upgrade with its saved entry and first-install timestamp intact. The direct signed tablet upgrade was last verified on build 15. The owner's Galaxy Tab has a development-signed installation, which Android can update in place only with a matching signer.

The complete tablet instrumentation run on the Galaxy Tab reported `OK (37 tests)` in 104.7 seconds. The count includes two opt-in capture and fixture cases whose assumptions skipped their bodies. The run used an isolated development installation for archive restoration, locale changes and other fixture writes. The runner and fixture application were removed afterwards. An earlier test run exposed a test-only locale mismatch. The drag test now reads its labels from the activity locale. [Full physical-tablet results](verification/writing-spread/galaxy-tab-full-suite.txt)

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
