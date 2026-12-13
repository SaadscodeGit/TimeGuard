package com.timeguard.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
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

object Notifier {
    const val CH_SERVICE = "tg_service"
    const val CH_ALERT = "tg_alert"
    const val ID_SERVICE = 1
    const val ID_ALERT = 2
    private const val GREEN = 0xFF22C55E.toInt()

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, "Monitoring status", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "Time reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)      // sound & vibration are handled by AlertPlayer
                enableVibration(false)
            }
        )
    }

    private fun openApp(c: Context) = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun foreground(c: Context, text: String): Notification =
        NotificationCompat.Builder(c, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("TIME GUARD")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(GREEN)
            .setContentIntent(openApp(c))
            .build()

    @SuppressLint("MissingPermission")
    fun reminder(c: Context, message: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val stop = PendingIntent.getBroadcast(
            c, 1, Intent(c, StopAlertReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CH_ALERT)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("TIME GUARD — Time is up!")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(GREEN)
            .setAutoCancel(true)
            .setContentIntent(openApp(c))
            .setDeleteIntent(stop)
            .addAction(0, "STOP ALERT", stop)
            .build()
        NotificationManagerCompat.from(c).notify(ID_ALERT, n)
    }
}
