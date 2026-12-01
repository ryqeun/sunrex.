package com.runes.sunrex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.runes.sunrex.alarm.EventLog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // Bumped on resume so statuses refresh after returning from system settings.
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        key(tick) { Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val optimized = Permissions.batteryOptimized(context)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Android battery optimization", fontWeight = FontWeight.Bold)
                    Text(
                        if (optimized) "Android still says ON for Sunrex. This is Android's own list, separate from Vivo's " +
                            "\"Background power consumption\" switch below, so turn off both."
                        else "OFF for Sunrex. Good. Nothing gets between you and your wake-up call.",
                    )
                    if (optimized) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { Permissions.openBatterySetting(context) }) { Text("Turn it off") }
                        OutlinedButton(onClick = { Permissions.openBatteryList(context) }) { Text("Full list") }
                    }
                    if (optimized) Text("In the full list, pick \"All apps\", find Sunrex and choose \"Don't optimize\".")
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Autostart", fontWeight = FontWeight.Bold)
                    Text(
                        "Xiaomi, Oppo, Vivo, Realme, Tecno and friends freeze closed apps and hold their alarms. " +
                            "Vivo: set Sunrex to Allow in Background power consumption, then lock Sunrex in recent apps " +
                            "(press and hold it there, or pull it down). " +
                            "Others: allow Autostart, or set Battery to Unrestricted.",
                    )
                    Button(onClick = { Permissions.openAutostartSetting(context) }) { Text("Open Autostart") }
                }
            }
            CheckRow("Notifications", "Needed to ring and show the Stop screen.", Permissions.notificationsAllowed(context)) {
                Permissions.openNotificationSetting(context)
            }
            CheckRow("Show over lock screen", "Needed so the alarm appears even when your phone is locked.", Permissions.fullScreenAllowed(context)) {
                Permissions.openFullScreenSetting(context)
            }
            CheckRow("Exact alarms", "Needed so the alarm rings on the exact minute.", Permissions.exactAlarmsAllowed(context)) {
                Permissions.openExactAlarmSetting(context)
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Event log", fontWeight = FontWeight.Bold)
                    Text("Alarm misbehaving? Copy this and send it to the developer.")
                    val log = EventLog.read(context)
                    Button(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Sunrex log", log))
                    }) { Text("Copy log") }
                    Text(log.lines().takeLast(40).joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }

            Text("Why Sunrex asks for each permission", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            listOf(
                "Alarms and reminders: ring at the exact minute you set.",
                "Notifications: show the ringing alarm and its Stop button.",
                "Full-screen alerts: show the alarm over your lock screen.",
                "Run at startup: set your alarms again after the phone restarts.",
                "Foreground service: keep the sound playing until you press Stop.",
                "Standby notification: show your next alarm and stop the phone freezing Sunrex.",
                "Vibration: shake the phone while the alarm rings.",
                "Keep awake: stop the phone sleeping mid-alarm.",
                "Battery optimization request: ask to skip the battery saver so the alarm is not killed.",
            ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        } }
    }
}

@Composable
private fun CheckRow(title: String, why: String, ok: Boolean, fix: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$title: ${if (ok) "allowed" else "not allowed"}", fontWeight = FontWeight.Bold)
            Text(why)
            if (!ok) Button(onClick = fix) { Text("Fix it") }
        }
    }
}
