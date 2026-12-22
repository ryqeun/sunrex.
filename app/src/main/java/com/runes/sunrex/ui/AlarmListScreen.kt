package com.runes.sunrex.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.Holiday
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.alarm.clockText
import com.runes.sunrex.alarm.durationText
import com.runes.sunrex.data.Alarm
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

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

/** "7 h 12 min", with translatable units. A number never loses its unit to the next line. */
fun localizedDuration(c: android.content.Context, millis: Long): String = durationText(
    millis,
    days = { c.resources.getQuantityString(R.plurals.unit_days, it.toInt(), it.toInt()).glued() },
    hours = { c.getString(R.string.unit_hours, it.toInt()).glued() },
    minutes = { c.getString(R.string.unit_minutes, it.toInt()).glued() }
)

private fun String.glued() = replace(' ', '\u00A0')

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlarmListScreen(
    vm: AlarmViewModel,
    asked: Alarm? = null,
    onAskedShown: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onAskSetup: () -> Unit = {},
    onMornings: () -> Unit = {}
) {
    val context = LocalContext.current
    val alarms by vm.alarms.collectAsState()
    var editing by remember { mutableStateOf<Alarm?>(null) }
    LaunchedEffect(asked) {
        if (asked != null) {
            editing = asked
            onAskedShown()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // PERMS-4: every warning banner comes from PermissionState, read again on each return to the screen.
    var perms by remember { mutableStateOf(PermissionState.read(context)) }
    val killed by vm.killed.collectAsState() // re-read once the app-open reschedule has looked for a force-stop
    LaunchedEffect(killed) { perms = PermissionState.read(context) }
    LifecycleResumeEffect(Unit) {
        perms = PermissionState.logIfChanged(context, "resume")
        onPauseOrDispose {}
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        perms = PermissionState.read(context)
        if (perms[PermissionState.Item.NOTIFICATIONS] == PermissionState.Status.MISSING) Permissions.openNotificationSetting(context)
    }
    // LITE: right after the first alarm is saved (or tested), ask just in time: notifications by Android's own one-tap
    // dialog, then the setup flow for whatever else this phone needs (nothing on most phones).
    val saveNotifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        perms = PermissionState.read(context)
        onAskSetup()
    }
    fun askJustInTime() {
        if (!Permissions.notificationPermissionGranted(context)) {
            saveNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onAskSetup()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Under the editor: hidden from TalkBack, so it reads only the editor on top.
        Box(if (editing != null) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
            val problems = byUrgency(banners(perms))
            Scaffold(
                Modifier.background(Night).sunrays(0.78f, HERO_SUN),
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.app_name)) },
                        actions = {
                            IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
                    )
                },
                floatingActionButton = {
                    if (alarms.isNotEmpty()) {
                        FloatingActionButton( // with no alarm yet, the big button below is the one to press
                            onClick = { editing = Alarm(hour = 7, minute = 0) },
                            shape = CircleShape,
                            containerColor = Gold,
                            contentColor = MaroonDeep,
                            modifier = Modifier.size(if (problems.isNotEmpty() || LocalConfiguration.current.screenWidthDp < 360) 64.dp else 72.dp)
                        ) { Icon(Icons.Filled.Add, stringResource(R.string.add_alarm), Modifier.size(36.dp)) }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                LazyColumn(
                    // With warnings up, the list fades out above the +: it used to sit on top of their "Allow".
                    Modifier.fillMaxSize().padding(padding).then(if (problems.isNotEmpty() && alarms.isNotEmpty()) Modifier.fadeAbove(FAB_ZONE) else Modifier),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 104.dp), // the last row scrolls clear of the +
                    verticalArrangement = Arrangement.spacedBy(0.dp) // each card brings its own gap: Sunrex stands on the first one
                ) {
                    item(key = "hero") { HomeHero(alarms, problems, onMornings) }
                    if (alarms.isEmpty()) {
                        // A newcomer's first job is an alarm, so it gets the big labelled button; the + stays as the
                        // shortcut once there is one.
                        item(key = "first") {
                            Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp), shape = MaterialTheme.shapes.medium, color = Maroon) {
                                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Button(onClick = { editing = Alarm(hour = 7, minute = 0) }, Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                                        val add = stringResource(R.string.add_alarm)
                                        Text(add, Modifier.semantics { contentDescription = add }, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                    if (problems.isNotEmpty()) {
                        // Every problem stays on screen, most urgent first, but as rows of one card instead of a stack
                        // of bordered cards: a phone with five steps left looks like a to-do list, not an alarm panel.
                        item(key = "problems") {
                            ProblemCard(problems, Modifier.padding(bottom = 12.dp)) { item ->
                                when (item) {
                                    PermissionState.Item.NOTIFICATIONS ->
                                        Permissions.fixNotifications(context) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }

                                    PermissionState.Item.NOT_KILLED -> {
                                        vm.dismissKilled()
                                        onOpenSettings()
                                    }

                                    PermissionState.Item.SCREEN, PermissionState.Item.BRAND_GUIDE -> onOpenSettings()

                                    PermissionState.Item.RECENTS_LOCK -> {
                                        PermissionState.confirmRecentsLock(context)
                                        com.runes.sunrex.alarm.EventLog.add(context, "user confirmed Sunrex is locked in recent apps")
                                        perms = PermissionState.read(context)
                                    }

                                    else -> Permissions.openFor(context, item)
                                }
                            }
                        }
                    }
                    items(alarms, key = { it.id }) { alarm ->
                        AlarmRow(
                            alarm,
                            Modifier.padding(bottom = 12.dp).animateItem(),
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
                            onUnskip = { vm.unskip(alarm) },
                            onCopy = { editing = alarm.copy(id = 0, skipAt = 0, pauseUntil = 0) }
                        )
                    }
                    if (Holiday.current(alarms, System.currentTimeMillis()) > 0) {
                        item(key = "back") {
                            TextButton({ vm.pauseAll(0) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.holiday_end)) }
                        }
                    }
                    item(key = "test") {
                        // Proof on demand, quiet: it matters on the first day, not every day.
                        TextButton(
                            onClick = {
                                val at = vm.scheduleTest()
                                val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
                                scope.launch { snackbar.showSnackbar(context.getString(R.string.test_alarm_at, time)) }
                                askJustInTime()
                            },
                            Modifier.heightIn(min = 48.dp)
                        ) { Text(stringResource(R.string.test_alarm_button)) }
                    }
                }
            }
        }
        editing?.let { alarm ->
            androidx.compose.runtime.key(alarm) {
                AlarmEditor(
                    initial = alarm,
                    onDismiss = { editing = null },
                    onSave = {
                        vm.save(it)
                        editing = null
                        val inMs = AlarmScheduler.nextRing(it) - System.currentTimeMillis()
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.rings_in, localizedDuration(context, inMs))) }
                        askJustInTime()
                    },
                    onDelete = if (alarm.id != 0L) {
                        (
                            {
                                vm.delete(alarm)
                                editing = null
                                scope.launch {
                                    val r = snackbar.showSnackbar(
                                        context.getString(R.string.deleted_snack),
                                        actionLabel = context.getString(R.string.undo),
                                        duration = SnackbarDuration.Long
                                    )
                                    if (r == SnackbarResult.ActionPerformed) vm.save(alarm)
                                }
                            }
                            )
                    } else {
                        null
                    }
                )
            }
        }
    }
}

