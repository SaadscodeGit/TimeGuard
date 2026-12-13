package com.timeguard.app

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

val Context.dataStore by preferencesDataStore(name = "timeguard")

data class TgSettings(
    val intervalMin: Int = 5,
    val customMin: Int = 25,
    val useCustom: Boolean = false,
    val soundEnabled: Boolean = true,      // false = vibration only
    val soundUri: String = "",             // empty = system default alarm
    val volume: Float = 0.8f,
    val vibrate: Boolean = true,
    val vibrationLevel: Int = 1,           // 0 gentle, 1 normal, 2 strong
    val autoStart: Boolean = true,
    val active: Boolean = false
) {
    val effectiveMin: Int get() = (if (useCustom) customMin else intervalMin).coerceIn(1, 240)
}

data class Stats(val reminders: Int = 0, val usageSec: Long = 0, val locks: Int = 0)

/** Live state shared between the service and the UI (same process). */
object ServiceState {
    val running = MutableStateFlow(false)
    val remainingSec = MutableStateFlow(-1)
    val alerting = MutableStateFlow(false)
}

class SettingsStore(private val ctx: Context) {
    private object K {
        val interval = intPreferencesKey("interval")
        val custom = intPreferencesKey("custom")
        val useCustom = booleanPreferencesKey("use_custom")
        val sound = booleanPreferencesKey("sound")
        val soundUri = stringPreferencesKey("sound_uri")
        val volume = floatPreferencesKey("volume")
        val vibrate = booleanPreferencesKey("vibrate")
        val level = intPreferencesKey("vib_level")
        val autoStart = booleanPreferencesKey("auto_start")
        val active = booleanPreferencesKey("active")
        val statDate = stringPreferencesKey("stat_date")
        val reminders = intPreferencesKey("stat_reminders")
        val usage = longPreferencesKey("stat_usage")
        val locks = intPreferencesKey("stat_locks")
    }

    private fun today() = LocalDate.now().toString()

    val settings: Flow<TgSettings> = ctx.dataStore.data.map { p ->
        val d = TgSettings()
        TgSettings(
            intervalMin = p[K.interval] ?: d.intervalMin,
            customMin = p[K.custom] ?: d.customMin,
            useCustom = p[K.useCustom] ?: d.useCustom,
            soundEnabled = p[K.sound] ?: d.soundEnabled,
            soundUri = p[K.soundUri] ?: d.soundUri,
            volume = p[K.volume] ?: d.volume,
            vibrate = p[K.vibrate] ?: d.vibrate,
            vibrationLevel = p[K.level] ?: d.vibrationLevel,
            autoStart = p[K.autoStart] ?: d.autoStart,
            active = p[K.active] ?: d.active
        )
    }

    val stats: Flow<Stats> = ctx.dataStore.data.map { p ->
        if (p[K.statDate] == today()) Stats(p[K.reminders] ?: 0, p[K.usage] ?: 0L, p[K.locks] ?: 0) else Stats()
    }

    /** Saves preferences only; the running/active flag is never touched here. */
    suspend fun save(s: TgSettings) {
        ctx.dataStore.edit { p ->
            p[K.interval] = s.intervalMin
            p[K.custom] = s.customMin
            p[K.useCustom] = s.useCustom
            p[K.sound] = s.soundEnabled
            p[K.soundUri] = s.soundUri
            p[K.volume] = s.volume
            p[K.vibrate] = s.vibrate
            p[K.level] = s.vibrationLevel
            p[K.autoStart] = s.autoStart
        }
    }

    suspend fun setActive(a: Boolean) { ctx.dataStore.edit { it[K.active] = a } }

    suspend fun addStats(reminders: Int = 0, usageSec: Long = 0, locks: Int = 0) {
        ctx.dataStore.edit { p ->
            val t = today()
            if (p[K.statDate] != t) {
                p[K.statDate] = t; p[K.reminders] = 0; p[K.usage] = 0L; p[K.locks] = 0
            }
            p[K.reminders] = (p[K.reminders] ?: 0) + reminders
            p[K.usage] = (p[K.usage] ?: 0L) + usageSec
            p[K.locks] = (p[K.locks] ?: 0) + locks
        }
    }
}
