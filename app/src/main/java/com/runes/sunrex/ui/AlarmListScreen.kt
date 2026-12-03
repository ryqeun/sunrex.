package com.runes.sunrex.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.OemPermissions
import com.runes.sunrex.alarm.ScreenCheck
import com.runes.sunrex.alarm.clockText
import com.runes.sunrex.alarm.durationText
import com.runes.sunrex.data.Alarm
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** The last ring's screen was hidden (S1), or the phone maker's lock-screen / pop-up switch is off (S3). */
internal fun screenHidden(c: android.content.Context) = ScreenCheck.blocked(c) || OemPermissions.check(c).denied

/** Day names from the phone's own locale (Monday first), so they translate themselves. */
internal fun dayName(i: Int, style: java.time.format.TextStyle): String = java.time.DayOfWeek.of(i + 1).getDisplayName(style, java.util.Locale.getDefault())

@Composable
fun daysText(days: Int): String = when (days) {
    0 -> stringResource(R.string.days_once)
    0b1111111 -> stringResource(R.string.days_every_day)
    0b0011111 -> stringResource(R.string.days_weekdays)
    0b1100000 -> stringResource(R.string.days_weekends)
    else -> (0..6).filter { days and (1 shl it) != 0 }.joinToString(" ") { dayName(it, java.time.format.TextStyle.SHORT) }
}

/** "7 h 12 min", with translatable units. */
fun localizedDuration(c: android.content.Context, millis: Long): String = durationText(
    millis,
    days = { c.getString(R.string.unit_days, it.toInt()) },
    hours = { c.getString(R.string.unit_hours, it.toInt()) },
    minutes = { c.getString(R.string.unit_minutes, it.toInt()) }
)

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
    var restricted by remember { mutableStateOf(EventLog.restricted(context)) }
    var screenBlocked by remember { mutableStateOf(screenHidden(context)) }
    val killed by vm.killed.collectAsState()
    var setupOk by remember { mutableStateOf(setupDone(context)) }
    LifecycleResumeEffect(Unit) {
        notifOk = Permissions.notificationsAllowed(context)
        fullScreenOk = Permissions.fullScreenAllowed(context)
        restricted = EventLog.restricted(context)
        screenBlocked = screenHidden(context)
        setupOk = setupDone(context)
        onPauseOrDispose {}
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notifOk = Permissions.notificationsAllowed(context)
        if (!notifOk) Permissions.openNotificationSetting(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            LargeFloatingActionButton(
                onClick = { editing = Alarm(hour = 7, minute = 0) },
                containerColor = Gold,
                contentColor = MaroonDeep
            ) { Icon(Icons.Filled.Add, stringResource(R.string.add_alarm), Modifier.padding(4.dp)) }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (screenBlocked) {
                item { Banner(stringResource(R.string.banner_screen_blocked), stringResource(R.string.fix)) { onOpenSettings() } }
            }
            if (killed) {
                item {
                    Banner(stringResource(R.string.banner_killed), stringResource(R.string.fix)) {
                        vm.dismissKilled()
                        onOpenSettings()
                    }
                }
            }
            if (!setupOk) {
                item {
                    Banner(stringResource(R.string.banner_setup, brandName()), stringResource(R.string.set_up)) {
                        onOpenSettings()
                    }
                }
            }
            if (!notifOk) {
                item {
                    Banner(stringResource(R.string.banner_notifications), stringResource(R.string.allow)) {
                        Permissions.fixNotifications(context) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    }
                }
            }
            if (restricted) {
                item { Banner(stringResource(R.string.banner_restricted), stringResource(R.string.fix)) { Permissions.openAppInfo(context) } }
            }
            if (!fullScreenOk) {
                item {
                    Banner(stringResource(R.string.banner_fsi), stringResource(R.string.allow)) {
                        Permissions.openFullScreenSetting(context)
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val at = vm.scheduleTest()
                        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.test_alarm_at, time)) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.test_alarm_button)) }
            }
            if (alarms.isEmpty()) {
                item {
                    SunrexArt(R.drawable.sunrex_deadpan, 160.dp, Modifier.padding(top = 32.dp))
                    Text(
                        stringResource(R.string.empty_list),
                        Modifier.padding(top = 16.dp).fillMaxWidth(),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            items(alarms, key = { it.id }) { alarm ->
                AlarmRow(
                    alarm,
                    onClick = { editing = alarm },
                    onToggle = { vm.setEnabled(alarm, it) },
                    onSkip = {
                        val at = vm.skipNext(alarm)
                        scope.launch {
                            val r = snackbar.showSnackbar(
                                context.getString(R.string.skipping_snack, dayName(at)),
                                actionLabel = context.getString(R.string.undo)
                            )
                            if (r == SnackbarResult.ActionPerformed) vm.unskip(alarm)
                        }
                    },
                    onUnskip = { vm.unskip(alarm) }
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
                scope.launch { snackbar.showSnackbar(context.getString(R.string.rings_in, localizedDuration(context, inMs))) }
                if (!Permissions.notificationPermissionGranted(context)) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDelete = if (alarm.id != 0L) {
                (
                    {
                        vm.delete(alarm)
                        editing = null
                    }
                    )
            } else {
                null
            }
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
        Card(
            Modifier.fillMaxWidth().combinedClickable(
                onClickLabel = stringResource(R.string.edit_alarm),
                onLongClickLabel = stringResource(R.string.more_options),
                onClick = onClick,
                onLongClick = { menu = true }
            )
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        clockText(alarm.hour, alarm.minute, is24),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                    )
                    val sub = listOf(alarm.label, daysText(alarm.days)).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(sub, style = MaterialTheme.typography.bodyMedium)
                    if (skipping) Text(stringResource(R.string.skipping_day, dayName(alarm.skipAt)), color = Gold, style = MaterialTheme.typography.bodyMedium)
                }
                val switchDesc = stringResource(R.string.alarm_switch_desc, clockText(alarm.hour, alarm.minute, is24))
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = switchDesc }
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            when {
                skipping -> DropdownMenuItem(text = { Text(stringResource(R.string.dont_skip, dayName(alarm.skipAt))) }, onClick = {
                    menu = false
                    onUnskip()
                })

                alarm.enabled && alarm.repeats -> DropdownMenuItem(text = { Text(stringResource(R.string.skip_next)) }, onClick = {
                    menu = false
                    onSkip()
                })

                else -> DropdownMenuItem(text = { Text(stringResource(R.string.skip_only_repeating)) }, onClick = { menu = false }, enabled = false)
            }
        }
    }
}

private fun dayName(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).dayOfWeek
    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
