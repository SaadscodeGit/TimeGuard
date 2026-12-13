package com.timeguard.app

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat

val TgBlack = Color(0xFF0B0B0B)
val TgGray = Color(0xFF171717)
val TgLight = Color(0xFFBDBDBD)
val TgGreen = Color(0xFF22C55E)
private val TgBorder = Color(0xFF333333)

@Composable
fun TimeGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = TgGreen, onPrimary = Color.White,
            background = TgBlack, onBackground = Color.White,
            surface = TgGray, onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun TgText(
    t: String, size: Int = 16, weight: FontWeight = FontWeight.Normal, color: Color = Color.White,
    modifier: Modifier = Modifier, align: TextAlign? = null, spacing: Int = 0
) = Text(t, color = color, fontSize = size.sp, fontWeight = weight, modifier = modifier, textAlign = align, letterSpacing = spacing.sp)

@Composable
fun TgButton(text: String, modifier: Modifier = Modifier, fill: Color = TgGreen, outlined: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(shape)
            .background(if (outlined) Color.Transparent else fill)
            .border(1.dp, if (outlined) TgBorder else fill, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { TgText(text, 16, FontWeight.Bold, spacing = 2) }
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.clip(shape).background(if (selected) TgGreen else TgBlack)
            .border(1.dp, if (selected) TgGreen else TgBorder, shape)
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { TgText(text, 14, FontWeight.SemiBold) }
}

@Composable
fun Card(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(TgGray).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (title != null) TgText(title, 13, FontWeight.Bold, TgLight, spacing = 2)
        content()
    }
}

fun fmtClock(sec: Int) = "%02d:%02d".format(sec / 60, sec % 60)
fun fmtDur(sec: Long) = if (sec >= 3600) "${sec / 3600}h %02dm".format((sec % 3600) / 60) else "${sec / 60} min"

@Composable
fun HomeScreen(
    s: TgSettings, stats: Stats, running: Boolean,
    onStart: () -> Unit, onStop: () -> Unit, onSettings: () -> Unit
) {
    val remaining by ServiceState.remainingSec.collectAsState()
    val shown = if (running && remaining >= 0) remaining else s.effectiveMin * 60
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Image(painterResource(R.drawable.ic_logo), contentDescription = "TIME GUARD logo", modifier = Modifier.size(width = 64.dp, height = 77.dp))
        TgText("TIME GUARD", 28, FontWeight.Bold, spacing = 5)
        TgText("Take Control of Your Time.", 14, color = TgLight)

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (running) TgGreen else TgLight))
            TgText("CURRENT STATUS: " + if (running) "ACTIVE" else "STOPPED", 13, FontWeight.Bold, spacing = 1)
        }

        Card {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TgText("Next Reminder In:", 14, color = TgLight)
                TgText(fmtClock(shown), 68, FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                TgText("Reminder Interval: ${s.effectiveMin} Minutes", 14, color = TgLight)
            }
        }

        TgButton("START", onClick = onStart)
        TgButton("STOP", fill = TgGray, outlined = true, onClick = onStop)
        TgButton("SETTINGS", fill = TgGray, outlined = true, onClick = onSettings)

        Card("TODAY") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("${stats.reminders}", "Reminders")
                Stat(fmtDur(stats.usageSec), "Active time")
                Stat("${stats.locks}", "Locked after reminder")
            }
        }
        TgText("All data stays on your device.", 12, color = TgLight)
        TgText("Version 1.3", 11, color = TgLight)
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        TgText(value, 22, FontWeight.Bold, color = TgGreen)
        TgText(label, 11, color = TgLight, align = TextAlign.Center)
    }
}

private fun ringtoneTitle(c: Context, uri: String): String = runCatching {
    val u = if (uri.isBlank()) RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) else Uri.parse(uri)
    RingtoneManager.getRingtone(c, u).getTitle(c)
}.getOrDefault("Default alarm")

