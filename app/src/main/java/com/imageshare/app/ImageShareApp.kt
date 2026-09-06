package com.imageshare.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Application
import android.content.Context
import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox
import dev.tracebox.TraceboxConfiguration
import dev.tracebox.api.public
import com.imageshare.app.work.BatchProcessWorker

class ImageShareApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (isTraceboxHandler()) return
        val started = System.nanoTime()
        Tracebox.install(this, TraceboxConfiguration.Builder()
            .setInitialPolicy(DiagnosticEvents.defaultPolicy)
            .setPersistRequestedProfile(true)
            .setNativeCaptureEnabled(true)
            .build())
        Tracebox.log.performanceEvent(DiagnosticEvents.INSTALL, public(System.nanoTime() - started))
    }

    override fun onCreate() {
        super.onCreate()
        if (isTraceboxHandler()) return
        Tracebox.log.performance(DiagnosticEvents.STARTUP) { initializeApp() }
    }

    private fun isTraceboxHandler(): Boolean = getProcessName().endsWith(":tracebox_handler")

    private fun initializeApp() {
        AppContainer.init(this)
        val channel = NotificationChannel(
            BatchProcessWorker.CHANNEL_ID,
            getString(R.string.batch_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.batch_channel_description)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
