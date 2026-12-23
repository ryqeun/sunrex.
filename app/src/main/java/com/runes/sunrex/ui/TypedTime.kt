package com.runes.sunrex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R

/**
 * Hour of the day (0 to 23) for what was typed, or null if it is no hour. A 24-hour number typed on an AM/PM phone
 * ("19") is understood too; the AM/PM buttons then follow it.
 */
internal fun typedHour(text: String, is24: Boolean, pm: Boolean): Int? {
    val n = text.toIntOrNull() ?: return null
    return if (is24 || n == 0 || n > 12) n.takeIf { it in 0..23 } else n % 12 + (if (pm) 12 else 0)
}

internal fun typedMinute(text: String): Int? = text.toIntOrNull()?.takeIf { it in 0..59 }

/** What the hour box shows for [hour] on this phone's clock. */
internal fun hourText(hour: Int, is24: Boolean) = if (is24) "%02d".format(hour) else ((hour + 11) % 12 + 1).toString()

/**
 * The time as two boxes to type in, for anyone the dial is too fiddly for (big fonts, shaky hands). Tapping a box
 * empties it and the time already set shows faintly behind; left empty, that time stays. [onBad]: true while a box
 * holds something that is no time, so it can't be saved by accident.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypedTime(state: TimePickerState, onBad: (Boolean) -> Unit) {
    var h by remember { mutableStateOf("") }
    var m by remember { mutableStateOf("") }
    val toMinutes = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    // AM or PM as last chosen, not as the half-typed hour has it: "0" on the way to "08" must not turn 9 PM into 8 AM.
    var pm by remember { mutableStateOf(state.hour >= 12) }
    // The time before the box being typed in was touched: what an empty box or a wrong number goes back to.
    var hourBefore by remember { mutableIntStateOf(state.hour) }
    var minuteBefore by remember { mutableIntStateOf(state.minute) }
    fun waiting() = h.isEmpty() || (h == "0" && !state.is24hour) // nothing to go by yet
    fun badHour() = !waiting() && typedHour(h, state.is24hour, pm) == null
    fun badMinute() = m.isNotEmpty() && typedMinute(m) == null
    fun typeHour(text: String) {
        h = text
        state.hour = (if (waiting()) null else typedHour(h, state.is24hour, pm)) ?: hourBefore
        onBad(badHour() || badMinute())
    }
    fun typeMinute(text: String) {
        m = text
        state.minute = typedMinute(m) ?: minuteBefore
        onBad(badHour() || badMinute())
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Digits(h, hourText(state.hour, state.is24hour), R.string.hour, badHour(), ImeAction.Next, Modifier.weight(1f), { hourBefore = state.hour }) {
                typeHour(it)
                // Two digits, or one that can't start a longer hour: on to the minutes.
                if (!badHour() && (it.length == 2 || it.take(1) > "2")) toMinutes.requestFocus()
            }
            Digits(m, "%02d".format(state.minute), R.string.minute, badMinute(), ImeAction.Done, Modifier.weight(1f).focusRequester(toMinutes), {
                minuteBefore =
                    state.minute
            }) {
                typeMinute(it)
                if (it.length == 2 && !badMinute()) focus.clearFocus() // done: the keyboard makes room for the rest
            }
        }
        if (!state.is24hour) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(false to R.string.am, true to R.string.pm).forEach { (isPm, name) ->
                    FilterChip(
                        selected = (state.hour >= 12) == isPm,
                        onClick = {
                            pm = isPm
                            hourBefore = state.hour % 12 + (if (isPm) 12 else 0)
                            typeHour("") // the box now shows the hour as it is on this clock, not a typed "19" beside AM
                        },
                        label = { Text(stringResource(name), style = MaterialTheme.typography.titleMedium) },
                        colors = chipColors(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

/** One box of up to two digits. Its label is what TalkBack reads: "Hour", "Minute". */
@Composable
private fun Digits(text: String, now: String, label: Int, bad: Boolean, action: ImeAction, modifier: Modifier, onStart: () -> Unit, onType: (String) -> Unit) {
    val big = MaterialTheme.typography.displaySmall.copy(textAlign = TextAlign.Center)
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = if (focused) text else text.ifEmpty { now },
        // A full box starts over at the next digit, so a wrong number needs no deleting.
        onValueChange = { typed -> onType(typed.filter { it in '0'..'9' }.let { if (it.length > 2) it.removePrefix(text) else it }.take(2)) },
        label = { Text(stringResource(label)) },
        placeholder = { Text(now, Modifier.fillMaxWidth(), style = big, color = MaterialTheme.colorScheme.outline) },
        isError = bad,
        singleLine = true,
        textStyle = big,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = action),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier.onFocusChanged {
            if (it.isFocused && !focused) {
                if (!bad) onStart()
                onType("")
            }
            focused = it.isFocused
        }
    )
}

/** Gold when chosen, like the day circles and the dial: the default was a shade so close to the background it looked off. */
@Composable
internal fun chipColors() = FilterChipDefaults.filterChipColors(selectedContainerColor = Action, selectedLabelColor = OnAction)
