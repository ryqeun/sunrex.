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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.runes.sunrex.data.NewAlarm
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** Day names from the phone's own locale (Monday first), so they translate themselves. */
internal fun dayName(i: Int, style: java.time.format.TextStyle): String = java.time.DayOfWeek.of(i + 1).getDisplayName(style, java.util.Locale.getDefault())

/** "Weekend" on an alarm that rings on "Weekends" says it twice. */
internal fun sameWords(label: String, days: String) = label.trim().trimEnd('s', 'S').equals(days.trimEnd('s'), ignoreCase = true)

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
    onOpenSettings: (Page) -> Unit,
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
    // LITE: right after the first alarm is saved, ask just in time: notifications by Android's own one-tap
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
            // Nothing to warn a newcomer about before there is an alarm, unless the phone just erased them all.
            val problems = byUrgency(banners(perms)).let { if (alarms.isEmpty()) it.filter { i -> i == PermissionState.Item.NOT_KILLED } else it }
            var horizon by remember { mutableFloatStateOf(0f) } // the edge Sunrex stands on; the glow follows it up as the list scrolls
            val fresh = { editing = NewAlarm.of(context) }
            Scaffold(
                Modifier.background(Wall).sunburst(0.78f, HERO_SUN, 190.dp, Glow, RayLight) { horizon },
                containerColor = Color.Transparent,
                contentColor = Ink, // Material can't guess it from a see-through one and falls back to black
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.app_name)) },
                        actions = {
                            IconButton(onClick = { onOpenSettings(Page.SETTINGS) }) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
                    )
                },
                floatingActionButton = {
                    if (alarms.isNotEmpty()) {
                        FloatingActionButton( // with no alarm yet, the big button below is the one to press
                            onClick = fresh,
                            shape = CircleShape,
                            containerColor = Action,
                            contentColor = OnAction,
                            modifier = Modifier.size(if (LocalConfiguration.current.screenWidthDp < 360) 64.dp else 72.dp)
                        ) { Icon(Icons.Filled.Add, stringResource(R.string.add_alarm), Modifier.size(36.dp)) }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                LazyColumn(
                    // On a short screen the + would sit on the warning's button: the list then fades out above it.
                    Modifier.fillMaxSize().padding(padding)
                        .then(
                            if (problems.isNotEmpty() && alarms.isNotEmpty() &&
                                LocalConfiguration.current.screenHeightDp < 640
                            ) {
                                Modifier.fadeAbove(FAB_ZONE)
                            } else {
                                Modifier
                            }
                        ),
                    contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 104.dp), // the last row scrolls clear of the +
                    verticalArrangement = Arrangement.spacedBy(0.dp) // each card brings its own gap: Sunrex stands on the first one
                ) {
                    item(key = "hero") {
                        Box(Modifier.onGloballyPositioned { horizon = it.positionInRoot().y + it.size.height }) { HomeHero(alarms, problems, onMornings) }
                    }
                    if (alarms.isEmpty()) {
                        // A newcomer's first job is an alarm, so it gets the big labelled button; the + stays as the
                        // shortcut once there is one.
                        item(key = "first") {
                            Button(onClick = fresh, Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 64.dp)) {
                                val add = stringResource(R.string.add_alarm)
                                Text(add, Modifier.semantics { contentDescription = add }, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    if (problems.isNotEmpty()) {
                        // One warning, never a wall of them: the most urgent with its own fix, the rest one tap away.
                        item(key = "problems") {
                            ProblemCard(problems, Modifier.padding(bottom = 12.dp), { onOpenSettings(Page.CHECKS) }) { item ->
                                fixProblem(context, item, { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, { onOpenSettings(Page.CHECKS) }) {
                                    perms = PermissionState.read(context)
                                }
                            }
                        }
                    }
                    items(alarms, key = { it.id }) { alarm ->
                        AlarmRow(
                            alarm,
                            Modifier.padding(bottom = 12.dp).animateItem(),
                            onClick = { editing = alarm },
                            onToggle = { on ->
                                vm.setEnabled(alarm, on)
                                if (on) {
                                    val inMs = AlarmScheduler.nextRing(alarm.copy(enabled = true, pauseUntil = 0)) - System.currentTimeMillis()
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar(context.getString(R.string.rings_in, localizedDuration(context, inMs)))
                                    }
                                }
                            },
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
                        TestRow { onOpenSettings(Page.TEST) }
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

@Composable
private fun ProblemCard(items: List<PermissionState.Item>, modifier: Modifier = Modifier, onAll: () -> Unit, onFix: (PermissionState.Item) -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = if (items.size > 1) 4.dp else 12.dp)) {
            ProblemRow(items[0]) { onFix(items[0]) }
            if (items.size > 1) {
                TextButton(onAll, Modifier.padding(start = 20.dp).heightIn(min = 48.dp)) { Text(stringResource(R.string.see_all, items.size)) }
            }
        }
    }
}

/** Proof on demand, quiet: how the last test went, and the way to another. */
@Composable
private fun TestRow(onClick: () -> Unit) {
    val (text, fine) = lastTestText()
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Quiet) {
        Row(
            Modifier.fillMaxWidth().clickable(
                role = Role.Button,
                onClick = onClick
            ).heightIn(min = 64.dp).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.test_title), style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = if (fine) Soft else Warn)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(28.dp), tint = Soft)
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
    val ink by animateColorAsState(if (alarm.enabled) Ink else Soft.copy(alpha = 0.7f), label = "ink")
    val card by animateColorAsState(if (alarm.enabled) Card else Quiet, label = "card")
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
                        if (alarm.label.isBlank() || sameWords(alarm.label, days)) days else stringResource(R.string.label_days, alarm.label, days),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (alarm.enabled) Soft else ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val back = alarm.pauseUntil.takeIf { alarm.enabled && alarm.repeats && Holiday.isOn(it, System.currentTimeMillis()) }
                    if (back != null) Text(stringResource(R.string.paused_until, dateText(back)), color = Accent, style = MaterialTheme.typography.bodyMedium)
                    if (skipping &&
                        back == null
                    ) {
                        Text(stringResource(R.string.skipping_day, dayName(alarm.skipAt)), color = Accent, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val switchDesc = stringResource(R.string.alarm_switch_desc, time)
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    colors = switchColors(),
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

private val HERO_SUN = 70.dp // Sunrex's chest above the card he stands on
private val FAB_ZONE = 88.dp

/** "Tue, 30 Dec", the phone's own way. */
internal fun dateText(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEdMMM")))

private fun dayName(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).dayOfWeek
    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
