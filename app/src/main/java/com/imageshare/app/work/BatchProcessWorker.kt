@file:Suppress("TooManyFunctions", "ReturnCount", "TooGenericExceptionCaught", "InstanceOfCheckForException")
@file:android.annotation.SuppressLint("InlinedApi")

package com.imageshare.app.work

import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.imageshare.app.AppContainer
import com.imageshare.app.R
import com.imageshare.app.data.BatchItemError
import com.imageshare.app.data.BatchManifestEntity
import com.imageshare.app.data.BatchManifestFailureCode
import com.imageshare.app.data.toSourceItem
import com.imageshare.app.processing.BatchOrchestrator
import com.imageshare.app.processing.PresetPipeline
import com.imageshare.feature.preset.AlphaFallback
import com.imageshare.feature.preset.MetadataPolicy
import com.imageshare.feature.preset.OutputFormat
import com.imageshare.feature.preset.Preset
import com.imageshare.feature.preset.ResizeMode
import com.imageshare.core.processing.EncodeError
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.milliseconds

class BatchProcessWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val measurement = Tracebox.log.performanceStart(DiagnosticEvents.WORKER)
        return try {
            if (performWork()) {
                measurement.success()
                Result.success()
            } else {
                measurement.failure()
                Tracebox.log.warn(DiagnosticEvents.WORKER_FAILED)
                Result.failure()
            }
        } catch (error: CancellationException) {
            measurement.cancelled()
            throw error
        } catch (error: Exception) {
            measurement.failure()
            Tracebox.log.error(error, DiagnosticEvents.WORKER_FAILED)
            Result.failure()
        }
    }

    private suspend fun performWork(): Boolean {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return false
        val presetId = inputData.getString(KEY_PRESET_ID) ?: return false
        val presetJson = inputData.getString(KEY_CUSTOM_OVERRIDE_JSON)
        val preset = resolvePreset(presetId)
            ?.withWorkerOverride(presetJson)
            ?: presetFromCompleteWorkerSnapshot(presetId, presetJson)
            ?: return false
        val manifest = AppContainer.batchManifestDao.forJob(jobId)
        if (manifest.isEmpty()) return false

        createChannel()
        setForeground(makeForegroundInfo(completed = 0, total = manifest.size))

        val remaining = manifest.filter { it.state == STATE_PENDING }
        if (remaining.isEmpty()) return true

        return try {
            runBatch(jobId, remaining, preset, manifest.size)
            true
        } catch (error: CancellationException) {
            runNonCancellableCleanup {
                markPendingCancelled(jobId)
            }
            throw error
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun runBatch(
        jobId: String,
        remaining: List<BatchManifestEntity>,
        preset: Preset,
        total: Int,
    ) {
        val sources = remaining.map { it.toSourceItem() }
        val latestProgress = AtomicReference<BatchOrchestrator.BatchProgress?>(null)
        var lastAppliedProgress: BatchOrchestrator.BatchProgress? = null
        try {
            AppContainer.activeBatchOrchestrator.run(
                jobId = jobId,
                sources = sources,
                preset = preset,
                onProgressSnapshot = { latestProgress.set(it) },
            )
                // Keep expensive Room and WorkManager progress updates coalesced, while the snapshot
                // above still records every transition for cancellation cleanup.
                .buffer(Channel.UNLIMITED)
                .onEach { latestProgress.set(it) }
                .sample(PROGRESS_SAMPLE_INTERVAL)
                .collect { progress ->
                    applyProgress(jobId, remaining, total, progress)
                    lastAppliedProgress = progress
                }
        } finally {
            latestProgress.get()
                ?.takeIf { it != lastAppliedProgress }
                ?.let { progress ->
                    runNonCancellableCleanup {
                        applyProgress(jobId, remaining, total, progress)
                    }
                }
        }
    }

    private suspend fun applyProgress(
        jobId: String,
        remaining: List<BatchManifestEntity>,
        total: Int,
        progress: BatchOrchestrator.BatchProgress,
    ) {
        progress.items.forEachIndexed { index, item ->
            val updated = remaining[index].withItemState(item.state)
            if (updated.state != STATE_PENDING) AppContainer.batchManifestDao.update(updated)
        }
        val completed = AppContainer.batchManifestDao.forJob(jobId).count { it.state != STATE_PENDING }
        setProgress(workDataOf(KEY_PROGRESS_COMPLETED to completed, KEY_PROGRESS_TOTAL to total))
        setForeground(makeForegroundInfo(completed, total))
    }

    private suspend fun markPendingCancelled(jobId: String) {
        AppContainer.batchManifestDao.forJob(jobId)
            .filter { it.state == STATE_PENDING }
            .forEach { AppContainer.batchManifestDao.update(it.copy(state = STATE_CANCELLED, updatedAt = now())) }
    }

    private suspend fun resolvePreset(presetId: String): Preset? =
        AppContainer.activePresetRepository.getPreset(presetId)

    private suspend inline fun runNonCancellableCleanup(crossinline block: suspend () -> Unit) {
        withContext(NonCancellable) {
            try {
                block()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Tracebox.log.error(error, DiagnosticEvents.PERSIST_FAILED)
            }
        }
    }

    private fun makeForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        val title = applicationContext.getStringOrFallback(
            R.string.batch_notification_title,
            "Processing images",
        )
        val text = applicationContext.getStringOrFallback(
            R.string.batch_notification_text,
            "Processed $completed of $total images",
            completed,
            total,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total, completed, total == 0)
            .addAction(
                R.drawable.ic_notification,
                applicationContext.getStringOrFallback(R.string.cancel_batch, "Cancel"),
                WorkManager.getInstance(applicationContext).createCancelPendingIntent(id),
            )
            .build()

        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            foregroundServiceType(),
        )
    }

    private fun foregroundServiceType(): Int = foregroundServiceTypeForBatch()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getStringOrFallback(R.string.batch_channel_name, "Batch processing"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = applicationContext.getStringOrFallback(
                R.string.batch_channel_description,
                "Progress for image processing batches.",
            )
        }
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    companion object {
        const val KEY_JOB_ID = "jobId"
        const val KEY_PRESET_ID = "presetId"
        const val KEY_CUSTOM_OVERRIDE_JSON = "customOverrideJson"
        const val KEY_PROGRESS_COMPLETED = "completed"
        const val KEY_PROGRESS_TOTAL = "total"
        const val CHANNEL_ID = "batch_processing"
        const val NOTIFICATION_ID = 1001
        private val PROGRESS_SAMPLE_INTERVAL = 100.milliseconds

        const val STATE_QUEUED = "Queued"
        const val STATE_PENDING = "Pending"
        const val STATE_DONE = "Done"
        const val STATE_FAILED = "Failed"
        const val STATE_CANCELLED = "Cancelled"

        fun uniqueWorkName(jobId: String): String = "batch_$jobId"

        /**
         * A batch has no hard execution-time bound: a single user image can take more than the
         * approximately three minutes allowed for [ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE].
         * Image conversion is media processing, so use the dedicated service type instead of
         * claiming the short-service type.
         *
         * On Android 15+, mediaProcessing is subject to the platform cumulative six-hour-per-24-hour
         * background budget. Batch work is started from the user-initiated processing flow, rather
         * than from a boot/background trigger, so returning the app to the foreground resets that budget.
         */
        internal fun foregroundServiceTypeForBatch(): Int =
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
    }
}

