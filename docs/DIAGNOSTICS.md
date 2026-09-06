# Local diagnostics and performance

ImageShare integrates the immutable `io.github.tracebox` **0.1.0-alpha.7** release:
managed runtime, native capture (for native image codecs), and the Compose diagnostics UI.
Open the main screen overflow menu → **Diagnostics**. Recording and performance
measurements are enabled on a fresh install; user policy changes persist across restarts.
The screen provides independent timing controls, source controls, deletion and reviewed
save/share of a `.tbdiag` package. There is no uploader or INTERNET permission.

## Build prerequisites

Use JDK 21, the checked-in Gradle 9.6.1 wrapper, AGP 9.3.2 and compile SDK 37.
Target SDK remains 36 and the app minimum remains 29. Built-in Kotlin replaces
the old Android Kotlin plugin. Tracebox requires Java NIO desugaring; it is enabled
in the app. Baseline Profile plugin 1.5.0-rc02 supports the AGP 9 DSL; benchmark
libraries remain at stable 1.4.1.

The authenticated repository is restricted exclusively to `io.github.tracebox`:
`https://maven.pkg.github.com/adsamcik/tracebox`. Supply `gpr.user` and `gpr.key`
in your untracked user Gradle properties, or `GITHUB_ACTOR` and
`TRACEBOX_PACKAGES_TOKEN` (fallback: `GITHUB_TOKEN`) in the environment. Use a
classic token with `read:packages` access; never put credentials in the checkout.
CI expects the repository secret `TRACEBOX_PACKAGES_TOKEN`. Fork PRs without that
secret cannot fetch these authenticated packages from a clean cache.

No Maven Local or sibling source checkout is used by the application build.

## Privacy and lifecycle

Tracebox installs during Application attachment before app initialization. Its
private `:tracebox_handler` process skips ImageShare initialization entirely.
Performance logs use static templates and explicitly public primitives/enums.
No source/job identifiers, content, URIs, filenames, preset names or destination
package names are logged. Exception messages are excluded by Tracebox; handled
failures use its throwable overload to preserve stack identity.

Recording is bounded by Tracebox storage quotas. Measurements are emitted at
operation boundaries, never by a polling loop. Timings use monotonic clocks and
distinguish success, failure and cancellation. The independent performance gate
and minimum-duration policy apply at runtime. The existing include-only Android
backup rules exclude diagnostics and native crash artifacts.
Standard `.tbdiag` exports exclude raw crash artifacts and disclose that omission.

## Measurements

| Metric | Boundary / interpretation |
| --- | --- |
| `imageshare.startup` | App initialization; separate instantaneous `tracebox_install_ns` observation records installation cost. |
| `imageshare.intake` | Copy and resolve the requested incoming items; partial intake is a failure, with requested/staged counts. |
| `imageshare.chooser.query` | Package discovery and label loading, including compatibility recheck before handoff. |
| `imageshare.chooser.ready` | Requesting the pre-processing chooser through the next Compose frame with app and shortcut data. This excludes earlier intake and does not claim every icon has rendered. |
| `imageshare.chooser.icon` | Each visible icon load. No app identity is recorded. |
| `imageshare.share.configuration` | Resolve global/per-app settings after a tap. |
| `imageshare.share.tap_to_output` | Destination tap through output-intent preparation, including configuration, processing and manifest persistence. User choice time is excluded; background suspension is included. |
| `imageshare.image` | One conversion; includes format, metadata policy, quality and whether byte-target search is enabled. |
| `imageshare.image.decode/resize/encode/metadata/store` | Individual pipeline stages shared by foreground and background batches. |
| `imageshare.image.result` | Instantaneous input/output bytes, output dimensions and actual format; unknown input size is -1. |
| `imageshare.batch` | A collected processing batch. Any failed image makes this measurement a failure. |
| `imageshare.batch.result` | Successful, failed and cancelled item counts; emitted once per batch. |
| `imageshare.batch.worker` | Worker setup, processing and persistence. Success means the worker finished; consult batch/item outcomes for conversion failures. |
| `imageshare.share.handoff` | Compatibility resolution and Android launch request, labelled only system/direct. Success is intent handoff, not receiver readiness or message delivery. |
| `imageshare.transform` | An accepted Transform API request, including its local cache lookup. |

Handled intake, configuration, processing, persistence, worker and handoff failures
record sanitized context and a throwable stack. Cancellation never records a handled
exception. Cross-lifecycle timers are held by the ViewModel, closed on replacement or
abandonment, and completed at most once. They deliberately do not survive process
death: a restored batch provides worker/stage samples, not a fabricated tap duration.

## Reading a performance report

Use the CLI from the matching Tracebox release to validate/decode an explicitly
exported package, then run the dependency-free report tool:

```text
tbdiag validate imageshare.tbdiag
tbdiag decode imageshare.tbdiag > decoded.jsonl
python tools/diagnostics/summarize.py decoded.jsonl
```

The JSON summary groups each metric into success/failure/cancellation counts and
successful-duration p50/p95/max in milliseconds (nearest-rank percentiles). It
excludes instantaneous observations and failed/cancelled durations from the latency
percentiles. Inspect the decoded `imageshare.image.result` and configuration records
for compression tradeoffs; use the Tracebox records for exception investigation.

Compare repeated representative workloads on the same device and release build,
with matching image counts, sizes and configuration. Start with intake, chooser and
tap-to-output; use stage timings to locate a regression. These are bounded local
samples, not population analytics. Rotation, storage limits and any enabled minimum
duration threshold censor the sample; thresholded p95 values are not whole-workload
percentiles. No universal latency budget or performance improvement is claimed.

The decoder already honors requested dimensions, so its timing includes that
work; `resize` can legitimately be very short when no additional resize is needed.

Keep reports outside source control (for example under `build/diagnostics`). Release
CI retains the R8 mapping as a diagnostic-symbol artifact; preserve the mapping and
matching native build symbols for each shipped APK when investigating native or
obfuscated crashes.

## Verification (2026-09-06)

- 318 JVM tests passed: app 203, core I/O 37, processing 45, presets 9, SDK 24.
- Four Python report tests passed, covering outcome separation, percentiles,
  instantaneous-event exclusion and malformed input.
- Thirteen distinct Android 12/API 31 device checks passed across targeted runs:
  one-tap handoff plus its exact approved diagnostic records, recording/threshold
  gates, sanitized failure records, diagnostics navigation, stable shortcuts,
  image output, transparency and smart stripping.
- Debug APK, instrumentation APK and minified release APK build successfully.
  Debug lint reports zero errors, 45 warnings and one hint. Remaining warnings
  include dependency/resource suggestions; this is not a warning-free build.
- The minified release was signed with the development key solely for emulator
  smoke testing. Startup, the separate native handler, Diagnostics readiness and
  persisted controls after restart were verified. No production signing or
  publication was performed.
- The Tracebox CLI validated a real 27-entry synthetic golden-flow export, and the
  report tool produced its timing summary. These instrumented emulator samples
  prove measurement availability, not production latency or instrumentation overhead.

Local builds used the existing authenticated-artifact Gradle cache. A clean CI
build still requires the `TRACEBOX_PACKAGES_TOKEN` repository secret described
above; that secret was absent when checked. Native/JVM crash and ANR capture are
provided by Tracebox; destructive fatal/ANR fault injection was not repeated here.
