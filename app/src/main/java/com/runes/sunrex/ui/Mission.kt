package com.runes.sunrex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.MathMission
import com.runes.sunrex.alarm.MissionPick
import com.runes.sunrex.alarm.MissionProgress
import com.runes.sunrex.alarm.Snooze
import com.runes.sunrex.alarm.canShake
import com.runes.sunrex.alarm.clockText
import java.time.LocalTime
import kotlinx.coroutines.delay

/** How a mission is going: decides Sunrex's face. */
internal enum class Going { NONE, RIGHT, WRONG }

/**
 * The ring screen. Top: the time and Sunrex, standing on the edge of the panel. Panel: one mission ([MissionPick]), and
 * below it the only other thing you may do, snooze. Snoozing always costs one normal sum, whatever the mission is.
 * Without a [ringKey] it is only practice: nothing is remembered.
 */
@Composable
fun Mission(label: String, snooze: Snooze, ringKey: String?, chosen: MissionPick = MissionPick(), onSnooze: () -> Unit, onSolved: () -> Unit) {
    val context = LocalContext.current
    val pick = remember(ringKey, chosen) { chosen.settled(ringKey ?: "${System.nanoTime()}") }
    // rememberSaveable: progress survives rotation, theme changes and the process being killed in the background.
    var snoozing by rememberSaveable { mutableStateOf(false) }
    // Shaking or memory can be impossible for someone, or on some phone: sums always are the way out, never a shorter one.
    var sumsInstead by rememberSaveable { mutableStateOf(false) }
    // A phone that can't feel shaking gets the sums by itself: nobody half asleep should have to find that out.
    var noShake by rememberSaveable { mutableStateOf(pick.kind == MissionPick.Kind.SHAKE && !canShake(context)) }
    val swapped = sumsInstead || noShake
    val kind = if (snoozing || swapped) MissionPick.Kind.MATH else pick.kind
    val level = if (snoozing || (swapped && pick.level < MissionPick.NORMAL)) MissionPick.NORMAL else pick.level
    val needed = if (snoozing) 1 else MissionKinds.needed(kind, level)
    // Also on disk per ring: after the app is killed the screen may come back without its saved state.
    var solved by rememberSaveable { mutableIntStateOf(ringKey?.let { MissionProgress.load(context, it) } ?: 0) }
    LaunchedEffect(solved, snoozing) { if (!snoozing && ringKey != null) MissionProgress.save(context, ringKey, solved) }
    var going by remember { mutableStateOf(Going.NONE) }

    fun step() {
        solved++
        going = Going.RIGHT
        if (solved >= needed) if (snoozing) onSnooze() else onSolved()
    }

    Surface(Modifier.fillMaxSize(), color = Wine, contentColor = Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val bigFont = LocalDensity.current.fontScale > BIG_FONT
            val tight = maxHeight < TIGHT_BELOW
            // What is left above a full-size keypad goes to Sunrex; a short phone gets a small one, then none.
            val art = if (bigFont) 0.dp else (maxHeight - if (tight) TIGHT_PANEL_NEEDS else PANEL_NEEDS).coerceAtMost(ART_MAX).takeIf { it >= ART_MIN } ?: 0.dp
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                verticalArrangement = Arrangement.Bottom // Sunrex stands on the panel, whatever its height
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = STATUS_BAR).then(
                        if (art >
                            0.dp
                        ) {
                            Modifier.sunburst(0.76f, art * 0.6f, art * 1.15f, 1f)
                        } else {
                            Modifier
                        }
                    ).padding(start = 24.dp, end = 28.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(vertical = if (tight) 4.dp else 12.dp)) {
                        var minute by remember { mutableLongStateOf(0L) } // the clock on the ring screen keeps going
                        LaunchedEffect(Unit) {
                            while (true) {
                                delay(CLOCK_TICK_MS)
                                minute++
                            }
                        }
                        val now = remember(minute) { LocalTime.now() }
                        BigTime(
                            clockText(now.hour, now.minute, android.text.format.DateFormat.is24HourFormat(context)),
                            if (tight) 34.sp else 46.sp,
                            Ink
                        )
                        Text(
                            label.ifBlank { stringResource(R.string.mission_default_label) },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (art > 0.dp) {
                        Dino(
                            when {
                                going == Going.WRONG -> Mood.REALLY
                                snoozing -> Mood.YAWN
                                going == Going.RIGHT && kind != MissionPick.Kind.SHAKE -> Mood.GLEE
                                solved == needed - 1 && needed > 1 -> Mood.PANIC
                                else -> Mood.ROAR
                            },
                            art
                        )
                    }
                }
                Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = Wall) {
                    Column(
                        Modifier.fillMaxWidth().safeBottom().padding(horizontal = if (tight) 12.dp else 20.dp).padding(top = if (tight) 10.dp else 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (kind != MissionPick.Kind.SHAKE) Pips(solved, needed)
                        Text(
                            if (snoozing) stringResource(R.string.mission_snoozing, snooze.minutes) else MissionKinds.progress(kind, solved, needed),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            // Announced when it moves, except each single shake.
                            modifier = Modifier.padding(top = 8.dp).then(
                                if (kind == MissionPick.Kind.SHAKE) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        )
                        if (noShake && !snoozing) {
                            Text(
                                stringResource(R.string.mission_no_sensor),
                                Modifier.padding(top = 4.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Soft,
                                textAlign = TextAlign.Center
                            )
                        }
                        androidx.compose.runtime.key(kind, snoozing) {
                            when (kind) {
                                MissionPick.Kind.MATH -> Sums(level, tight, going, { going = it }) { step() }

                                MissionPick.Kind.SHAKE -> Shakes(solved, needed, tight, {
                                    solved = 0
                                    noShake = true
                                }) { step() }

                                MissionPick.Kind.MEMORY -> Memory(level, tight, going, { going = it }) { step() }

                                else -> Typing(tight, { going = it }) { step() }
                            }
                        }
                        if (kind != MissionPick.Kind.MATH) {
                            OutlinedButton(onClick = {
                                sumsInstead = true
                                solved = 0
                                going = Going.NONE
                            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.mission_sums_instead)) }
                        }
                        if (snooze.max > 0 && !snoozing) {
                            if (snooze.left > 0) {
                                // A real button, well clear of the other one: found without reading, not hit by accident.
                                Button(
                                    onClick = {
                                        snoozing = true
                                        solved = 0
                                        going = Going.NONE
                                    },
                                    Modifier.padding(
                                        top = if (tight &&
                                            kind == MissionPick.Kind.MATH
                                        ) {
                                            4.dp
                                        } else {
                                            16.dp
                                        }
                                    ).fillMaxWidth().heightIn(min = 48.dp),
                                    colors = quietButton()
                                ) {
                                    Text(
                                        if (snooze.isLast) {
                                            stringResource(R.string.mission_snooze_last, snooze.minutes)
                                        } else {
                                            stringResource(R.string.mission_snooze_left, snooze.minutes, snooze.left)
                                        }
                                    )
                                }
                            } else {
                                Text(stringResource(R.string.mission_no_snoozes), Modifier.padding(8.dp), color = Soft)
                            }
                        } else if (snoozing) {
                            TextButton(onClick = {
                                snoozing = false
                                // Nothing was saved while snoozing: what was already solved is still there.
                                solved = ringKey?.let { MissionProgress.load(context, it) } ?: 0
                                going = Going.NONE
                            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.mission_never_mind)) }
                        }
                        Spacer(Modifier.height(if (tight) 8.dp else 20.dp)) // up from the swipe-home bar
                    }
                }
            }
        }
    }
}

