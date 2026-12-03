# Memospine changelog

## 2.3 · build 22

- The default stylus ballpoint uses AndroidX Ink, timestamped samples, transient motion prediction on supported devices and a dedicated live rendering surface.
- Books keep entry weather, optional temperature, a primary emotion and additional or custom feelings. The existing Mood and Weather tabs stay ivory and preserve the writing area for every selection. Moments can revisit finalized entries by emotion or weather.
- Choose **Done** to save the entry or **Keep draft** to save an unfinished entry. The Room upgrade and encrypted archive preserve older journal content, placement and handwriting.
- Imported pictures and videos can be displayed with a paper frame or unframed. The frame choice is saved per attachment.
- [Implementation, device checks and release status](docs/design/v2.3/RELEASE.md)

## 2.2 · build 21

- Artwork follows the curved rim of both cover boards. Overhanging photos and frames clip at the physical edge, and the sidewalls keep the selected binding material.
- Encrypted backup import also restores the legacy resume-entry preference.
- The phone and tablet APKs use the same signing certificate as v2.1.

## 2.1 · build 20

- Rotated photos and frames render across the shallow cover groove beside the spine on both faces. Artwork follows the book’s rounded cover boundaries and stays off the spine and paper.
- The phone and tablet installers retain the v2.0 signing identity and application ID.

## 2.0 · build 19 · tablet release

- The ivory pages now meet in a shaded paper fold while the book opens and closes. The exterior spine keeps the selected cover material.
- The tablet APK retains the Pageheld 1.9.2 signing identity. Hardware verification, upgrade coverage and known limitations are in the [release notes](docs/design/v2.0/RELEASE_NOTES.md).

## 2.0 · build 18 · release candidate

- A framed cover photo, its taped border and its shadow share one layer. Move, resize, rotate, reorder or undo them together. The original photo stays in the library backup.
- The binding and rounded board edges use the book’s selected material and color. Each cover keeps its own title and decorations, including when a sticker extends beyond a corner.
- Existing matching photo-and-frame pairs reopen as one layer. Standalone frames and individually positioned legacy artwork retain their saved placements.

## 2.0 · build 17 · tablet release draft

- The Android clock, date and battery indicators share the tablet header’s paper color.
- Opening a diary and returning it to the shelf keep the Library’s paper background throughout the animation.
- The global navigation tabs move out of the way while editing an entry or draft. Back and Done remain beside the writing tools, and the tabs return after leaving the editor.

## 2.0 · build 16 · release candidate

- The open Journal gives both pages more width and height. The phone uses the full writing viewport for one page.
- The tablet navigation follows the reference’s warm paper, olive selected tab and outlined capsules. The writing toolbar sits in a shorter rounded strip above the book.

## 2.0 · build 15 · release candidate

- Opening a book now carries its saved cover color and material through to the chapter index.
- Stickers, photo frames and photographs stay visible during a drag. Releasing the layer saves its position in the current Studio edit, and Undo reverses the whole drag.

## 2.0 · build 14 · release candidate

- Library now shows each saved diary as a portrait book with its own cover on a three-by-three shelf.
- Book Studio uses the Blender model for both covers. Drag empty cover space to rotate the book, or select a layer to move, resize or rotate it.
- Cotton and gingham join the linen, leather and paper cover materials. Both new swatches come from the supplied asset reference sheet.
- Shelf selection, opening, closing and tablet page turns use the model or its sampled geometry. The single-notebook phone layout retains its native editor.
- Existing installations keep their application ID, signing certificate and journal migration path.

[Release notes](docs/design/v2.0/RELEASE_NOTES.md) · [Verification](docs/design/v2.0/PHYSICAL_BOOK_QA.md)
