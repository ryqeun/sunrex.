package com.runes.sunrex.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.Sounds
import com.runes.sunrex.data.Alarm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditor(initial: Alarm, onDismiss: () -> Unit, onSave: (Alarm) -> Unit, onDelete: (() -> Unit)?) {
    val time = rememberTimePickerState(initial.hour, initial.minute, is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    var days by remember { mutableIntStateOf(initial.days) }
    var label by remember { mutableStateOf(initial.label) }
    var sound by remember { mutableStateOf(initial.sound) }
    var snoozeCount by remember { mutableIntStateOf(initial.snoozeCount) }
    var snoozeMinutes by remember { mutableIntStateOf(initial.snoozeMinutes) }
    val context = LocalContext.current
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

    fun save() = onSave(
        initial.copy(
            hour = time.hour,
            minute = time.minute,
            days = days,
            label = label.trim(),
            sound = sound,
            snoozeCount = snoozeCount,
            snoozeMinutes = snoozeMinutes,
            enabled = true
        )
    )

    // A full screen, not a dialog: the clock, days, sound and snooze each get room to breathe, and Save is always in
    // the same corner (it used to sit at the bottom of a scrolling dialog, under the label field).
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) }
                    Text(
                        stringResource(if (initial.id == 0L) R.string.new_alarm else R.string.edit_alarm),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(onClick = { save() }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.save)) }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = time) }
                    val at = AlarmScheduler.nextRing(time.hour, time.minute, days, 0L)
                    Text(
                        stringResource(
                            R.string.editor_next,
                            dayLabel(at, System.currentTimeMillis()),
                            localizedDuration(
                                context,
                                at - System.currentTimeMillis()
                            )
                        ),
                        Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Gold,
                        textAlign = TextAlign.Center
                    )
                    Section(stringResource(R.string.repeat)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            for (i in 0..6) {
                                val letter = dayName(i, java.time.format.TextStyle.NARROW)
                                val fullName = dayName(i, java.time.format.TextStyle.FULL)
                                val bit = 1 shl i
                                val on = days and bit != 0
                                // Whole 48dp-tall cell is the touch target; TalkBack reads "Monday, checked".
                                Box(
                                    Modifier.weight(1f).heightIn(min = 48.dp)
                                        .toggleable(value = on, role = Role.Checkbox, onValueChange = { days = days xor bit })
                                        .semantics { contentDescription = fullName },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (on) Gold else Color.Transparent,
                                        contentColor = if (on) MaroonDeep else Cream,
                                        border = BorderStroke(1.5.dp, if (on) Gold else MaterialTheme.colorScheme.outline),
                                        // Shrinks on narrow phones so the seven circles never touch.
                                        modifier = Modifier.padding(2.dp).widthIn(max = 40.dp).fillMaxWidth().aspectRatio(1f)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) { Text(letter, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                        Text(daysText(days), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Section(stringResource(R.string.sound)) {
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
                    }
                    Section(stringResource(R.string.snooze)) {
                        ChipRows(listOf(0, 1, 2, 3)) { n ->
                            FilterChip(
                                selected = snoozeCount == n,
                                onClick = { snoozeCount = n },
                                label = { Text(if (n == 0) stringResource(R.string.off) else stringResource(R.string.snooze_times, n)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                        if (snoozeCount > 0) {
                            ChipRows(listOf(5, 10)) { m ->
                                FilterChip(
                                    selected = snoozeMinutes == m,
                                    onClick = { snoozeMinutes = m },
                                    label = { Text(stringResource(R.string.unit_minutes, m)) },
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
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(40) },
                        label = { Text(stringResource(R.string.label)) },
                        placeholder = { Text(stringResource(R.string.mission_default_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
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
}

/** A titled block of the editor. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title.uppercase(), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = Gold)
        content()
    }
}

private fun phoneSoundName(context: Context, uri: String): String? = try {
    RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
} catch (_: Exception) {
    null
}

/** Chips in rows: all on one line, or two per line at large font sizes. Plain Rows: FlowRow cost ~KBs of APK. */
@Composable
private fun <T> ChipRows(items: List<T>, chip: @Composable (T) -> Unit) {
    val perRow = if (LocalDensity.current.fontScale > 1.3f) 2 else items.size
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { chip(it) } }
        }
    }
}
