package com.imageshare.app

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.ViewMatchers.withText
import dev.tracebox.api.*
import dev.tracebox.api.generated.GeneratedLogRecord
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay

/** Test-only decoder for alpha.7's public Standard export format. Never reads private stores. */
internal fun approvedLogRecords(handle: TraceboxHandle, filename: String = "diagnostics-test.tbdiag"): List<GeneratedLogRecord> {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val preparation = runBlocking(Dispatchers.IO) {
        val deadline = SystemClock.elapsedRealtime() + 20_000L
        var result = handle.packages.prepare(PackageRequest.STANDARD)
        while (result is PackagePreparationResult.NotReady && SystemClock.elapsedRealtime() < deadline) {
            delay(100)
            result = handle.packages.prepare(PackageRequest.STANDARD)
        }
        result
    }
    check(preparation is PackagePreparationResult.Ready) {
        "Export not ready: $preparation; health=${handle.health.value}; enabled=${handle.policy.value.enabled}"
    }
    val preview = preparation.preview
    check(preview.disclosure.rawArtifactCount == 0)
    val intent = checkNotNull(handle.packages.approvalIntent(context, preview))
    val approval = ActivityScenario.launchActivityForResult<Activity>(intent).use { scenario ->
        onView(withText("Approve and continue")).perform(scrollTo(), click())
        checkNotNull(ApprovalToken.fromActivityResult(scenario.result.resultData))
    }
    return runBlocking(Dispatchers.IO) {
        val created = handle.packages.create(PackageRequest.STANDARD, approval) as PackageResult.Created
        created.diagnosticPackage.use { diagnosticPackage ->
            checkNotNull(diagnosticPackage.useInputStream { input ->
                // Retain the exact approved synthetic test package for CLI validation on the host.
                val file = File(context.cacheDir, filename)
                file.outputStream().use { output -> input.copyTo(output) }
                ZipInputStream(file.inputStream()).use { zip ->
                    buildList {
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (!entry.name.startsWith("records/") || !entry.name.endsWith(".tbr")) continue
                            val buffer = ByteBuffer.wrap(zip.readBytes()).order(ByteOrder.BIG_ENDIAN)
                            check(buffer.int == 1) // materialized record envelope
                            if (buffer.int != 9) continue // generated LogRecord event id
                            buffer.position(32)
                            buffer.order(ByteOrder.LITTLE_ENDIAN) // generated payload (envelope is big-endian)
                            val level = buffer.int.toUInt()
                            val category = buffer.int.toUInt()
                            val fingerprint = buffer.long.toULong()
                            val message = ByteArray(buffer.short.toInt() and 0xffff).also { buffer.get(it) }.toString(Charsets.UTF_8)
                            add(GeneratedLogRecord(level, category, fingerprint, message, buffer.int.toUInt(),
                                buffer.long.toULong(), buffer.long.toULong(), buffer.int.toUInt()))
                            check(!buffer.hasRemaining())
                        }
                    }
                }
            })
        }
    }
}
