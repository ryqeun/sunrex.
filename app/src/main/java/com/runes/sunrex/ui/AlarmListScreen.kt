package com.runes.sunrex.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.clockText
import com.runes.sunrex.alarm.ringsIn
import com.runes.sunrex.data.Alarm
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

internal val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

fun daysText(days: Int): String = when (days) {
    0 -> "Once"
    0b1111111 -> "Every day"
    0b0011111 -> "Weekdays"
    0b1100000 -> "Weekends"
    else -> listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        .filterIndexed { i, _ -> days and (1 shl i) != 0 }.joinToString(" ")
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlarmListScreen(vm: AlarmViewModel, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val alarms by vm.alarms.collectAsState()
    var editing by remember { mutableStateOf<Alarm?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var notifOk by remember { mutableStateOf(Permissions.notificationsAllowed(context)) }
    var fullScreenOk by remember { mutableStateOf(Permissions.fullScreenAllowed(context)) }
    val killed by vm.killed.collectAsState()
    var setupOk by remember { mutableStateOf(setupDone(context)) }
    LifecycleResumeEffect(Unit) {
        notifOk = Permissions.notificationsAllowed(context)
        fullScreenOk = Permissions.fullScreenAllowed(context)
        setupOk = setupDone(context)
        onPauseOrDispose {}
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notifOk = ok
        if (!ok) Permissions.openNotificationSetting(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sunrex", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            LargeFloatingActionButton(
                onClick = { editing = Alarm(hour = 7, minute = 0) },
                containerColor = Gold,
                contentColor = MaroonDeep,
            ) { Icon(Icons.Filled.Add, "Add alarm", Modifier.padding(4.dp)) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (killed) item {
                Banner("Your phone force-closed Sunrex and erased your alarms. Lock Sunrex in recent apps and allow it in the background.", "Fix") {
                    vm.dismissKilled()
                    onOpenSettings()
                }
            }
            if (!setupOk) item {
                Banner("Set up Sunrex for your ${brandName()} so the alarm can't be killed. Takes a minute.", "Set up") {
                    onOpenSettings()
                }
            }
            if (!notifOk) item {
                Banner("Sunrex needs notifications to ring and show the Stop screen.", "Allow") {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (!fullScreenOk) item {
                Banner("Let Sunrex show the alarm over your lock screen.", "Allow") {
                    Permissions.openFullScreenSetting(context)
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val at = vm.scheduleTest()
                        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
                        scope.launch { snackbar.showSnackbar("Test alarm at $time. Lock your phone and wait.") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Test alarm in 1 minute") }
            }
            if (alarms.isEmpty()) item {
                Text(
                    "No alarms. Bold of you to trust your body clock.",
                    Modifier.padding(top = 48.dp).fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            items(alarms, key = { it.id }) { alarm ->
                AlarmRow(
                    alarm, onClick = { editing = alarm }, onToggle = { vm.setEnabled(alarm, it) },
                    onSkip = {
                        val at = vm.skipNext(alarm)
                        scope.launch {
                            val r = snackbar.showSnackbar("Skipping ${dayName(at)}. Enjoy the lie-in.", actionLabel = "Undo")
                            if (r == SnackbarResult.ActionPerformed) vm.unskip(alarm)
                        }
                    },
                    onUnskip = { vm.unskip(alarm) },
                )
            }
        }
    }

    editing?.let { alarm ->
        AlarmEditor(
            initial = alarm,
            onDismiss = { editing = null },
            onSave = {
                vm.save(it)
                editing = null
                val inMs = AlarmScheduler.nextRing(it.hour, it.minute, it.days, it.skipAt) - System.currentTimeMillis()
                scope.launch { snackbar.showSnackbar(ringsIn(inMs)) }
                if (!notifOk && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDelete = if (alarm.id != 0L) ({ vm.delete(alarm); editing = null }) else null,
        )
    }
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlarmRow(alarm: Alarm, onClick: () -> Unit, onToggle: (Boolean) -> Unit, onSkip: () -> Unit, onUnskip: () -> Unit) {
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    var menu by remember { mutableStateOf(false) }
    val skipping = alarm.enabled && alarm.repeats && alarm.skipAt > System.currentTimeMillis() &&
        alarm.skipAt == AlarmScheduler.nextTrigger(alarm.hour, alarm.minute, alarm.days)
    Box {
    Card(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menu = true })) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    clockText(alarm.hour, alarm.minute, is24),
                    fontSize = 40.sp, fontWeight = FontWeight.Bold,
                    color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                )
                val sub = listOf(alarm.label, daysText(alarm.days)).filter { it.isNotBlank() }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodyMedium)
                if (skipping) Text("Skipping ${dayName(alarm.skipAt)}", color = Gold, style = MaterialTheme.typography.bodyMedium)
            }
            val time = clockText(alarm.hour, alarm.minute, is24)
            Switch(
                checked = alarm.enabled, onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = "Alarm $time" },
            )
        }
    }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        when {
            skipping -> DropdownMenuItem(text = { Text("Don't skip ${dayName(alarm.skipAt)}") }, onClick = { menu = false; onUnskip() })
            alarm.enabled && alarm.repeats -> DropdownMenuItem(text = { Text("Skip next ring") }, onClick = { menu = false; onSkip() })
            else -> DropdownMenuItem(text = { Text("Skip works on repeating alarms") }, onClick = { menu = false }, enabled = false)
        }
    }
    }
}

private fun dayName(at: Long): String =
    java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).dayOfWeek
        .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
