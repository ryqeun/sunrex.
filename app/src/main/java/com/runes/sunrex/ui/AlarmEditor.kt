package com.runes.sunrex.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.MissionPick
import com.runes.sunrex.alarm.Snooze
import com.runes.sunrex.alarm.Sounds
import com.runes.sunrex.alarm.canShake
import com.runes.sunrex.alarm.clockText
import com.runes.sunrex.alarm.safeTime
import com.runes.sunrex.data.Alarm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One alarm, or with [template] what every new alarm starts with: the same choices, without a time, days and a label. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditor(initial: Alarm, onDismiss: () -> Unit, onSave: (Alarm) -> Unit, onDelete: (() -> Unit)?, template: Boolean = false) {
    val time =
        rememberTimePickerState(
            safeTime(initial.hour, initial.minute).hour,
            safeTime(initial.hour, initial.minute).minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
        )
    var days by remember { mutableIntStateOf(initial.days) }
    var label by remember { mutableStateOf(initial.label) }
    var sound by remember { mutableStateOf(initial.sound) }
    var snoozeCount by remember { mutableIntStateOf(initial.snoozeCount) }
    var snoozeMinutes by remember { mutableIntStateOf(initial.snoozeMinutes) }
    var mission by remember { mutableStateOf(MissionPick.of(initial).kind) }
    var level by remember { mutableIntStateOf(MissionPick.of(initial).level) }
    var stillUp by remember { mutableStateOf(initial.stillUp) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var gentle by remember { mutableStateOf(initial.gentle) }
    var trying by remember { mutableStateOf(false) } // the mission is played once, without an alarm
    val scroll = rememberScrollState()
    var open by remember { mutableIntStateOf(-1) } // the one section that is unfolded
    val context = LocalContext.current
    val compactScreen = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    val preview = remember { mutableStateOf<MediaPlayer?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { preview.value?.release() } }
    fun playPreview(res: Int) {
        preview.value?.release()
        preview.value = MediaPlayer.create(context, res)?.apply { start() }
        val p = preview.value
        scope.launch {
            delay(3000)
            if (preview.value === p) {
                p?.release()
                preview.value = null
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) sound = uri.toString()
    }

    var typing by remember { mutableStateOf(false) } // the time is typed instead of picked on the dial
    var badTime by remember { mutableStateOf(false) }

    // What was typed is no time: the line under the boxes says so, and nothing is saved.
    fun save() = if (badTime) {
        Unit
    } else {
        onSave(
            initial.copy(
                hour = time.hour,
                minute = time.minute,
                days = days,
                label = label.trim(),
                sound = sound,
                snoozeCount = snoozeCount,
                snoozeMinutes = snoozeMinutes,
                mission = mission.key,
                level = level,
                stillUp = stillUp,
                vibrate = vibrate,
                gentle = gentle,
                enabled = true
            )
        )
    }

    if (trying) return Practice(MissionPick(mission, level)) { trying = false }

    // A full screen, not a dialog: the clock, days, sound and snooze each get room to breathe, and Save is always in
    // the same corner (it used to sit at the bottom of a scrolling dialog, under the label field).
    // Drawn in the app's own window, not a Dialog window: on a real Galaxy S24 (Android 16) a dialog window got no
    // system-bar insets, so the label field slid under the navigation buttons. The caller hides what is under it.
    BackHandler(onBack = onDismiss)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) }
                Text(
                    stringResource(
                        when {
                            template -> R.string.defaults_short
                            initial.id == 0L -> R.string.new_alarm
                            else -> R.string.edit_alarm
                        }
                    ),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge.let { it.copy(fontSize = it.fontSize.capped(), lineHeight = it.lineHeight.capped()) }
                )
                Button(onClick = { save() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.save)) }
            }
            Column(
                // top: a tap meant for AM must not land on Save, right above it
                Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = EDGE).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (template) Text(stringResource(R.string.defaults_about), color = Soft)
                if (!template) {
                    if (typing) TypedTime(time) { badTime = it } else ClockPicker(time, compactScreen)
                    TextButton(
                        onClick = {
                            typing = !typing
                            badTime = false
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
                    ) { Text(stringResource(if (typing) R.string.time_dial else R.string.time_type)) }
                    if (initial.id == 0L && !typing) {
                        // A nap needs no arithmetic: the dial jumps to so many minutes from now.
                        Text(stringResource(R.string.nap_title), style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            NAPS.forEach { m ->
                                Button(
                                    onClick = {
                                        val t = java.time.LocalTime.now().plusMinutes(m + 1L) // never less than asked for
                                        time.hour = t.hour
                                        time.minute = t.minute
                                        days = 0
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Card, contentColor = Ink)
                                ) { Text(stringResource(R.string.nap, m), textAlign = TextAlign.Center) }
                            }
                        }
                    }
                    val at = AlarmScheduler.nextRing(time.hour, time.minute, days, 0L)
                    // Says the picked time in words too ("Tomorrow 7:00 AM"), so AM/PM is never a guess, also for TalkBack.
                    Text(
                        if (badTime) {
                            stringResource(R.string.time_bad)
                        } else {
                            stringResource(
                                R.string.editor_next,
                                dayLabel(at, System.currentTimeMillis()),
                                clockText(time.hour, time.minute, time.is24hour),
                                localizedDuration(context, at - System.currentTimeMillis())
                            )
                        },
                        Modifier.fillMaxWidth().then(if (badTime) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (badTime) MaterialTheme.colorScheme.error else Accent,
                        textAlign = TextAlign.Center
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.repeat), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        // Each day is a full 48dp target: the row borrows the screen's side margins, and on a phone too
                        // narrow for seven 48dp cells it splits into two rows (Mon to Thu, Fri to Sun).
                        BoxWithConstraints(Modifier.bleed(EDGE - 4.dp)) {
                            val perRow = if (maxWidth / 7 < 48.dp) 4 else 7
                            Column {
                                for (row in (0..6).chunked(perRow)) {
                                    Row(Modifier.fillMaxWidth()) {
                                        row.forEach { i -> DayToggle(i, days and (1 shl i) != 0) { days = days xor (1 shl i) } }
                                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        // The usual weeks in one tap; tapping the chosen one again means once.
                        ChipRows(DAY_SETS, perLine = if (LocalConfiguration.current.screenWidthDp < 360) 2 else DAY_SETS.size) { set ->
                            FilterChip(
                                selected = days == set,
                                onClick = { days = if (days == set) 0 else set },
                                label = { Text(daysText(set)) },
                                colors = chipColors(),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                        if (days !in DAY_SETS) Text(daysText(days), style = MaterialTheme.typography.bodyMedium, color = Soft)
                    }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(40) },
                        label = { Text(stringResource(R.string.label)) },
                        placeholder = { Text(stringResource(R.string.mission_default_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }
                MissionFold(mission, level, stillUp, open == 0, {
                    open = if (open ==
                        0
                    ) {
                        -1
                    } else {
                        0
                    }
                }, { mission = it }, { level = it }, { stillUp = it }) { trying = true }
                Fold(
                    stringResource(R.string.sound),
                    Sounds.builtIn(sound)?.let { stringResource(it.nameRes) } ?: phoneSoundName(context, sound) ?: stringResource(R.string.phone_sound_chosen),
                    open == 1,
                    { open = if (open == 1) -1 else 1 }
                ) {
                    Sounds.BUILT_IN.forEach { s ->
                        // D5: one 48dp target per row, read as a radio button.
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = sound == s.id, role = Role.RadioButton) {
                                sound = s.id
                                playPreview(s.res)
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sound == s.id, onClick = null)
                            Text(stringResource(s.nameRes), Modifier.padding(start = 12.dp))
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = Sounds.builtIn(sound) == null, role = Role.RadioButton) {
                            picker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false) // "default" can be silent on some phones
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            )
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = Sounds.builtIn(sound) == null, onClick = null)
                        Text(
                            if (Sounds.builtIn(sound) == null) {
                                stringResource(R.string.phone_sound_named, phoneSoundName(context, sound) ?: stringResource(R.string.phone_sound_chosen))
                            } else {
                                stringResource(R.string.phone_sound)
                            },
                            Modifier.padding(start = 12.dp)
                        )
                    }
                    SwitchRow(R.string.gentle_title, R.string.gentle_about, gentle) { gentle = it }
                    SwitchRow(R.string.vibrate_title, R.string.vibrate_about, vibrate) { vibrate = it }
                }
                Fold(
                    stringResource(R.string.snooze),
                    if (snoozeCount == 0) stringResource(R.string.off) else stringResource(R.string.snooze_value, snoozeCount, snoozeMinutes),
                    open == 2,
                    { open = if (open == 2) -1 else 2 }
                ) {
                    ChipRows(listOf(0, 1, 2, 3)) { n ->
                        FilterChip(
                            selected = snoozeCount == n,
                            onClick = { snoozeCount = n },
                            label = { Text(if (n == 0) stringResource(R.string.off) else stringResource(R.string.snooze_times, n)) },
                            colors = chipColors(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (snoozeCount > 0) {
                        ChipRows(listOf(5, 10)) { m ->
                            FilterChip(
                                selected = snoozeMinutes == m,
                                onClick = { snoozeMinutes = m },
                                label = { Text(stringResource(R.string.unit_minutes, m)) },
                                colors = chipColors(),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Text(
                        if (snoozeCount == 0) stringResource(R.string.snooze_off_hint) else stringResource(R.string.snooze_on_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Text(stringResource(R.string.delete_alarm), Modifier.padding(start = 8.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private val DAY_SETS = listOf(0b0011111, 0b1100000, 0b1111111)
private val EDGE = 20.dp
private const val COMPACT_HEIGHT_DP = 640

/** One day of the week: the whole 48dp cell is the target; TalkBack reads "Monday, checked". */
@Composable
private fun RowScope.DayToggle(i: Int, on: Boolean, onToggle: () -> Unit) {
    val fullName = dayName(i, java.time.format.TextStyle.FULL)
    Box(
        Modifier.weight(1f).heightIn(min = 48.dp)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = fullName },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (on) Action else Color.Transparent,
            contentColor = if (on) OnAction else Ink,
            border = BorderStroke(1.5.dp, if (on) Action else MaterialTheme.colorScheme.outline),
            // Shrinks on narrow phones so the seven circles never touch.
            modifier = Modifier.padding(2.dp).widthIn(max = 40.dp).fillMaxWidth().aspectRatio(1f)
        ) {
            Box(contentAlignment = Alignment.Center) { Text(dayName(i, java.time.format.TextStyle.NARROW), fontWeight = FontWeight.Bold) }
        }
    }
}

/** Lets a row reach [by] past each side of its parent's padding. */
private fun Modifier.bleed(by: Dp) = layout { m, c ->
    val extra = by.roundToPx() * 2
    val w = if (c.hasBoundedWidth) c.maxWidth + extra else c.maxWidth
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.placeRelative(-extra / 2, 0) }
}

/**
 * The time dial. Its numbers are already huge, so past 130% font they stop growing (at 200% the hour box clipped its
 * own digits); on a phone narrower than the picker it is drawn a little smaller instead of being cut off at the sides,
 * and on a short screen a little smaller too, so Repeat is on the first screen. Typing the time instead: [TypedTime]
 * (M3's own TimeInput costs ~25 KB of APK).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockPicker(state: androidx.compose.material3.TimePickerState, compact: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val outer = LocalDensity.current
        val need = if (state.is24hour) 216.dp else 280.dp
        val shrink = minOf(if (maxWidth < need) maxWidth / need else 1f, if (compact) COMPACT_SHRINK else 1f)
        val inner = Density(outer.density * shrink, minOf(outer.fontScale, MAX_PICKER_FONT_SCALE))
        CompositionLocalProvider(LocalDensity provides inner) {
            // The dial's numbers in the loud face too: thin ones got lost next to the big time.
            val type = MaterialTheme.typography
            MaterialTheme(typography = type.copy(bodyLarge = type.bodyLarge.copy(fontFamily = Loud, fontSize = 18.sp))) {
                TimePicker(state, colors = TimePickerDefaults.colors(selectorColor = Action, clockDialSelectedContentColor = OnAction))
            }
        }
    }
}

private const val COMPACT_SHRINK = 0.8f
private const val MAX_PICKER_FONT_SCALE = 1.3f

private val NAPS = listOf(10, 20, 30, 60)

/** What stops this alarm: the mission, how hard, and whether Sunrex checks on you after. */
@Composable
private fun MissionFold(
    kind: MissionPick.Kind,
    level: Int,
    stillUp: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    onKind: (MissionPick.Kind) -> Unit,
    onLevel: (Int) -> Unit,
    onStillUp: (Boolean) -> Unit,
    onTry: () -> Unit
) {
    val levels = listOf(R.string.level_easy, R.string.level_normal, R.string.level_hard)
    val context = LocalContext.current
    val shakes = remember { canShake(context) }
    Fold(
        stringResource(R.string.mission),
        stringResource(R.string.mission_value, stringResource(missionName(kind)), stringResource(levels[level])),
        open,
        onToggle
    ) {
        ChipRows(MissionPick.Kind.entries, perLine = 3) { k ->
            FilterChip(
                k == kind,
                { onKind(k) },
                { Text(stringResource(missionName(k))) },
                Modifier.heightIn(min = 48.dp),
                enabled = shakes || k != MissionPick.Kind.SHAKE,
                colors = chipColors()
            )
        }
        if (!shakes) Text(stringResource(R.string.mission_no_shake_here), style = MaterialTheme.typography.bodyMedium, color = Soft)
        Text(
            stringResource(
                when (kind) {
                    MissionPick.Kind.MATH -> R.string.mission_about_math
                    MissionPick.Kind.SHAKE -> R.string.mission_about_shake
                    MissionPick.Kind.MEMORY -> R.string.mission_about_memory
                    MissionPick.Kind.TYPE -> R.string.mission_about_type
                    MissionPick.Kind.ANY -> R.string.mission_about_any
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = Soft
        )
        ChipRows(levels.indices.toList()) { l ->
            FilterChip(l == level, { onLevel(l) }, { Text(stringResource(levels[l])) }, Modifier.heightIn(min = 48.dp), colors = chipColors())
        }
        OutlinedButton(onTry, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.mission_try)) }
        SwitchRow(R.string.still_up_title, R.string.still_up_about, stillUp, onStillUp)
    }
}

/** One choice with its reason; the whole row is the switch. */
@Composable
private fun SwitchRow(title: Int, about: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(about), style = MaterialTheme.typography.bodyMedium, color = Soft)
        }
        Switch(checked = on, onCheckedChange = null, colors = switchColors())
    }
}

/** The real mission screen, silent and free to leave, so nobody meets a mission for the first time half asleep. */
@Composable
private fun Practice(pick: MissionPick, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    SunrexTheme(dark = true) {
        // like the real one
        Mission(stringResource(R.string.practice), Snooze(0, 0, 5, 0), null, pick, {}, onDone)
        IconButton(onDone, Modifier.safeDrawingPadding().padding(4.dp)) { Icon(Icons.Filled.Close, stringResource(R.string.practice_end), tint = Ink) }
    }
}

internal fun missionName(k: MissionPick.Kind) = when (k) {
    MissionPick.Kind.MATH -> R.string.mission_math
    MissionPick.Kind.SHAKE -> R.string.mission_shake_name
    MissionPick.Kind.MEMORY -> R.string.mission_memory_name
    MissionPick.Kind.TYPE -> R.string.mission_type_name
    MissionPick.Kind.ANY -> R.string.mission_any_name
}

private fun phoneSoundName(context: Context, uri: String): String? = try {
    RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
} catch (_: Exception) {
    null
}

/** Chips in rows: all on one line, or two per line at large font sizes. Plain Rows: FlowRow cost ~KBs of APK. */
@Composable
private fun <T> ChipRows(items: List<T>, perLine: Int = items.size, chip: @Composable (T) -> Unit) {
    val narrow = LocalConfiguration.current.screenWidthDp < 360
    val perRow = if (LocalDensity.current.fontScale > 1.3f) (if (narrow) 1 else 2) else perLine
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { chip(it) } }
        }
    }
}
