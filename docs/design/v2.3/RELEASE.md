# Memospine 2.3 · Natural Writing & Meaningful Memories

Candidate for Android phone and tablet, version 2.3 (22), application ID `app.pageheld`. The production baseline is tag `v2.2`, commit `e3f26c8`, version code 21. Distribution uses two APKs. Public download links continue to point to the last published release throughout acceptance testing.

## Writing

The baseline already processed historical samples, stored page-local pressure-adjusted geometry and rendered wet ink separately from the book. Its default pen accumulated a circle and a quadrilateral per sample in a growing Android Path. Finishing a stroke rebuilt the same geometry for the committed layer. Saving could encode the whole layout on the UI thread.

New active-stylus ballpoint strokes use AndroidX Ink 1.0.0, the stable release checked for this build. The editor uses `ink-authoring`, `ink-brush`, `ink-strokes` and `ink-rendering`. At normal zoom on hardware-accelerated API 33+ sheets, InProgressStrokesView owns the live surface and hands its finished stroke to the committed layer. The Compose input owner supplies sheet-local positions, measured historical samples and the pen pressure response. Android API 34+ MotionPredictor can supply a single transient tail on supported single-pen streams. The editor requests unbuffered stylus dispatch. Zoomed and older surfaces use the incremental Ink renderer. Existing nibs retain their original texture and geometry. Calligraphy can use hardware orientation. The existing controls retain width, color, opacity, pressure response, finger writing, area and whole-stroke erasing, undo, redo and lasso. [AndroidX stable releases](https://developer.android.com/jetpack/androidx/releases/ink) · [Ink API](https://developer.android.com/develop/ui/compose/touch-input/stylus-input/about-ink-api) · [Stylus input guidance](https://developer.android.com/develop/ui/compose/touch-input/stylus-input/advanced-stylus-features)

Layout version 4 identifies new modeled ballpoints and stores measured sample time with normalized coordinates. Predictions have no serialization path. Legacy layout versions 1–3 retain their readers and renderers. Resizing, partial erasure and lasso transforms preserve the new sample times. A pointer move does not write Room or update the book layout.

## Paper, attachments and memory metadata

The existing Mood and Weather tools display the selected emotion, condition and optional Celsius temperature. They use the same illustrations as the picker and entry previews, a constant ivory toolbar background (#FBF4E9), a notebook-colored selection outline and the established phone or tablet toolbar layout. The heading carries the entry date. Showing or hiding metadata preserves toolbar height, writing bounds and pagination. Each entry can hold one primary emotion, optional additional emotions and personal labels. Seventeen illustrated choices use English and Korean labels. The weather and mood editors share a visibility switch. A photo or video can use the original paper frame or no frame. Each print stores its frame style alongside its sheet and placement. Both media types retain the choice through undo, reopening and encrypted backup. The style identifier allows future frame designs.

Room schema 7 extends the existing Page record with observation source, station, time, temperature, additional emotions, visibility, entry zone, optional entry timestamp and modification time. The existing mood, weather, page ID, book ID, creation time and draft flag remain authoritative. Migration 6→7 adds columns. Historical rows keep their stored content and unspecified fields. Newly edited non-daily entries can change their entry date independently of their creation time. The original observation stays with the page until edited or replaced.

The book owns each entry through its existing indexed book ID. A saved edit also updates the book modification timestamp in the same transaction. The encrypted archive carries the book, its entries, per-entry metadata, decorations, attachments and frame styles. Version 3 restores alongside earlier supported archive formats. Shareable book publishing remains future work. The app does not infer emotions or transmit them to a weather provider.

New and reopened drafts checkpoint on the existing serialized journal queue. A checkpoint snapshots the immutable layout, encodes it off the main thread, and writes the entry and place links in one transaction. Explicit discard restores the original draft or removes a newly checkpointed draft. Done finalizes the same page ID. Existing finalized entries retain the explicit Done/discard lifecycle. Moments reads finalized pages from the selected book. The map and saved places keep their linked previews. Journal moments also exposes unlocated entries and can filter by weather or emotion. Hidden metadata is excluded from filter choices and matches.

## Weather

Manual selection and temperature editing work offline. Optional lookup uses Bright Sky's public, keyless DWD observation service. It permits commercial use and currently charges no API fee. The documentation gives no numeric traffic allowance or service-level guarantee. A bounded in-memory cache reuses observations for the same rounded area and UTC hour. Requests use timeouts and do not retry in the background. The provider can be replaced via WeatherProvider. [Bright Sky service and data terms](https://api.brightsky.dev/openapi.json) · [DWD attribution and licence](https://www.dwd.de/EN/service/copyright/copyright_artikel.html) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

Bright Sky receives coordinates rounded to 0.1°, the UTC hour and the usual network connection information. The client accepts observations from qualifying stations within 35 km, including checked fallback sources. The archive begins in 2010 and coverage focuses on Germany. Missing or distant records, forecasts, permission denial and offline requests leave the saved observation alone. Entries more than an hour from the present require a linked place for lookup. A saved manual selection or cleared value survives reopen. The user can explicitly request another observation. The weather editor credits Deutscher Wetterdienst via Bright Sky.

Open-Meteo's free hosted service is for non-commercial use. Its dedicated commercial endpoint needs a subscription and key. MET Norway offers attributed access with identification and caching requirements, and Locationforecast serves forecasts. Neither alternative was enabled. [Open-Meteo commercial pricing](https://open-meteo.com/en/pricing) · [MET Norway service terms](https://api.met.no/doc/TermsOfService) · [Locationforecast](https://api.met.no/weatherapi/locationforecast/2.0/documentation)

## Verification and release

The signed candidate uses source commit [c79e555](https://github.com/minsmakes/Pageheld/commit/c79e5552f3c8aca6e094b9ce95adcfee0077011d). Both release builds passed lint with zero errors and 19 warnings each. The instrumentation runner reported 51 tests for each edition on the Galaxy Tab SM-X900. The suites include conditional fixtures. A separate live-provider test retrieved a historical observation of 4.5 °C in Berlin for 17 November 2025 at 11:00 UTC. [Phone results](verification/phone-tests.txt) · [Tablet results](verification/tablet-tests.txt) · [Live weather check](verification/live-weather.txt)

The layout checks sampled the rendered ivory pixels in both tools before and after selection. On a 350 dp layout and a wide tablet layout, the writing surface had identical pixel bounds and the same text on each sheet with metadata empty, filled or hidden. An independent check on the signed phone APK selected Peaceful, Snowy and −3.5 °C through the actual pickers. After saving and restarting the app, all three values appeared in Moments and again after opening the linked entry. The migration and encrypted-backup tests exercised draft finalization, book membership, metadata visibility and restored attachments. [Tablet toolbar with sample metadata](verification/tablet-metadata.png)

### In-place upgrades

| Edition | Upgrade | Data checked after relaunch |
| --- | --- | --- |
| Tablet, Galaxy Tab SM-X900 | Signed 2.2 → 2.3 on the existing installation | Original install timestamp and all 11 sampled Library labels, including book titles, were preserved. Only label hashes were compared. |
| Phone, Android API 36 emulator | Signed 2.2 → 2.3 on a seeded installation | Original install timestamp and all 14 sampled labels were preserved, including a diary entry written and saved in 2.2. |

Both upgrades used Android's in-place installer. Both APKs have the same application ID and signing certificate as the corresponding v2.2 release. Local installers are under `app/build/outputs/apk/release/v2.3-candidate/` as `Memospine.apk` and `Memospine-Tablet.apk`. [Signing certificate comparisons](verification/signatures.txt) · [Installer SHA-256 checksums](verification/SHA256SUMS.txt)

### Handwriting measurements

The same Galaxy Tab drew 12 injected stylus strokes on a sheet with 160 existing strokes. The test confirmed a final count of 172. Android window frame durations were recorded during input.

| Build | Window frames observed | Median | 95th percentile | Frames over 16.67 ms |
| --- | ---: | ---: | ---: | ---: |
| 2.2 baseline | 455 | 10.06 ms | 13.10 ms | 6 |
| 2.3 candidate | 21 | 13.70 ms | 21.55 ms | 6 |

The new live ink surface updates independently of the app window, so the two rows sample different parts of the drawing work. They cannot establish a change in pen-to-ink latency. Physical latency, sustained 120 Hz handwriting and memory use over a long writing session remain unmeasured.

### Publication status

The signed candidate is installed on the owner's Galaxy Tab for hands-on testing. The owner's observations on rapid and small writing, pressure, tilt, erasing and palm contact on a decorated page are pending. The production tag and public v2.3 release await that check. The current public installers are available on the [v2.2 release page](https://github.com/minsmakes/Pageheld/releases/tag/v2.2).
