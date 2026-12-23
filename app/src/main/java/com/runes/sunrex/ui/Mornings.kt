package com.runes.sunrex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import java.time.LocalDate

/** The mornings you won: five weeks as a wall of suns, and the few numbers worth knowing. All of it stays on the phone. */
@Composable
fun MorningsScreen(onBack: () -> Unit, today: LocalDate = LocalDate.now()) {
    val context = LocalContext.current
    val wins = remember { Wins.read(context) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                Text(stringResource(R.string.mornings_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            Row(Modifier.padding(start = 24.dp, end = 28.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(bottom = 20.dp)) {
                    BigTime("${wins.streak}", 88.sp, Accent)
                    Text(stringResource(R.string.mornings_streak), style = MaterialTheme.typography.titleMedium)
                }
                Dino(if (wins.streak > 0) Mood.PROUD else Mood.DEADPAN, HERO_ART)
            }
            Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = MaterialTheme.shapes.medium, color = Card) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Monday first; the last row is this week.
                    val start = today.minusDays(today.dayOfWeek.value - 1L).minusWeeks(WEEKS - 1L)
                    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(7) { d ->
                            Text(
                                dayName(d, java.time.format.TextStyle.NARROW),
                                Modifier.weight(1f),
                                color = Soft,
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                    val said = stringResource(R.string.mornings_grid, wins.days.keys.count { it >= start.toEpochDay() })
                    Column(Modifier.clearAndSetSemantics { contentDescription = said }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(WEEKS) { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                repeat(7) { d ->
                                    val day = start.plusDays(w * 7L + d)
                                    // A win is a full sun, a missed day only its rim: a gap in the row is a gap you can see.
                                    val sun = when {
                                        day.toEpochDay() in wins.days -> Modifier.background(Action, CircleShape)
                                        day.isAfter(today) -> Modifier
                                        else -> Modifier.border(2.dp, Soft.copy(alpha = 0.5f), CircleShape)
                                    }
                                    Box(Modifier.weight(1f).aspectRatio(1f).then(sun))
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val next = MILESTONES.firstOrNull { it > wins.best }
                MILESTONES.forEach { m ->
                    val won = wins.best >= m
                    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(72.dp).background(if (won) Good else Quiet, CircleShape), contentAlignment = Alignment.Center) {
                            BigTime("$m", 24.sp, if (won) Wall else Soft)
                        }
                        Text(
                            when {
                                won -> stringResource(R.string.milestone_won)
                                else -> stringResource(R.string.milestone_left, m - wins.streak)
                            },
                            Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (m == next) Accent else Soft
                        )
                    }
                }
            }
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact(stringResource(R.string.mornings_total), "${wins.total}")
                Fact(stringResource(R.string.mornings_best), "${wins.best}")
                val took = wins.days.values.filter { it > 0 }.sorted()
                if (took.isNotEmpty()) Fact(stringResource(R.string.mornings_time), secondsText(took[took.size / 2]))
            }
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Soft)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun secondsText(s: Int) = if (s < 60) stringResource(R.string.seconds, s) else stringResource(R.string.minutes_seconds, s / 60, s % 60)

private const val WEEKS = 5
private val MILESTONES = listOf(7, 30, 100)
