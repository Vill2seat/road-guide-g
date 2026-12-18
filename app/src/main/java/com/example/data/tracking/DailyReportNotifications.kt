package com.example.data.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DailyReportEntity

object DailyReportNotifications {

    const val TRACKING_CHANNEL_ID = "road_guide_tracking_channel"
    const val DAILY_REPORT_CHANNEL_ID = "road_guide_daily_report_channel"

    const val TRACKING_NOTIFICATION_ID = 4101
    const val DAILY_REPORT_NOTIFICATION_BASE_ID = 4200
    const val EXTRA_DAILY_REPORT_DATE_KEY = "extra_daily_report_date_key"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val trackingChannel = NotificationChannel(
            TRACKING_CHANNEL_ID,
            "Фоновый трекинг Road Guide",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Постоянное уведомление автоматической записи перемещений"
            setShowBadge(false)
        }
        manager.createNotificationChannel(trackingChannel)

        val reportChannel = NotificationChannel(
            DAILY_REPORT_CHANNEL_ID,
            "Ежедневный итог дня (22:00)",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Сводка перемещений, поездок и остановок за день в 22:00"
        }
        manager.createNotificationChannel(reportChannel)
    }

    fun buildTrackingForegroundNotification(
        context: Context,
        statusSubtitle: String = "Автоматическая запись перемещений и остановок активна"
    ): Notification {
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, TRACKING_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Road Guide — Трекинг активен")
            .setContentText(statusSubtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showDailyReportNotification(context: Context, report: DailyReportEntity): Boolean {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DAILY_REPORT_DATE_KEY, report.dateKey)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            DAILY_REPORT_NOTIFICATION_BASE_ID + report.dateKey.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Итог дня • ${report.dateKey}"
        val notification = NotificationCompat.Builder(context, DAILY_REPORT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(report.summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(report.summaryText))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(DAILY_REPORT_NOTIFICATION_BASE_ID + (report.dateKey.hashCode() and 0x0FFF), notification)
        return true
    }
}
