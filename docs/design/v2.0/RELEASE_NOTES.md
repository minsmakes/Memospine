# Memospine. 2.0

Min’s Makes · Official tablet release · 30 November 2026

Download `Memospine-Tablet.apk` and its SHA-256 checksum from the [v2.0 release](https://github.com/minsmakes/Pageheld/releases/tag/v2.0). This is version 2.0, build 19, signed with the Pageheld 1.9.2 release certificate.

Pageheld is becoming Memospine. Your existing notebook, pages, drafts, photographs, locations and chapters move into one book during the update. Your entries keep their original titles.

## Physical book update · build 19

Your journals now have a rounded cloth-covered board, a bound spine and individually layered page edges from the Memospine Blender model. A saved cover appears on the shelf in portrait proportions. Drag across empty cover space to inspect the other side in Studio. The five cover choices are linen, leather, cotton, paper and gingham fabric.

The ivory pages meet in a softly shaded gutter as the cover opens and closes, and the tablet Journal follows its bent sheet during page turns. The chapter index carries through the cover’s color and material. In Studio, stickers, photos and frames follow your finger while you move them. The open Journal stretches nearly edge to edge. The Library keeps its paper backdrop as the book opens and closes. The Android clock and battery area shares the header color. Writing tools remain above the page, and the Today, Library, Moments and Profile controls return when you leave the editor. Photos and handwriting remain editable. The phone keeps its Today screen, single notebook and single-page writing layout. The tablet installer uses version 2.0 with version code 19. [Release verification](PHYSICAL_BOOK_QA.md)

## Tablet edition

Open Library to find your books on three shelves. Swipe sideways or use the arrows to see the next nine books. **New Book** asks for a title, material and color. Tap a book to open it. Long-press its cover, or use **Manage books**, to rename, decorate, move, duplicate its design or delete it. Duplicating a design leaves the original journal entries in their book.

In Book Studio, choose **Front** or **Back**. Select a material and color, add lettering, import a photograph, or add stickers, frames and tape. To frame a photo, select it and choose the Polaroid frame from Photos. You can also import a photo into a selected empty frame. Drag the photo or its taped border to move the whole piece. Both covers share the book’s material and color, and decorations stay on the side you placed them on. Tap a layer to select it. Use the layer controls to adjust its placement, scale, rotation, opacity or stacking order. **Done** saves the design.

Today and Moments show the selected book. Its title appears above the daily journal or map. Enter a different book from Library to change the destination. Writing tools and page navigation are at the top. **Stickers** opens page decoration controls for the current sheet.

## Phone edition

The phone edition opens Today and uses the original notebook navigation. It reads and writes the legacy book. A full-library backup taken on the phone also includes books from a restored tablet library.

## Install, update and back up

For a production update, download the appropriate APK from the official Min's Makes release and choose **Update**. Keep your existing installation. Android requires the original signing identity. Both editions share the same application ID and replace each other when installed on one device.

Before updating, use the Profile screen to export your encrypted notebook and store the file and passphrase separately. After installation, check your familiar chapters, pages and photographs. Use Profile → Import to merge an encrypted backup. Existing entry IDs are kept. New entries retain their book ownership. The full-library format is intended for Memospine 2.0. Keep a separate Pageheld backup if you still need to read it with an older version. The existing 256 MiB uncompressed archive limit applies.

## Known limitations

- During the introductory opening animation, saved journal content appears when the interactive journal takes over. The opening sequence shows blank paper.
- Physical S Pen pressure and palm rejection still need a hands-on pass. The available frame-timing sample exceeded the 16.7 ms budget for sustained 60 FPS.
- Both release APK certificates match their distributed 1.9.2 counterparts. The current tablet has a development-signed installation, so the direct upgrade from the distributed 1.9.2 tablet APK to this exact signed build remains unverified. The database migration and in-place development update were tested. The phone edition ran on the Galaxy Tab; a physical phone was not tested for this release.

## Credits

Memospine uses the bundled Ownglyph Mongmongdays font. The existing font and icon attributions are linked in the repository README. Min's Makes supplied the Book Studio Asset Pack Vol. 01, including original and neutral materials, six stickers, the Polaroid frame and two masking tapes. Assets are rendered locally. User photographs remain in app-private storage.
