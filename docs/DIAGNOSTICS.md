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
