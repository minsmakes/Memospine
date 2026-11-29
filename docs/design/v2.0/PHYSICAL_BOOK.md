# Memospine 2.0 physical book candidate

Build 14 introduces the animated book in the production Library, Book Studio and Journal. The public version 2.0 tablet preview used build 13. Both editions retain the Android application ID `app.pageheld`. The earlier build-13 test and signature report describes a different binary.

## Supplied model

The packaged `memospine_book_v01.glb` is 22,776,312 bytes. Its SHA-256 is `d98aed2db666bb401e5e50d145f43a3252710e43700a15ee6b7871e51e5eda7e`. Its default scene, Memospine_Production, contains eight meshes, ten indexed primitives and 238,336 triangles. The second scene is empty. The renderer memory-maps the uncompressed asset from the APK.

| Object | Exported data and use |
| --- | --- |
| Book_Root | Parent of both boards, binding, spine, right text block, turning sheet and ribbon. The left text block inherits the front board transform. |
| Cover_Front and Cover_Back | Rounded boards, each 0.152 × 0.210 × 0.003 model units. Each has its own exterior texture. The back reverses its horizontal UV for readable lettering. |
| Binding and Spine | Flexible meshes with one morph target each. |
| Paper_Stack_Left and Paper_Stack_Right | Ivory face and layered fore-edge primitives. The reader expands sparse glTF morph accessors for the gutter deformation. |
| Page_Turn | A 65 × 41 vertex sheet with 17 position and normal targets. The editor samples a 17 × 5 grid from the mesh by UV. It projects the original Compose page display lists onto the animated sheet. |
| Ribbon_Bookmark | A leaf node with its own drape and flutter tracks. Rendering skips this node. Previously saved cover bands remain editable. |

All primitives carry positions, normals and TEXCOORD_0. The file contains five double-sided metallic-roughness materials with specular and sheen extensions. It contains zero embedded or external image textures. The Android shader uses the exported roughness, specular and sheen roughness for directional lighting. The supplied artwork provides the cloth, leather and paper detail. Cotton and gingham use crops from the Memospine Asset Reference Sheet. These are approximations of the Blender lighting and procedural materials.

## Playback

The seven exported animations have object names. Their eight channels share a sampled 24 fps clock, with 192 samples from 1/24 through 8 seconds. The following inclusive frame ranges come from reading the translation, quaternion and morph weights.

| Frames | Action |
| --- | --- |
| 1–24 | Closed hold |
| 24–88 | Hinge opens, left stack follows and gutter flexes |
| 88–108 | Open hold, with independent ribbon motion |
| 108–168 | One sheet moves from right to left |
| 168–192 | Turned hold |

Closing and backward turning sample the corresponding ranges in reverse. Shelf selection and front-to-back inspection use the application camera. Reduced motion observes the existing preference and Android animation setting.

## Rendering and storage

A dedicated OpenGL ES 3 renderer handles the supplied model. This keeps camera framing, cover UVs and sampled page geometry available to the existing Compose editor without adding a scene graph dependency. A single worker owns the EGL context and GPU resources. Shelf slots share a byte-bounded cache of finished images. The journal background is a static model render. Studio redraws its TextureView on surface, pose or design changes. Closing the last window schedules release of idle GPU resources. The application also releases an unused context when Android reports memory pressure or hides the UI.

Cover textures combine the selected material, tint, rules, elastic band and independently stored decoration layers. Position, crop, scale, rotation, lettering, opacity and stacking order come from the saved cover document. Photos and fonts are loaded from the existing private stores. Composited pixels and model previews are disposable. Ink events, drafts, media and backups continue through the existing editors and persistence paths. This candidate requires no additional database migration beyond the existing 1.9.2-to-Library migration.

## Build 18 cover surfaces and framed photos

Studio previously inserted a fitted photo and the Polaroid as two independent layers. Each had its own hit box, position and history entry. In `CoverDesign.kt` the photo now owns an optional frame asset ID. One layer provides the ID, z-order, center, rotation, width, opacity and crop mode. `BookStudio.kt` attaches a frame to a selected photo or a newly imported photo to a selected frame. The existing Studio hit test and selection outline use the dimensions of the complete piece. Moving, duplicating, deleting and undoing the layer use the same data as saving it.

`Artwork.kt` reads the aperture from the asset catalog. `CoverTexture.kt` clips the source image to the measured four corners and paints the frame, tape and shadow in the same local coordinates. Photo files remain independent editable attachments. `Backup.kt` remaps the photo filename and preserves the frame. Reading an old cover joins the exact adjacent aligned pair that earlier Studio builds generated. If the pair was subsequently separated or independently edited, its saved positions take precedence. No Room migration is required.

The former shader sampled a vertical strip of the decorated front cover for the board edges and spine. Front and back also accepted different underlying materials. `BookGpu.kt` now assigns the two exterior planar faces their own decorated textures. The front and back share an index accessor in the GLB, so the face partition is cached by the position accessor for each board. All remaining board triangles, the flexible binding and the spine sample a clean material texture in local model coordinates. Paper retains the authored page and edge material assignments. Studio resolves the book’s exterior from the saved front material and color and saves both sides together when either control changes. Face artwork remains independently editable.

`PhysicalBook.kt`, `TabletLibrary.kt` and `WritingSpread.kt` pass both designs through the same skin composer. Static previews and real-time Studio use the same binding. The material base is cached independently of the moving artwork. Build 18 uses the supplied GLB and its original camera, geometry and animation tracks.

## Verification

[Writing layout, cover fixes, hardware checks and outstanding acceptance checks](PHYSICAL_BOOK_QA.md)
