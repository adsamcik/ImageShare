# Sharing-flow review — 2026-09-06

## Outcome

The default incoming-share path now asks for the destination before encoding. Selecting an app
snapshots its settings, optimizes the images, and forwards the generated files automatically.
Frequent destinations occupy five persistent slots, so ordinary usage does not rearrange them.
Explicit one-tap opt-outs retain the previous manual processing flow.

## Findings and fixes

| Priority | Finding | Resolution |
| --- | --- | --- |
| P1 | Encoding happened before destination selection; per-app optimization would require reprocessing. | Destination selection now precedes encoding. A single tap creates an immutable per-app preset and an explicit outbound intent. |
| P1 | Partially readable intake or partially failed conversion could silently forward fewer images. | Incomplete intake is rejected. Destination-driven conversion requires review when any image fails. Successful output remains available for an explicit partial share. |
| P2 | Three shortcuts were sorted by count and recency, moving after normal selections. | Five persisted slots separate membership from position. Ties retain incumbents; replacements use vacated slots. |
| P2 | Discovery decoded every installed target icon before opening the chooser. | Discovery loads labels only. Visible rows load icons asynchronously; the five shortcuts fit without horizontal scrolling. |
| P2 | Outbound launches were not restricted to a resumed screen; denied launches could crash. | Launches wait for RESUMED. Missing, incompatible, or denied destinations retain the optimized output and expose fallback choices. |
| P2 | Decoded pixel buffers remained allocated until garbage collection between images. | The pipeline recycles decoded/resized bitmaps after encoding, including failure and cancellation paths. |

The main changes are in `MainViewModel`, `PresetSheet`, `SmartShareChooser`, `SharingTargetsRepository`,
`AppShareSettings`, and `PresetPipeline`. The design and configuration precedence are documented in
[the implementation RFC](../RFCs/one-tap-app-sharing.md).

## Configuration and ordering

Common messaging apps receive compatible JPEG defaults with PNG fallback for transparent images.
Google and Samsung Messages use 1280 pixels/quality 75; other recognized messaging apps use
2048 pixels/quality 85. These are ImageShare defaults, not receiver upload-limit guarantees.
They use one encoding pass instead of a byte-target search.

Per-app settings support automatic defaults, following current settings, or a saved preset snapshot.
Metadata can inherit that preset, strip everything, preserve the existing safe EXIF whitelist, or
preserve all supported fields. Explicit review changes take precedence over automatic optimization;
a saved app preset takes precedence over current settings. Privacy choices remain explicit.

Frequency chooses the five members, while saved slots choose their positions. A tie never evicts
an incumbent. Unavailable apps are replaced, activity changes within a package retain its history,
and the full list is alphabetical with one entry per app. Counts increase only after a successful
direct activity launch. When fewer than five destinations exist, the available entries fill the row.

## Validation

- Full JVM regression run: **313 tests passed** — 198 app, 37 core I/O, 45 processing,
  9 preset, and 24 SDK tests. This includes destination selection, app configuration snapshots,
  partial failures, duplicate taps, slot stability, activity changes, and restart recovery.
- Android 12 / API 31 emulator: **17 instrumentation tests passed**. The golden-flow test asserts
  one tap, one direct handoff, one generated output, and resized dimensions. Additional tests cover
  five visible shortcuts, settings editing, safe EXIF removal with the source unchanged, PNG alpha,
  byte-target encoding, URI intake, rotation, and manual alpha-conflict decisions. A final four-case
  chooser/golden-flow run also passed, including one additional test that checks shortcut bounds
  remain identical when a row grows from two to five apps: **18 distinct device test cases passed**.
- Debug app and instrumentation APKs built successfully. Android lint passed with **0 errors**;
  its report contains 60 warnings and one hint, including dependency and resource suggestions.

The API 36.1 emulator became unresponsive in System UI before ImageShare could be installed.
Device validation therefore used the installed API 31 emulator.

## Commits

- `25bd982` — persistent membership and ordering for five sharing slots.
- `49f51ad` — destination-first processing, per-app settings, error handling, and bitmap cleanup.
- `3cdf0f2` — reserve five columns and verify that filling them does not move existing shortcuts.

## Practical limits

- The selected destination still controls contacts, recipients, and final sending.
- The system sharesheet fallback uses current image settings. Its selections are not included in
  ImageShare's local usage counts, and it does not receive per-app optimization before selection.
- After process death, recovered output retains the existing explicit review flow rather than
  automatically launching a destination. Effective encoding presets remain in worker snapshots.
- Metadata preservation is limited to the existing pipeline's supported formats and EXIF tags;
  PNG preservation does not copy source metadata.
- No device latency benchmark or third-party messaging-app delivery test was performed. The speed
  improvements are structural and functionally verified; no percentage or millisecond claim is made.
