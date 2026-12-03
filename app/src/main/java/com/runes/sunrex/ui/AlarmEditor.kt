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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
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

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onSave(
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
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TimePicker(state = time)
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
                                border = BorderStroke(1.dp, Gold),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text(letter) }
                            }
                        }
                    }
                }
                Text(daysText(days))
                Text(stringResource(R.string.sound), style = MaterialTheme.typography.titleSmall)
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
                        Text(stringResource(s.nameRes))
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = Sounds.builtIn(sound) == null, onClick = null)
                    TextButton(onClick = {
                        picker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false) // "default" can be silent on some phones
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        )
                    }) {
                        Text(
                            if (Sounds.builtIn(sound) == null) {
                                stringResource(R.string.phone_sound_named, phoneSoundName(context, sound) ?: stringResource(R.string.phone_sound_chosen))
                            } else {
                                stringResource(R.string.phone_sound)
                            }
                        )
                    }
                }
                Text(stringResource(R.string.snooze), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 2, 3).forEach { n ->
                        FilterChip(
                            selected = snoozeCount == n,
                            onClick = { snoozeCount = n },
                            label = { Text(if (n == 0) stringResource(R.string.off) else stringResource(R.string.snooze_times, n)) }
                        )
                    }
                }
                if (snoozeCount > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10).forEach { m ->
                            FilterChip(selected = snoozeMinutes == m, onClick = {
                                snoozeMinutes = m
                            }, label = { Text(stringResource(R.string.unit_minutes, m)) })
                        }
                    }
                }
                Text(
                    if (snoozeCount == 0) stringResource(R.string.snooze_off_hint) else stringResource(R.string.snooze_on_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text(stringResource(R.string.label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}

private fun phoneSoundName(context: Context, uri: String): String? = try {
    RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
} catch (_: Exception) {
    null
}
