package com.imageshare.app.diagnostics

import dev.tracebox.Tracebox
import dev.tracebox.api.PerformanceMeasurement
import dev.tracebox.api.TraceboxLogger

/** ViewModel-owned timers survive rotation. No user think time is included in tap-to-output. */
internal class SharingMeasurements(private val logger: TraceboxLogger = Tracebox.log) {
    private var chooser: PerformanceMeasurement? = null
    private var processing: PerformanceMeasurement? = null

    fun requestChooser() {
        chooser?.cancelled()
        chooser = logger.performanceStart(DiagnosticEvents.CHOOSER)
    }

    fun chooserReady() {
        chooser?.success()
        chooser = null
    }

    fun dismissChooser() {
        chooser?.cancelled()
        chooser = null
    }

    fun selected() {
        dismissChooser()
        processing?.cancelled()
        processing = logger.performanceStart(DiagnosticEvents.TAP_TO_OUTPUT)
    }

    fun outputReady() {
        processing?.success()
        processing = null
    }

    fun failed() {
        processing?.failure()
        processing = null
    }

    fun cancel() {
        dismissChooser()
        processing?.cancelled()
        processing = null
    }
}
