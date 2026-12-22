package com.runes.sunrex.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.MathMission

/** Sums: the sum, its answer beside it, and a keypad. */
@Composable
internal fun Sums(level: Int, tight: Boolean, going: Going, onGoing: (Going) -> Unit, onStep: () -> Unit) {
    var problem by rememberSaveable(stateSaver = ProblemSaver) { mutableStateOf(MathMission.next(level = level)) }
    var typed by rememberSaveable { mutableStateOf("") }
    var misses by remember { mutableIntStateOf(0) } // each one shakes the answer box

    fun submit() {
        val ok = MathMission.isCorrect(problem, typed)
        if (!ok) {
            onGoing(Going.WRONG)
            misses++
        }
        problem = MathMission.next(level = level)
        typed = ""
        if (ok) onStep()
    }

    val size = (if (tight) 34.sp else 42.sp).capped()
    // L7: read out as words, and announced each time a new sum appears (a screen reader user can't see it change)
    val sumDesc = stringResource(
        when (problem.op) {
            MathMission.PLUS -> R.string.mission_sum_plus
            MathMission.MINUS -> R.string.mission_sum_minus
            else -> R.string.mission_sum_times
        },
        problem.a,
        problem.b
    )
    val sum: @Composable () -> Unit = {
        Text(
            "${problem.text} =",
            fontSize = size,
            lineHeight = size * 1.1f,
            fontFamily = Loud,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.semantics {
                contentDescription = sumDesc
                liveRegion = LiveRegionMode.Polite
            }
        )
    }
    val answerDesc = if (typed.isEmpty()) stringResource(R.string.mission_answer_empty) else stringResource(R.string.mission_answer, typed)
    val answer: @Composable () -> Unit = {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaroonDeep,
            border = BorderStroke(2.dp, if (going == Going.WRONG) MaterialTheme.colorScheme.error else Gold),
            modifier = Modifier.shakeNo(misses).widthIn(min = if (tight) 76.dp else 92.dp)
        ) {
            Text(
                typed.ifEmpty { "?" },
                fontSize = size,
                lineHeight = size * 1.1f,
                fontFamily = Loud,
                fontWeight = FontWeight.Black,
                color = if (typed.isEmpty()) Gold.copy(alpha = 0.6f) else Gold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics {
                    contentDescription = answerDesc
                    liveRegion = LiveRegionMode.Polite
                }
            )
        }
    }
    Spacer(Modifier.height(if (tight) 6.dp else 16.dp))
    if (LocalDensity.current.fontScale > STACK_ABOVE) {
        sum()
        answer()
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            sum()
            answer()
        }
    }
    // What the answer box is doing, in words, never by colour alone: waiting, ready to check, wrong, right.
    // Only wrong and right are announced; while typing, each key already speaks its digit.
    val hint = when {
        going == Going.WRONG -> R.string.mission_wrong
        going == Going.RIGHT -> R.string.mission_right
        typed.isEmpty() -> R.string.mission_type
        else -> R.string.mission_check
    }
    Text(
        stringResource(hint),
        Modifier.padding(top = 8.dp, bottom = if (tight) 8.dp else 16.dp)
            .then(if (going != Going.NONE) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
        style = MaterialTheme.typography.bodyMedium,
        color = if (going != Going.NONE) Gold else Soft,
        textAlign = TextAlign.Center
    )
    KEYS.forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
                val desc = when (key) {
                    "⌫" -> stringResource(R.string.key_delete)
                    "✓" -> stringResource(R.string.key_submit)
                    else -> key
                }
                Button(
                    onClick = {
                        when (key) {
                            "⌫" -> typed = typed.dropLast(1)
                            "✓" -> if (typed.isNotEmpty()) submit()
                            else -> if (typed.length < 4) typed += key
                        }
                        // Sunrex's glare or cheer lasts until the next key, not the whole next sum.
                        if (key != "✓") onGoing(Going.NONE)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = if (tight) 52.dp else 64.dp),
                    shape = MaterialTheme.shapes.medium,
                    // ✓ looks unavailable until there is something to check. Only looks: a real disabled button drops
                    // focus while focused, and the focus move that follows could still be running when the solved screen
                    // goes away (monkey crash, e2e run 50455588665).
                    colors = when {
                        key == "✓" && typed.isNotEmpty() -> ButtonDefaults.buttonColors()
                        key == "✓" -> ButtonDefaults.buttonColors(containerColor = MaroonDeep, contentColor = Soft)
                        else -> ButtonDefaults.buttonColors(containerColor = MaroonLight, contentColor = Cream)
                    }
                ) {
                    // L7: on the text, so it merges into the button: the clickable node itself says "1"
                    Text(key, Modifier.semantics { contentDescription = desc }, fontSize = 26.sp, fontFamily = Loud, fontWeight = FontWeight.Black)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private val KEYS = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
private const val STACK_ABOVE = 1.3f

private val ProblemSaver = listSaver<MathMission.Problem, Int>(
    save = { listOf(it.a, it.b, it.op.code) },
    restore = { MathMission.Problem(it[0], it[1], it[2].toChar()) }
)
