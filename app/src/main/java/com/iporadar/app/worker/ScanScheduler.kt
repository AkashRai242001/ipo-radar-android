package com.iporadar.app.worker

import android.content.Context
import androidx.work.*
import com.iporadar.app.data.local.SettingsStore
import com.iporadar.app.domain.ScanFrequency
import com.iporadar.app.domain.ScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object ScanScheduler {
    const val UNIQUE_SCHEDULED_WORK = "ipo_radar_scheduled_scan"
    const val UNIQUE_MANUAL_WORK = "ipo_radar_manual_scan"

    fun ensureScheduledFromPreferences(context: Context) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val settings = runCatching { SettingsStore(appCtx).getSettings() }.getOrNull() ?: return@launch
            if (settings.autoScanEnabled) {
                scheduleNext(appCtx, settings.scanFrequency, replace = false)
            } else {
                cancelScheduled(appCtx)
            }
        }
    }

    fun scheduleNext(
        context: Context,
        frequency: ScanFrequency,
        replace: Boolean = true
    ) {
        val delayMs = ScheduleCalculator.delayMillisUntilNextRun(frequency = frequency)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<IpoScanWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setInputData(workDataOf(IpoScanWorker.KEY_IS_SCHEDULED to true))
            .build()

        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_SCHEDULED_WORK, policy, request)
    }

    fun cancelScheduled(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(UNIQUE_SCHEDULED_WORK)
    }

    fun triggerManualScan(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<IpoScanWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(IpoScanWorker.KEY_IS_SCHEDULED to false))
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_MANUAL_WORK, ExistingWorkPolicy.REPLACE, request)
    }
}
