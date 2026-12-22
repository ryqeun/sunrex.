package com.runes.sunrex.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.MathMission
import com.runes.sunrex.alarm.MissionProgress
import com.runes.sunrex.alarm.Snooze
import com.runes.sunrex.alarm.clockText
import java.time.LocalTime

/** Math mission: solve [MathMission.PROBLEMS] sums to stop the alarm. */
@Composable
fun Mission(label: String, snooze: Snooze, ringKey: String, onSnooze: () -> Unit, onSolved: () -> Unit) {
    val context = LocalContext.current
    // rememberSaveable: progress survives rotation, theme changes and the process being killed in the background.
    var snoozing by rememberSaveable { mutableStateOf(false) } // snoozing needs 1 sum, stopping needs all of them
    val needed = if (snoozing) 1 else MathMission.PROBLEMS
    var problem by rememberSaveable(stateSaver = ProblemSaver) { mutableStateOf(MathMission.next()) }
    // Also on disk per ring: after the app is killed the screen may come back without its saved state.
    var solved by rememberSaveable { mutableIntStateOf(MissionProgress.load(context, ringKey)) }
    LaunchedEffect(solved, snoozing) { if (!snoozing) MissionProgress.save(context, ringKey, solved) }
    var typed by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    var misses by remember { mutableIntStateOf(0) } // each one shakes the answer box
    var right by rememberSaveable { mutableStateOf(false) } // a sum just solved, until the next key

    fun submit() {
        if (MathMission.isCorrect(problem, typed)) {
            solved++
            wrong = false
            right = true
            if (solved >= needed) return if (snoozing) onSnooze() else onSolved()
        } else {
            wrong = true
            misses++
            right = false
        }
        problem = MathMission.next()
        typed = ""
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Centred when it fits; scrolls when big fonts (e.g. 200%) make it taller than the screen.
        BoxWithConstraints(Modifier.fillMaxSize().sunrays(MaroonLight.copy(alpha = 0.45f), 0.5f, 0.16f).safeDrawingPadding()) {
            val roomForArt = maxHeight > ART_SMALL_MIN_HEIGHT && LocalDensity.current.fontScale <= ART_MAX_FONT_SCALE
            val artSize = if (maxHeight > ART_MIN_HEIGHT) 96.dp else 64.dp // small phones get a smaller dino, not none
            // A short phone: every key on screen without scrolling while the alarm rings. Snooze waits below the keypad.
            val tight = maxHeight < ROOMY_HEIGHT
            val tiny = maxHeight < TINY_HEIGHT // 320x569dp phones once the system bars took theirs
            val sumSize = if (tiny) 34.sp else 48.sp
            val snoozeControls: @Composable () -> Unit = {
                if (snooze.max > 0 && !snoozing) {
                    if (snooze.left > 0) {
                        OutlinedButton(onClick = {
                            snoozing = true
                            solved = 0
                            typed = ""
                            wrong = false
                            right = false
                            problem = MathMission.next()
                        }) {
                            Text(
                                if (snooze.isLast) {
                                    stringResource(R.string.mission_snooze_last, snooze.minutes)
                                } else {
                                    stringResource(R.string.mission_snooze_left, snooze.minutes, snooze.left)
                                }
                            )
                        }
                    } else {
                        Text(stringResource(R.string.mission_no_snoozes), color = Gold)
                    }
                    Spacer(Modifier.height(8.dp))
                } else if (snoozing) {
                    TextButton(onClick = {
                        snoozing = false
                        solved = 0
                        typed = ""
                        wrong = false
                        right = false
                    }) { Text(stringResource(R.string.mission_never_mind)) }
                }
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(if (tight) 12.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // D3: the roar only where it can't push the keypad off a small screen or a 200% font.
                if (roomForArt) {
                    // D6: Sunrex reacts: roars, rolls its eyes at a wrong answer, yawns at a snooze, runs on the last sum.
                    val mood = when {
                        wrong -> Mood.REALLY
                        right && solved < needed - 1 -> Mood.GLEE
                        snoozing -> Mood.YAWN
                        solved == needed - 1 && needed > 1 -> Mood.RUN
                        else -> Mood.ROAR
                    }
                    Dino(mood, artSize)
                }
                val now = LocalTime.now()
                BigTime(
                    clockText(now.hour, now.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current)),
                    if (tiny) 32.sp else 44.sp,
                    Cream
                )
                Text(label.ifBlank { stringResource(R.string.mission_default_label) }, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                // Progress you can see at a glance: one pip per sum (the sentence below says the same in words).
                Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(needed) { i ->
                        Box(
                            Modifier.size(width = 28.dp, height = 8.dp)
                                .background(if (i < solved) Gold else MaroonLight, MaterialTheme.shapes.extraSmall)
                                .border(1.dp, if (i < solved) Gold else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Progress in words, always on screen (also after a wrong answer), and announced when it moves.
                Text(
                    if (snoozing) {
                        stringResource(R.string.mission_snoozing, snooze.minutes)
                    } else {
                        stringResource(R.string.mission_progress, MathMission.PROBLEMS, solved + 1, MathMission.PROBLEMS)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.height(8.dp))
                // L7: read out as words, and announced each time a new sum appears (a screen reader user can't see it change)
                val sumDesc = stringResource(if (problem.plus) R.string.mission_sum_plus else R.string.mission_sum_minus, problem.a, problem.b)
                Text(
                    "${problem.text} =",
                    fontSize = sumSize,
                    fontFamily = Loud,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.semantics {
                        contentDescription = sumDesc
                        liveRegion = LiveRegionMode.Polite
                    }
                )
                val answerDesc = if (typed.isEmpty()) stringResource(R.string.mission_answer_empty) else stringResource(R.string.mission_answer, typed)
                Surface(
                    shape = AnswerShape,
                    color = MaroonDeep,
                    border = BorderStroke(3.dp, if (wrong) MaterialTheme.colorScheme.error else Gold),
                    modifier = Modifier.padding(top = 4.dp).shakeNo(misses).widthIn(min = 140.dp)
                ) {
                    Text(
                        typed.ifEmpty { "?" },
                        fontSize = sumSize,
                        fontFamily = Loud,
                        fontWeight = FontWeight.Black,
                        color = Gold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics {
                            contentDescription = answerDesc
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }
                // What the answer box is doing, in words, never by colour alone: waiting, ready to check, wrong, right.
                // Only wrong and right are announced; while typing, each key already speaks its digit.
                val (hint, loud) = when {
                    wrong -> stringResource(R.string.mission_wrong) to true
                    right -> stringResource(R.string.mission_right) to true
                    typed.isEmpty() -> stringResource(R.string.mission_type) to false
                    else -> stringResource(R.string.mission_check) to false
                }
                Text(
                    hint,
                    Modifier.padding(top = 8.dp).then(if (loud) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (wrong || right) Gold else MaterialTheme.colorScheme.onBackground,
                    fontWeight = if (wrong || right) FontWeight.Bold else null,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(if (tiny) 8.dp else 16.dp))
                if (!tight) snoozeControls()
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
                rows.forEach { row ->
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
                                    if (key != "✓") {
                                        wrong = false
                                        right = false
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = if (tight) 52.dp else 64.dp),
                                shape = KeyShapes[key[0].code % KeyShapes.size],
                                border = Marker,
                                // ✓ looks unavailable until there is something to check. Only looks: a real disabled
                                // button drops focus while focused, and the focus move that follows could still be
                                // running when the solved screen goes away (monkey crash, e2e run 50455588665).
                                colors = if (key == "✓" && typed.isEmpty()) {
                                    ButtonDefaults.buttonColors(containerColor = MaroonLight, contentColor = Cream.copy(alpha = 0.5f))
                                } else if (key == "✓") {
                                    ButtonDefaults.buttonColors()
                                } else {
                                    ButtonDefaults.buttonColors(containerColor = MaroonLight, contentColor = Cream)
                                }
                            ) {
                                // L7: on the text, so it merges into the button: the clickable node itself says "1"
                                Text(key, Modifier.semantics { contentDescription = desc }, fontSize = 28.sp, fontFamily = Loud, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (tight) snoozeControls()
            }
        }
    }
}

private val ProblemSaver = listSaver<MathMission.Problem, Int>(
    save = { listOf(it.a, it.b, if (it.plus) 1 else 0) },
    restore = { MathMission.Problem(it[0], it[1], it[2] == 1) }
)

private val AnswerShape = InkShape(20.dp, 2)
private val KeyShapes = List(5) { InkShape(20.dp, it) } // neighbours differ: 1 2 3 4 5
private val ART_MIN_HEIGHT = 680.dp
private val ART_SMALL_MIN_HEIGHT = 620.dp
private val ROOMY_HEIGHT = 770.dp // the full-size keys, snooze and a dino need this much
private val TINY_HEIGHT = 550.dp
private const val ART_MAX_FONT_SCALE = 1.3f
