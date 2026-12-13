package com.timeguard.app

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Foreground service that counts ACTIVE (unlocked, screen-on) time.
 * Timing is wall-clock based (SystemClock.elapsedRealtime) with an exact-alarm backup,
 * so reminders arrive on time even when other apps are busy or the process is throttled.
 */
class MonitorService : Service() {

    companion object {
        const val ACTION_CHECK = "com.timeguard.app.CHECK"
        fun start(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, MonitorService::class.java))
        }
        fun stop(c: Context) {
            c.stopService(Intent(c, MonitorService::class.java))
        }
        fun poke(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, MonitorService::class.java).setAction(ACTION_CHECK))
        }
        private val MESSAGES = listOf(
            "Time is up! You've been using your phone for too long. Put your phone down and spend your time on something meaningful.",
            "Stop scrolling. Your time is valuable. Do something productive!",
            "Take a break from your screen. Make your time count."
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: SettingsStore
    private var cfg = TgSettings()
    private var inSession = false
    private var remindedThisSession = false
    private var periodStart = 0L          // elapsedRealtime when the current countdown began
    private var lastAccount = 0L
    private var pendingUsageMs = 0L
    private var tick: Job? = null

    private fun total() = cfg.effectiveMin * 60
    private val deadline: Long get() = periodStart + total() * 1000L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> beginSession()
                Intent.ACTION_SCREEN_OFF -> endSession()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(applicationContext)
        Notifier.ensureChannels(this)
        ServiceState.running.value = true
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        scope.launch {
            cfg = store.settings.first()
            publish()
            if (isUnlockedNow()) beginSession()
            store.settings.collect {
                cfg = it
                if (inSession) scheduleAlarm()
                publish()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notifier.foreground(this, "Monitoring your screen time")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifier.ID_SERVICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifier.ID_SERVICE, n)
        }
        if (intent?.action == ACTION_CHECK) checkDue()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isUnlockedNow(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        return pm.isInteractive && !km.isKeyguardLocked
    }

    private fun publish() {
        val left = if (inSession) deadline - SystemClock.elapsedRealtime() else total() * 1000L
        ServiceState.remainingSec.value = ((left + 999) / 1000).toInt().coerceAtLeast(0)
    }

    private fun beginSession() {
        tick?.cancel()
        val now = SystemClock.elapsedRealtime()
        periodStart = now
        lastAccount = now
        remindedThisSession = false
        inSession = true
        scheduleAlarm()
        publish()
        tick = scope.launch {
            while (isActive) {
                val left = deadline - SystemClock.elapsedRealtime()
                delay(left.coerceIn(20L, 1000L))   // wakes exactly at the deadline
                accountUsage()
                checkDue()
                publish()
            }
        }
    }

    private fun endSession() {
        if (!inSession) return
        tick?.cancel()
        accountUsage()
        inSession = false
        cancelAlarm()
        flushUsage()
        if (remindedThisSession) io.launch { store.addStats(locks = 1) }
        remindedThisSession = false
        AlertPlayer.stop(this)
        publish()
    }

    /** Idempotent: called by the timer loop, the alarm backup and ACTION_CHECK. */
    private fun checkDue() {
        if (!inSession) return
        val now = SystemClock.elapsedRealtime()
        if (now < deadline) return
        periodStart = if (now - deadline < 5000) deadline else now
        remind()
        scheduleAlarm()
        publish()
    }

    private fun accountUsage() {
        val now = SystemClock.elapsedRealtime()
        if (inSession) pendingUsageMs += now - lastAccount
        lastAccount = now
        if (pendingUsageMs >= 15_000) flushUsage()
    }

    private fun flushUsage() {
        val sec = pendingUsageMs / 1000
        pendingUsageMs -= sec * 1000
        if (sec > 0) io.launch { store.addStats(usageSec = sec) }
    }

    private fun alarmIntent() = PendingIntent.getBroadcast(
        this, 7, Intent(this, AlarmReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun scheduleAlarm() {
        runCatching {
            val am = getSystemService(AlarmManager::class.java)
            val at = deadline
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent())
            else
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent())
        }
    }

    private fun cancelAlarm() {
        runCatching { getSystemService(AlarmManager::class.java).cancel(alarmIntent()) }
    }

    private fun remind() {
        remindedThisSession = true
        io.launch { store.addStats(reminders = 1) }
        Notifier.reminder(this, MESSAGES.random())
        AlertPlayer.play(this, cfg)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        if (inSession) { tick?.cancel(); accountUsage(); flushUsage() }
        cancelAlarm()
        AlertPlayer.stop(this)
        ServiceState.running.value = false
        scope.cancel()
        super.onDestroy()
    }
}
