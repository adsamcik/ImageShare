package com.imageshare.app.diagnostics

import dev.tracebox.api.CaptureKind
import dev.tracebox.api.LogTemplate
import dev.tracebox.api.TraceboxPolicy

/** Static, payload-free contracts. Never pass a URI, filename, package name or preset name. */
internal object DiagnosticEvents {
    val defaultPolicy = TraceboxPolicy.standard().copy(
        performanceLoggingEnabled = true,
        captures = setOf(CaptureKind.JVM_CRASH, CaptureKind.HANDLED_EXCEPTION,
            CaptureKind.ANR, CaptureKind.OS_EXIT, CaptureKind.NATIVE_CRASH),
    )
    val STARTUP = LogTemplate.of("imageshare.startup initialization")
    val INSTALL = LogTemplate.of("imageshare.startup tracebox_install_ns={}")
}
