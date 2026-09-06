package com.imageshare.app.diagnostics

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.imageshare.app.processing.BatchOrchestrator
import com.imageshare.app.processing.PresetPipeline
import com.imageshare.app.processing.PresetPipelineRunner
import com.imageshare.core.io.OutputStore
import com.imageshare.core.io.SourceItem
import com.imageshare.feature.preset.DefaultPresets
import com.imageshare.feature.preset.Preset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProcessingMeasurementsTest {
    private fun source() = SourceItem(Uri.parse("content://private-authority/private-image"),
        "image/jpeg", "private-filename.jpg", 42, 100, 80)

    @Test fun decodeFailureRecordsStageAndImageFailureWithoutSourceIdentity() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = RecordingLogger()
        val result = PresetPipeline(context.contentResolver, OutputStore(context.cacheDir), logger)
            .run(source(), DefaultPresets.SmallFile, "private-job")
        assertTrue(result is PresetPipeline.Result.Failure)
        assertEquals(listOf(listOf("failure"), listOf("failure")), logger.measurements.map { it.outcomes })
        assertEquals(1, logger.errors.size)
        assertFalse(logger.messages.joinToString().contains("private-"))
    }

    @Test fun cancellationDoesNotBecomeHandledError() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logger = RecordingLogger()
        try {
            PresetPipeline(context.contentResolver, OutputStore(context.cacheDir), logger)
                .run(source(), DefaultPresets.SmallFile, "private-job") { throw CancellationException() }
            fail("must propagate cancellation")
        } catch (_: CancellationException) { }
        assertEquals(listOf(listOf("cancelled"), listOf("cancelled")), logger.measurements.map { it.outcomes })
        assertTrue(logger.errors.isEmpty())
    }

    @Test fun batchFailureReturnedAsValueIsNotReportedAsSuccess() = runTest {
        val logger = RecordingLogger()
        val pipeline = object : PresetPipelineRunner {
            override suspend fun run(source: SourceItem, preset: Preset, jobId: String,
                onProgress: (PresetPipeline.Step) -> Unit): PresetPipeline.Result =
                PresetPipeline.Result.Failure(source, IllegalStateException(), PresetPipeline.Step.Encoding)
        }
        BatchOrchestrator(pipeline, StandardTestDispatcher(testScheduler), logger)
            .run("private-job", listOf(source()), DefaultPresets.SmallFile).collect()
        assertEquals(listOf("failure"), logger.measurements.single().outcomes)
        assertTrue(logger.messages.any { it.contains("succeeded=0 failed=1 cancelled=0") })
    }
}
