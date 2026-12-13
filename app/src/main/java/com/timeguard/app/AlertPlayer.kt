package com.timeguard.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Plays vibration + optional alarm sound. Everything auto-stops after a timeout. */
object AlertPlayer {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private val autoStop = Runnable { appCtx?.let { stop(it) } }

    private fun vibrator(c: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31)
            c.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    private fun pattern(level: Int) = when (level) {
        0 -> longArrayOf(0, 250, 250, 250, 250)
        2 -> longArrayOf(0, 800, 200, 800, 200, 800, 200)
        else -> longArrayOf(0, 500, 250, 500, 250, 500, 250)
    }

    fun play(ctx: Context, s: TgSettings) {
        val c = ctx.applicationContext
        appCtx = c
        stop(c)
        ServiceState.alerting.value = true
        if (s.vibrate) vibrate(c, s.vibrationLevel, repeat = true)
        if (s.soundEnabled) playSound(c, s.soundUri, s.volume, loop = true)
        handler.postDelayed(autoStop, 20_000)
    }

    fun previewSound(ctx: Context, uri: String, volume: Float) {
        val c = ctx.applicationContext
        appCtx = c
        stop(c)
        playSound(c, uri, volume, loop = false)
        handler.postDelayed(autoStop, 6_000)
    }

    fun previewVibration(ctx: Context, level: Int) = vibrate(ctx.applicationContext, level, repeat = false)

    private fun vibrate(c: Context, level: Int, repeat: Boolean) {
        runCatching {
            val v = vibrator(c)
            if (v.hasVibrator()) {
                // USAGE_ALARM: Android ignores vibration from background apps unless it is alarm-type.
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                @Suppress("DEPRECATION")
                v.vibrate(VibrationEffect.createWaveform(pattern(level), if (repeat) 0 else -1), attrs)
            }
        }
    }

    private fun playSound(c: Context, uriStr: String, volume: Float, loop: Boolean) {
        runCatching {
            val uri: Uri = if (uriStr.isNotBlank()) Uri.parse(uriStr)
            else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(c, uri)
                isLooping = loop
                setVolume(volume, volume)
                prepare()
                start()
            }
        }
    }

    fun stop(ctx: Context) {
        handler.removeCallbacks(autoStop)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator(ctx.applicationContext).cancel() }
        ServiceState.alerting.value = false
    }
}
