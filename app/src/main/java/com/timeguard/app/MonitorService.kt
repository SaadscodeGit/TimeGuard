package com.timeguard.app

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Foreground service that counts ACTIVE (unlocked, screen-on) time.
 * USER_PRESENT starts a fresh session, SCREEN_OFF ends it.
 */
class MonitorService : Service() {

    companion object {
        fun start(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, MonitorService::class.java))
        }
        fun stop(c: Context) {
            c.stopService(Intent(c, MonitorService::class.java))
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
    private var elapsed = 0
    private var pendingUsage = 0
    private var inSession = false
    private var remindedThisSession = false
    private var tick: Job? = null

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
            store.settings.collect { cfg = it; publish() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notifier.foreground(this, "Monitoring your screen time")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifier.ID_SERVICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifier.ID_SERVICE, n)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isUnlockedNow(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        return pm.isInteractive && !km.isKeyguardLocked
    }

    private fun total() = cfg.effectiveMin * 60
    private fun publish() { ServiceState.remainingSec.value = (total() - elapsed).coerceAtLeast(0) }

    private fun beginSession() {
        tick?.cancel()
        elapsed = 0
        remindedThisSession = false
        inSession = true
        publish()
        tick = scope.launch {
            while (isActive) {
                delay(1000)
                elapsed++
                pendingUsage++
                if (elapsed >= total()) {
                    elapsed = 0
                    remind()          // repeats every interval while the phone stays unlocked
                }
                publish()
                if (pendingUsage >= 15) flushUsage()
            }
        }
    }

    private fun endSession() {
        if (!inSession) return
        tick?.cancel()
        inSession = false
        flushUsage()
        if (remindedThisSession) io.launch { store.addStats(locks = 1) }
        remindedThisSession = false
        elapsed = 0
        AlertPlayer.stop(this)
        publish()
    }

    private fun flushUsage() {
        val p = pendingUsage
        pendingUsage = 0
        if (p > 0) io.launch { store.addStats(usageSec = p.toLong()) }
    }

    private fun remind() {
        remindedThisSession = true
        io.launch { store.addStats(reminders = 1) }
        Notifier.reminder(this, MESSAGES.random())
        AlertPlayer.play(this, cfg)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        if (inSession) { tick?.cancel(); flushUsage() }
        AlertPlayer.stop(this)
        ServiceState.running.value = false
        scope.cancel()
        super.onDestroy()
    }
}
