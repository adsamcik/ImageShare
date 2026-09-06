# One-tap sharing with per-app optimization

Status: Implemented; validation results are recorded below.

## Review findings

The incoming-share path staged files safely but defaulted to manual processing. Even with automatic
processing enabled, it encoded before asking for a destination. That prevented destination-specific
optimization without a second encode. The chooser ranked three targets by frequency and recency,
moving targets after ordinary selections. Discovery also loaded every target icon before showing
any apps. These behaviors conflicted with a fast, predictable sharing flow.

The outbound UI could attempt a launch while stopped, and conversion failures could silently
forward a successful subset. Launch failures handled missing activities but not denied access.
The changes gate automatic launches on a resumed screen, require review of incomplete destination
batches, and retain optimized output when a target becomes unavailable or incompatible.

The review also found that partially unreadable intake could be reduced to only its readable
images. Intake now rejects incomplete input instead of automatically forwarding a subset. Decoded
and resized bitmaps are explicitly recycled after encoding, including failure and cancellation
paths, before metadata I/O and the next image.

## User flow and configuration

1. Receive and stage the shared images into app-private storage.
2. Show destination apps immediately after intake, before any encoding. New installations enable
   this by default; existing explicit opt-outs are retained.
3. A destination tap snapshots its configuration, encodes once, and forwards the generated content
   URIs to that exact activity. No extra confirmation is required in ImageShare.

The destination app still controls recipient selection and sending. Android's system sharesheet
is available through **System share with current settings**. That fallback uses the current preset;
it cannot apply a destination's configuration before the system has selected it.

Each app can use automatic defaults, follow current image settings, or save a complete preset
snapshot, including custom dimensions. Its optional metadata override supports Strip all, Smart
strip (the existing PreserveSafe EXIF whitelist), and Preserve all. Automatic defaults retain the
current preset's privacy policy. Explicit changes made while reviewing the current share override
automatic optimization; a saved app preset takes precedence. Temporary resize overrides are reset
for the next incoming share.

WhatsApp (including Business), Telegram, Signal, Messenger, Viber, LINE, and Discord use JPEG,
2048-pixel long edge, quality 85, and PNG fallback for transparency. Google and Samsung Messages
use 1280 pixels and quality 75. These are conservative ImageShare product defaults, not promises
about receiving-app upload limits. They avoid iterative byte-target searches. Other apps use the
current preset. Users can explicitly choose a byte-target preset when needed.

Settings and usage stay on-device. Per-app settings and usage are excluded from the existing
include-only Android backup rules.

## Stable quick-access slots

Five slots are persisted separately from usage counts. Frequency determines membership; it never
determines display position. Ties favor current members. A newcomer must exceed an incumbent's
count to replace it, and only the vacated slot changes. Unavailable apps are replaced using the
same rule; activity renames within a package retain the slot. New installations seed available
messaging apps, then alphabetically ordered apps. The full list is alphabetical and has one entry
per app. Icons load only for visible rows, independently of discovery. All five columns are
reserved even when fewer apps are available, so filling empty slots does not move existing icons.

Only successfully launched direct targets increase local usage. Android's system sharesheet has
its own ranking; this version does not import its selections into ImageShare's counts. History is
bounded to 50 target records. Large/background batches retain their effective preset through the
existing durable manifest and worker snapshot. Process-death recovery keeps the existing explicit
review of recovered output rather than automatically launching another app.

## Validation

Repository tests cover stable membership and slots, ties, replacement, unavailable apps, restart,
and bounded history. App-setting tests cover messaging defaults, unknown apps, overrides, full
preset snapshots, persistence, reset, and explicit opt-out. ViewModel regression tests cover
destination-before-encoding, late collection, duplicate taps, immutable configuration, retained
output after failed launches, and incomplete batches. Android tests cover all five shortcuts being
visible and an incoming share reaching the selected destination with one tap.

Build, lint, regression, and device results are recorded in the
[review report](../reviews/sharing-flow-2026-09-06.md).

## Android integration references

- [Sending image content and granting URI access](https://developer.android.com/develop/ui/compose/sharing/send)
- [Package visibility for finding compatible activities](https://developer.android.com/training/package-visibility/use-cases)

ImageShare retains the requested custom chooser for stable app positions and pre-encode settings.
The system sharesheet remains available for system-only destinations and contact shortcuts.
