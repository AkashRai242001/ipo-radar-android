package com.iporadar.app

import android.app.Application
import com.iporadar.app.worker.NotificationHelper
import com.iporadar.app.worker.ScanScheduler

class IpoRadarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
        ScanScheduler.ensureScheduledFromPreferences(this)
    }
}
