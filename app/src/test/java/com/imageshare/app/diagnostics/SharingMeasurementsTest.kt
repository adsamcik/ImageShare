package com.imageshare.app.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class SharingMeasurementsTest {
    @Test fun separatesChooserFromTapAndCompletesEachOnlyOnce() {
        val logger = RecordingLogger()
        val measurements = SharingMeasurements(logger)
        measurements.requestChooser()
        measurements.chooserReady()
        measurements.chooserReady() // recomposition must not add another sample
        assertEquals(1, logger.measurements.size)
        measurements.selected()
        measurements.outputReady()
        measurements.outputReady()
        measurements.cancel()
        assertEquals(listOf(listOf("success"), listOf("success")), logger.measurements.map { it.outcomes })
    }

    @Test fun replacingOrAbandoningSessionDoesNotLeakTimers() {
        val logger = RecordingLogger()
        val measurements = SharingMeasurements(logger)
        measurements.requestChooser()
        measurements.requestChooser()
        measurements.selected()
        measurements.failed()
        measurements.selected()
        measurements.cancel()
        assertEquals(listOf(listOf("cancelled"), listOf("cancelled"), listOf("failure"), listOf("cancelled")),
            logger.measurements.map { it.outcomes })
    }
}
