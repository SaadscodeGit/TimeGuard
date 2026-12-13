package com.timeguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Restores monitoring after reboot or app update if it was active. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val s = SettingsStore(app).settings.first()
                if (s.active && s.autoStart) MonitorService.start(app)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

class StopAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlertPlayer.stop(context)
        NotificationManagerCompat.from(context).cancel(Notifier.ID_ALERT)
    }
}

/** Backup trigger: wakes the service at the exact deadline even if its timer loop was delayed. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (ServiceState.running.value) runCatching { MonitorService.poke(context) }
    }
}