@Composable
fun SettingsScreen(initial: TgSettings, onSave: (TgSettings) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var d by remember { mutableStateOf(initial) }
    var customText by remember { mutableStateOf(initial.customMin.toString()) }
    val alerting by ServiceState.alerting.collectAsState()
    var previewing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val u = r.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (r.resultCode == android.app.Activity.RESULT_OK) d = d.copy(soundUri = u?.toString() ?: "")
    }

    DisposableEffect(Unit) { onDispose { AlertPlayer.stop(ctx) } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(TgGray).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                TgText("←", 20, FontWeight.Bold)
            }
            TgText("SETTINGS", 22, FontWeight.Bold, spacing = 3)
        }

        Card("REMINDER INTERVAL") {
            listOf(listOf(2, 5, 10), listOf(15, 20, 30)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { m ->
                        Chip("$m min", !d.useCustom && d.intervalMin == m, Modifier.weight(1f)) {
                            d = d.copy(intervalMin = m, useCustom = false)
                        }
                    }
                }
            }
            Chip("Custom", d.useCustom, Modifier.fillMaxWidth()) { d = d.copy(useCustom = true) }
            if (d.useCustom) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { v ->
                        customText = v.filter { it.isDigit() }.take(3)
                        customText.toIntOrNull()?.let { d = d.copy(customMin = it.coerceIn(1, 240)) }
                    },
                    label = { Text("Minutes (1–240)", color = TgLight) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = TgGreen, unfocusedBorderColor = TgBorder, cursorColor = TgGreen
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Card("ALERT MODE") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Vibration only", !d.soundEnabled, Modifier.weight(1f)) { d = d.copy(soundEnabled = false) }
                Chip("Vibration + Sound", d.soundEnabled, Modifier.weight(1f)) { d = d.copy(soundEnabled = true) }
            }
        }

        if (d.soundEnabled) {
            Card("SOUND") {
                TgText("Ringtone: " + ringtoneTitle(ctx, d.soundUri), 14, color = TgLight)
                TgButton("CHOOSE RINGTONE", fill = TgGray, outlined = true) {
                    val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Reminder sound")
                        if (d.soundUri.isNotBlank()) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(d.soundUri))
                    }
                    picker.launch(i)
                }
                TgButton(if (previewing) "STOP PREVIEW" else "PREVIEW SOUND", fill = TgGray, outlined = true) {
                    if (previewing) { AlertPlayer.stop(ctx); previewing = false }
                    else { AlertPlayer.previewSound(ctx, d.soundUri, d.volume); previewing = true }
                }
                TgText("Volume", 14, color = TgLight)
                Slider(
                    value = d.volume, onValueChange = { d = d.copy(volume = it) }, valueRange = 0.1f..1f,
                    colors = SliderDefaults.colors(thumbColor = TgGreen, activeTrackColor = TgGreen, inactiveTrackColor = TgBorder)
                )
            }
        }

        Card("VIBRATION") {
            ToggleRow("Enable vibration", d.vibrate) { d = d.copy(vibrate = it) }
            if (d.vibrate) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Gentle", "Normal", "Strong").forEachIndexed { i, label ->
                        Chip(label, d.vibrationLevel == i, Modifier.weight(1f)) {
                            d = d.copy(vibrationLevel = i)
                            AlertPlayer.previewVibration(ctx, i)
                        }
                    }
                }
            }
        }

        Card("ADDITIONAL") {
            ToggleRow("Start automatically after restart", d.autoStart) { d = d.copy(autoStart = it) }
            TgText(
                "For reliable background monitoring, set TIME GUARD to \"Unrestricted\" battery usage.",
                13, color = TgLight
            )
            TgButton("BATTERY SETTINGS", fill = TgGray, outlined = true) {
                runCatching {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            TgButton("AUTOSTART / BACKGROUND SETTINGS", fill = TgGray, outlined = true) {
                OemSettings.open(ctx)
            }
            TgButton("TEST REMINDER", fill = TgGray, outlined = true) {
                Notifier.reminder(ctx, "Stop scrolling. Your time is valuable. Do something productive!")
                AlertPlayer.play(ctx, d)
            }
            if (alerting) TgButton("STOP ALERT", fill = Color(0xFFB91C1C)) {
                AlertPlayer.stop(ctx); previewing = false
            }
        }

        TgButton("SAVE SETTINGS") {
            onSave(d)
            Toast.makeText(ctx, "Settings saved", Toast.LENGTH_SHORT).show()
            onBack()
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TgText(label, 15, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = TgGreen, checkedThumbColor = Color.White,
                uncheckedTrackColor = TgBorder, uncheckedThumbColor = TgLight, uncheckedBorderColor = TgBorder
            )
        )
    }
}
