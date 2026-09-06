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
    val INTAKE = LogTemplate.of("imageshare.intake count={}")
    val INTAKE_PARTIAL = LogTemplate.of("imageshare.intake.incomplete requested={} staged={}")
    val INTAKE_FAILED = LogTemplate.of("imageshare.intake.failed")
    val CHOOSER = LogTemplate.of("imageshare.chooser.ready")
    val TARGET_QUERY = LogTemplate.of("imageshare.chooser.query")
    val ICON = LogTemplate.of("imageshare.chooser.icon")
    val TAP_TO_OUTPUT = LogTemplate.of("imageshare.share.tap_to_output")
    val CONFIGURATION = LogTemplate.of("imageshare.share.configuration")
    val HANDOFF = LogTemplate.of("imageshare.share.handoff system={}")
    val HANDOFF_FAILED = LogTemplate.of("imageshare.share.handoff_failed")
    val CONFIGURATION_FAILED = LogTemplate.of("imageshare.share.configuration_failed")
    val PERSIST_FAILED = LogTemplate.of("imageshare.batch.persistence_failed")
    val WORKER_FAILED = LogTemplate.of("imageshare.batch.worker_failed")
    val WORKER = LogTemplate.of("imageshare.batch.worker")
    val BATCH = LogTemplate.of("imageshare.batch count={}")
    val BATCH_RESULT = LogTemplate.of("imageshare.batch.result succeeded={} failed={} cancelled={}")
    val IMAGE = LogTemplate.of("imageshare.image format={} metadata={} target_bytes={} quality={}")
    val IMAGE_RESULT = LogTemplate.of("imageshare.image.result input_bytes={} output_bytes={} width={} height={} format={}")
    val DECODE = LogTemplate.of("imageshare.image.decode")
    val RESIZE = LogTemplate.of("imageshare.image.resize")
    val ENCODE = LogTemplate.of("imageshare.image.encode")
    val METADATA = LogTemplate.of("imageshare.image.metadata")
    val STORE = LogTemplate.of("imageshare.image.store")
    val IMAGE_FAILED = LogTemplate.of("imageshare.image.failed stage={}")
    val TRANSFORM = LogTemplate.of("imageshare.transform")
    val TRANSFORM_FAILED = LogTemplate.of("imageshare.transform.failed")
}