/**
 * Problems that can stop the alarm: one gold-edged card, one row per problem (one plain sentence and the button that goes
 * straight to the fix). The button sits beside the sentence while the sentence keeps room to read, else under it.
 */
@Composable
private fun ProblemCard(items: List<PermissionState.Item>, modifier: Modifier = Modifier, onFix: (PermissionState.Item) -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Maroon) {
        Column(Modifier.padding(vertical = 4.dp)) {
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaroonLight)
                val spec = bannerSpec(item)
                val text = if (item == PermissionState.Item.BRAND_GUIDE) stringResource(spec.text, brandName()) else stringResource(spec.text)
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = Gold, modifier = Modifier.padding(top = 2.dp).size(20.dp))
                    SideOrBelow(Modifier.padding(start = 12.dp).weight(1f), text = {
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }) {
                        Button(onClick = { onFix(item) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(spec.action)) }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlarmRow(
    alarm: Alarm,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSkip: () -> Unit,
    onUnskip: () -> Unit,
    onCopy: () -> Unit
) {
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    var menu by remember { mutableStateOf(false) }
    val skipping = alarm.enabled && alarm.repeats && alarm.skipAt > System.currentTimeMillis() &&
        alarm.skipAt == AlarmScheduler.nextTrigger(alarm.hour, alarm.minute, alarm.days)
    val time = clockText(alarm.hour, alarm.minute, is24)
    // Off alarms sink into the night instead of greying out: the "on" ones are the ones to read.
    val ink by animateColorAsState(if (alarm.enabled) Cream else Soft.copy(alpha = 0.7f), label = "ink")
    val card by animateColorAsState(if (alarm.enabled) Maroon else Ray, label = "card")
    Box(modifier) {
        Surface(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(
                onClickLabel = stringResource(R.string.edit_alarm),
                onLongClickLabel = stringResource(R.string.more_options),
                onClick = onClick,
                onLongClick = { menu = true }
            ),
            shape = MaterialTheme.shapes.medium,
            color = card,
            contentColor = ink
        ) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BigTime(time, 44.sp, ink)
                    // One line says what it is and when: "Gym, weekdays".
                    val days = daysText(alarm.days)
                    Text(
                        if (alarm.label.isBlank()) days else stringResource(R.string.label_days, alarm.label, days),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (alarm.enabled) Soft else ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val back = alarm.pauseUntil.takeIf { alarm.enabled && alarm.repeats && Holiday.isOn(it, System.currentTimeMillis()) }
                    if (back != null) Text(stringResource(R.string.paused_until, dateText(back)), color = Gold, style = MaterialTheme.typography.bodyMedium)
                    if (skipping &&
                        back == null
                    ) {
                        Text(stringResource(R.string.skipping_day, dayName(alarm.skipAt)), color = Gold, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val switchDesc = stringResource(R.string.alarm_switch_desc, time)
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(uncheckedTrackColor = Night, uncheckedBorderColor = Soft, uncheckedThumbColor = Soft),
                    modifier = Modifier.semantics { contentDescription = switchDesc }
                )
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options_for, time), tint = Soft) }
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
            DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, onClick = {
                menu = false
                onCopy()
            })
        }
    }
}

private val FAB_ZONE = 88.dp
private val HERO_SUN = 220.dp // where Sunrex stands on the screen

/** "Tue, 30 Dec", the phone's own way. */
internal fun dateText(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEdMMM")))

private fun dayName(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).dayOfWeek
    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
