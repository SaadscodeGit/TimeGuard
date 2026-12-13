package com.timeguard.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT)
        )
        Notifier.ensureChannels(this)
        setContent { TimeGuardTheme { TimeGuardApp() } }
    }
}

@Composable
fun TimeGuardApp() {
    val ctx = LocalContext.current
    val store = remember { SettingsStore(ctx.applicationContext) }
    val settings by store.settings.collectAsState(initial = null)
    val stats by store.stats.collectAsState(initial = Stats())
    val running by ServiceState.running.collectAsState()
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("home") }
    val s = settings

    // Resume monitoring when the app is opened and it was active before.
    LaunchedEffect(s?.active, s?.autoStart) {
        if (s != null && s.active && s.autoStart && !ServiceState.running.value) MonitorService.start(ctx)
    }

    fun doStart() = scope.launch {
        store.setActive(true)
        MonitorService.start(ctx)
    }

    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { doStart() }
    fun proceed() {
        val pm = ctx.getSystemService(PowerManager::class.java)
        val prefs = ctx.getSharedPreferences("tg_prefs", Context.MODE_PRIVATE)
        if (!pm.isIgnoringBatteryOptimizations(ctx.packageName) && !prefs.getBoolean("asked_battery", false)) {
            prefs.edit().putBoolean("asked_battery", true).apply()
            batteryLauncher.launch(
                Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
            )
        } else doStart()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { proceed() }
    fun requestAndStart() {
        val needs = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needs) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else proceed()
    }

    BackHandler(enabled = screen == "settings") { screen = "home" }

    Surface(color = TgBlack, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            if (s != null) {
                if (screen == "home") {
                    HomeScreen(
                        s = s, stats = stats, running = running,
                        onStart = { requestAndStart() },
                        onStop = {
                            scope.launch { store.setActive(false) }
                            MonitorService.stop(ctx)
                        },
                        onSettings = { screen = "settings" }
                    )
                } else {
                    SettingsScreen(
                        initial = s,
                        onSave = { scope.launch { store.save(it) } },
                        onBack = { screen = "home" }
                    )
                }
            }
        }
    }
}
