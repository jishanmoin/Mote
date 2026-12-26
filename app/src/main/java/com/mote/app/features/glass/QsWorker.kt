package com.mote.app.features.glass

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mote.app.core.common.MoteLog
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** One-shot, delayed redraw after a tile opened a system screen. Not periodic. */
class QsRefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        try {
            GlassKind.updateQuickSettings(applicationContext)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            MoteLog.w("Quick Settings refresh failed", e)
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            enqueue(WorkManager.getInstance(context), "mote_qs_refresh_a", 20L)
            enqueue(WorkManager.getInstance(context), "mote_qs_refresh_b", 120L)
        }

        private fun enqueue(wm: WorkManager, name: String, delaySeconds: Long) {
            wm.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, delayedRefresh(delaySeconds))
        }
    }
}

private fun delayedRefresh(delaySeconds: Long): OneTimeWorkRequest {
    return OneTimeWorkRequestBuilder<QsRefreshWorker>()
        .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
        .build()
}
