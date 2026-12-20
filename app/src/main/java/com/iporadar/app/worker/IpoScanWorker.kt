package com.iporadar.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iporadar.app.data.repository.IpoRepository

class IpoScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val isScheduled = inputData.getBoolean(KEY_IS_SCHEDULED, true)
        val repository = IpoRepository(applicationContext)
        val settings = repository.settingsStore.getSettings()

        val outcome = if (isScheduled && !settings.autoScanEnabled) {
            return Result.success()
        } else {
            repository.runScan(notify = true)
        }

        if (outcome.success) {
            outcome.alertsToSend.forEach { ipo ->
                NotificationHelper.notifyIpo(applicationContext, ipo)
            }
        }

        // Always chain the next Mon-Fri 10:30 AM - 2:30 PM IST slot
        if (isScheduled && settings.autoScanEnabled) {
            ScanScheduler.scheduleNext(applicationContext, settings.scanFrequency, replace = true)
        }

        return if (outcome.success) {
            Result.success()
        } else if (isScheduled && runAttemptCount < 2 && (!settings.usePaidSearchGrounding || settings.hasApiKey)) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        const val KEY_IS_SCHEDULED = "is_scheduled"
    }
}
