package com.iporadar.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.iporadar.app.MainActivity
import com.iporadar.app.R
import com.iporadar.app.domain.ScoredIpo

object NotificationHelper {
    const val CHANNEL_ID = "ipo_alerts_channel"
    const val EXTRA_IPO_ID = "extra_ipo_id"
    const val SAMPLE_TEST_ID = "__sample_mahacoal__"

    fun createChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notifyIpo(context: Context, ipo: ScoredIpo, isSample: Boolean = false) {
        if (!hasPermission(context)) return
        createChannel(context)

        val targetId = if (isSample) SAMPLE_TEST_ID else ipo.id
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_IPO_ID, targetId)
        }
        val reqCode = targetId.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "${ipo.input.name} — ${ipo.displayVerdict} (${ipo.breakdown.totalScore}/100)"
        val shortReason = ipo.headlineReason
        val bigText = buildString {
            append(ipo.headlineReason)
            if (ipo.whyBullets.isNotEmpty()) {
                append("\n\n")
                ipo.whyBullets.take(3).forEachIndexed { idx, line ->
                    if (idx > 0) append("\n")
                    append("• ").append(line)
                }
            }
            if (ipo.input.closeDate.isNotBlank()) {
                append("\n\nCloses: ${ipo.input.closeDate} · Tap for full verdict")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_radar)
            .setContentTitle(title)
            .setContentText(shortReason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(reqCode, notification)
        }
    }
}
