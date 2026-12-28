package com.imageshare.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.net.Uri
import com.imageshare.app.processing.PresetPipeline
import com.imageshare.core.io.OutputStore
import com.imageshare.core.io.SourceItem
import com.imageshare.feature.preset.DefaultPresets
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox
import dev.tracebox.api.LogTemplate
import dev.tracebox.api.generated.GeneratedLogRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TraceboxIntegrationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun recordingGateAndThresholdAreRespectedByInstalledRuntime() {
        val handle = checkNotNull(Tracebox.current())
        val original = handle.policy.value
        val began = SystemClock.elapsedRealtimeNanos().toULong()
        try {
            handle.updatePolicy(DiagnosticEvents.defaultPolicy.copy(performanceLoggingEnabled = false))
            Tracebox.log.performance(DISABLED) { }
            handle.updatePolicy(DiagnosticEvents.defaultPolicy.copy(minimumPerformanceDurationNanos = Long.MAX_VALUE))
            Tracebox.log.performance(THRESHOLD) { }
            handle.updatePolicy(DiagnosticEvents.defaultPolicy)
            Tracebox.log.performance(ENABLED) { }
            val logs = approvedLogRecords(handle)
                .filter { it.monotonic_time_ns >= began }.map { it.rendered_message }
            assertTrue(logs.contains(ENABLED.value))
            assertFalse(logs.contains(DISABLED.value))
            assertFalse(logs.contains(THRESHOLD.value))
        } finally { handle.updatePolicy(original) }
    }

    @Test fun diagnosticsAreReachableAndAppHasNoNetworkPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("More options").performClick()
            compose.onNodeWithText("Diagnostics").performClick()
            compose.onNodeWithText("Review and share diagnostics").assertIsDisplayed()
            compose.onNodeWithText("You will review what is included before anything leaves this device.").assertIsDisplayed()
            scenario.recreate()
            compose.onNodeWithText("Review and share diagnostics").assertIsDisplayed()
        }
    }

    @Test fun failedConversionRecordsFailureAndSanitizedContext() {
        val handle = checkNotNull(Tracebox.current())
        val original = handle.policy.value
        val began = SystemClock.elapsedRealtimeNanos().toULong()
        try {
            handle.updatePolicy(DiagnosticEvents.defaultPolicy)
            val context = ApplicationProvider.getApplicationContext<Context>()
            val result = runBlocking(Dispatchers.IO) {
                PresetPipeline(context.contentResolver, OutputStore(context.cacheDir)).run(
                    SourceItem(Uri.parse("content://private-test/missing"), "image/jpeg", "private-test.jpg", 10, 100, 100),
                    DefaultPresets.SmallFile, "private-test-job")
            }
            assertTrue(result is PresetPipeline.Result.Failure)
            val records = approvedLogRecords(handle).filter { it.monotonic_time_ns >= began }
            assertTrue(records.any { it.rendered_message == "imageshare.image.decode" && it.outcome == 2u })
            assertTrue(records.any { it.rendered_message == "imageshare.image.failed stage=decode" })
            assertTrue(records.none { it.rendered_message.contains("private-test") })
        } finally { handle.updatePolicy(original) }
    }

    private companion object {
        val ENABLED = LogTemplate.of("imageshare.test.enabled")
        val DISABLED = LogTemplate.of("imageshare.test.disabled")
        val THRESHOLD = LogTemplate.of("imageshare.test.threshold")
    }
}
