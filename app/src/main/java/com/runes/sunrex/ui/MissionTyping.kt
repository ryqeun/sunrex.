package com.runes.sunrex.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.TypingMission

/** Copy Sunrex's sentence. No button: it is done the moment it is right, and a typo says so at once. */
@Composable
internal fun Typing(tight: Boolean, onGoing: (Going) -> Unit, onStep: () -> Unit) {
    val all = stringArrayResource(R.array.type_sentences).toList()
    var sentence by rememberSaveable { mutableStateOf(TypingMission.pick(all, null)) }
    var typed by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } } // the keyboard comes up by itself
    val typo = !TypingMission.onTrack(sentence, typed)
    Text(
        sentence,
        Modifier.padding(top = if (tight) 8.dp else 24.dp, bottom = if (tight) 8.dp else 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        fontFamily = Loud,
        fontSize = if (tight) 22.sp else 28.sp,
        lineHeight = if (tight) 28.sp else 36.sp,
        textAlign = TextAlign.Center
    )
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it.take(MAX)
            if (TypingMission.isRight(sentence, typed)) {
                sentence = TypingMission.pick(all, sentence)
                typed = ""
                onStep()
            } else {
                onGoing(if (TypingMission.onTrack(sentence, typed)) Going.NONE else Going.WRONG)
            }
        },
        label = { Text(stringResource(R.string.mission_type_here)) },
        isError = typo,
        singleLine = true,
        // No suggestions: tapping three words is not waking up.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Text),
        modifier = Modifier.fillMaxWidth().focusRequester(focus)
    )
    Text(
        stringResource(if (typo) R.string.mission_typo else R.string.mission_type_hint),
        Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = if (typo) Accent else Soft,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(if (tight) 8.dp else 24.dp))
}

private const val MAX = 80