/** Progress at a glance: one disc per step, filled when done. The sentence below says the same in words. */
@Composable
private fun Pips(solved: Int, needed: Int) {
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(needed) { i ->
            val done = i < solved
            Box(Modifier.pop(done).size(14.dp).background(if (done) Action else Key, CircleShape))
        }
    }
}

/** What each mission asks for. */
internal object MissionKinds {
    private val SHAKES = listOf(15, 30, 50)
    private const val ROUNDS = 3

    fun needed(kind: MissionPick.Kind, level: Int) = when (kind) {
        MissionPick.Kind.MATH -> MathMission.PROBLEMS
        MissionPick.Kind.SHAKE -> SHAKES[level.coerceIn(SHAKES.indices)]
        MissionPick.Kind.MEMORY -> ROUNDS
        else -> level.coerceIn(MissionPick.EASY, MissionPick.HARD) + 1 // sentences
    }

    @Composable
    fun progress(kind: MissionPick.Kind, solved: Int, needed: Int) = when (kind) {
        MissionPick.Kind.MATH -> stringResource(R.string.mission_progress, needed, solved + 1, needed)
        MissionPick.Kind.SHAKE -> stringResource(R.string.mission_shake)
        MissionPick.Kind.MEMORY -> stringResource(R.string.mission_memory, solved + 1, needed)
        else -> stringResource(R.string.mission_typing, solved + 1, needed)
    }
}

/** The panel runs under the navigation bar; its content doesn't. */
@Composable
private fun Modifier.safeBottom(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

private val PanelShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
private val STATUS_BAR = 40.dp
private val PANEL_NEEDS: Dp = 648.dp
private val TIGHT_PANEL_NEEDS = 523.dp
private val ART_MAX = 190.dp
private val ART_MIN = 56.dp
private val TIGHT_BELOW = 700.dp
private const val BIG_FONT = 1.3f
private const val CLOCK_TICK_MS = 5_000L