private fun BatchManifestEntity.withItemState(state: BatchOrchestrator.ItemState): BatchManifestEntity = when (state) {
    is BatchOrchestrator.ItemState.Done -> when (val result = state.result) {
        is PresetPipeline.Result.Success -> copy(
            state = BatchProcessWorker.STATE_DONE,
            storedFilePath = result.stored.file.absolutePath,
            outputMimeType = result.stored.mimeType,
            errorCode = null,
            updatedAt = now(),
        )
        is PresetPipeline.Result.Failure -> {
            // PresetPipeline records the failure once; progress snapshots must not duplicate it.
            copy(
                state = BatchProcessWorker.STATE_FAILED,
                errorCode = result.toManifestErrorCode(),
                updatedAt = now(),
            )
        }
    }
    BatchOrchestrator.ItemState.Cancelled -> copy(state = BatchProcessWorker.STATE_CANCELLED, updatedAt = now())
    BatchOrchestrator.ItemState.Pending,
    is BatchOrchestrator.ItemState.Running,
    -> this
}

/**
 * A current worker snapshot contains every conversion setting, so it can safely recover a batch
 * after the original preset has been removed. Older work requests only contain a resize override;
 * those intentionally return null here and retain the historical failure behavior when the preset
 * cannot be resolved.
 */
private fun presetFromCompleteWorkerSnapshot(presetId: String, json: String?): Preset? {
    if (json.isNullOrBlank()) return null
    return runCatching {
        val values = JSONObject(json)
        Preset(
            id = presetId,
            displayName = "Recovered preset",
            format = values.requiredEnumValue("format", OutputFormat.values()),
            resize = values.toSnapshotResizeMode(),
            quality = values.getInt("quality"),
            metadata = values.requiredEnumValue("metadata", MetadataPolicy.values()),
            alphaFallback = values.requiredEnumValue("alphaFallback", AlphaFallback.values()),
            targetSizeBytes = values.snapshotTargetSizeBytes(),
            builtIn = false,
        )
    }.getOrNull()
}

private fun JSONObject.toSnapshotResizeMode(): ResizeMode = when (getString("type")) {
    "Exact" -> ResizeMode.Exact(getInt("width"), getInt("height"))
    "LongEdge" -> ResizeMode.LongEdge(getInt("pixels"))
    "Percentage" -> ResizeMode.Percentage(getInt("pct"))
    "Original" -> ResizeMode.Original
    else -> error("Unknown resize mode")
}

private fun JSONObject.snapshotTargetSizeBytes(): Long? {
    check(has("targetSizeBytes")) { "Missing targetSizeBytes" }
    return if (isNull("targetSizeBytes")) null else getLong("targetSizeBytes")
}

private fun <T : Enum<T>> JSONObject.requiredEnumValue(key: String, entries: Array<T>): T =
    entries.firstOrNull { it.name == getString(key) } ?: error("Invalid $key")
private fun PresetPipeline.Step.toBatchItemError(): BatchItemError = when (this) {
    PresetPipeline.Step.Decoding -> BatchItemError.Decode
    PresetPipeline.Step.Resizing -> BatchItemError.Resize
    PresetPipeline.Step.Encoding -> BatchItemError.Encode
    PresetPipeline.Step.ApplyingMetadata -> BatchItemError.MetadataApply
    PresetPipeline.Step.Storing -> BatchItemError.Store
}

private fun PresetPipeline.Result.Failure.toManifestErrorCode(): String = when (val error = cause) {
    is EncodeError.AlphaConflict -> BatchManifestFailureCode.alphaConflict(error.format)
    else -> step.toBatchItemError().name
}

private fun now(): Long = System.currentTimeMillis()


private fun Context.getStringOrFallback(resId: Int, fallback: String, vararg formatArgs: Any): String =
    runCatching {
        if (formatArgs.isEmpty()) getString(resId) else getString(resId, *formatArgs)
    }.getOrDefault(fallback)
