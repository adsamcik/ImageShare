package com.imageshare.app

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import android.os.SystemClock
import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox
import dev.tracebox.api.generated.GeneratedLogRecord

class SmartShareEndToEndTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun processedShareShowsSmartChooserAndDirectTargetLaunches() {
        val diagnostics = checkNotNull(Tracebox.current())
        val oldPolicy = diagnostics.policy.value
        diagnostics.updatePolicy(DiagnosticEvents.defaultPolicy)
        val began = SystemClock.elapsedRealtimeNanos().toULong()
        var launchedComponent: ComponentName? = null
        var launches = 0
        MainActivity.smartShareLaunchInterceptor = { componentName ->
            launchedComponent = componentName
            launches++
            true
        }
        try {
            runBlocking {
                AppContainer.autoProcessOnShareSettings.setEnabled(true)
                AppContainer.presetRepository.setDefaultPresetId(com.imageshare.feature.preset.DefaultPresets.SmallFile.id)
                AppContainer.batchManifestDao.jobIds().forEach { AppContainer.batchManifestDao.deleteJob(it) }
            }
            val intent = shareIntentFor("smart-share-e2e.jpg")
            val outputDir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "shared-output")
            val before = outputDir.walkTopDown().filter { it.isFile }.map { it.path }.toSet()
            ActivityScenario.launch<MainActivity>(intent).use {
                composeRule.waitUntil(timeoutMillis = 30_000L) {
                    composeRule.onAllNodesWithText("Share with").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithText("Share with").assertIsDisplayed()
                composeRule.waitUntil(timeoutMillis = 5_000L) {
                    composeRule.onAllNodesWithTag("smart-share-all-app-row").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onAllNodes(hasTestTag("smart-share-all-app-row"))[0].performClick()
                composeRule.waitUntil(timeoutMillis = 30_000L) { launchedComponent != null }
                assertTrue("direct target component should be captured", launchedComponent != null)
                assertEquals(1, launches)
                val outputs = outputDir.walkTopDown().filter { it.isFile && it.path !in before }.toList()
                assertEquals("one tap must create exactly one output", 1, outputs.size)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(outputs.single().path, bounds)
                assertTrue(bounds.outWidth in 1..2048 && bounds.outHeight in 1..2048)
                composeRule.waitForIdle()
                val records = approvedLogRecords(diagnostics, "diagnostics-golden.tbdiag")
                    .filter { it.monotonic_time_ns >= began && it.rendered_message.startsWith("imageshare.") }
                val timed = records.filter { it.category == 1u && it.outcome == 1u }
                listOf("imageshare.intake", "imageshare.chooser.query", "imageshare.share.tap_to_output",
                    "imageshare.image.decode", "imageshare.image.resize", "imageshare.image.encode",
                    "imageshare.image.metadata", "imageshare.image.store", "imageshare.batch",
                    "imageshare.share.handoff").forEach { metric ->
                    assertTrue("missing successful measurement: $metric", timed.any { it.rendered_message.split(' ')[0] == metric })
                }
                assertTrue("durations must be measured", timed.all { it.duration_ns > 0uL })
                val messages = records.joinToString { it.rendered_message }
                assertTrue(!messages.contains("smart-share-e2e") && !messages.contains("content://"))
                assertTrue(!messages.contains(checkNotNull(launchedComponent).packageName))
                val imageResult = records.single { it.rendered_message.startsWith("imageshare.image.result ") }
                assertTrue(imageResult.rendered_message.contains("output_bytes=${outputs.single().length()}"))
            }
        } finally {
            MainActivity.smartShareLaunchInterceptor = null
            diagnostics.updatePolicy(oldPolicy)
        }
    }

    private fun shareIntentFor(name: String): Intent {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val imageFile = File(File(targetContext.cacheDir, "shared-output/test-fixtures"), name).apply {
            parentFile?.mkdirs()
            val bitmap = Bitmap.createBitmap(3_000, 2_000, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.BLUE)
            outputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output) }
            bitmap.recycle()
        }
        val uri = FileProvider.getUriForFile(
            targetContext,
            "${targetContext.packageName}.shareprovider",
            imageFile,
        )
        return Intent(Intent.ACTION_SEND)
            .setClassName("com.imageshare.app", "com.imageshare.app.MainActivity")
            .setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
