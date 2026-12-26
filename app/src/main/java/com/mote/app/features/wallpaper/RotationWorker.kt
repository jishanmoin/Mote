package com.mote.app.features.wallpaper

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mote.app.core.preferences.RotationConfig
import java.util.concurrent.TimeUnit

class RotationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WallpaperRotation.rotateOnce(applicationContext)
        return Result.success()
    }
}

/** Automatic rotation uses WorkManager (minimum interval 15 minutes) and skips runs on low battery. */
object RotationScheduler {
    private const val WORK_NAME = "mote_wallpaper_rotation"

    fun apply(context: Context, config: RotationConfig) {
        val wm = WorkManager.getInstance(context)
        if (!config.enabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<RotationWorker>(config.intervalMinutes.coerceAtLeast(15L), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
