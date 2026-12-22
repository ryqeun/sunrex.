package com.runes.sunrex.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.data.Alarm
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.delay

/** What the home card says, worked out from the alarms, the setup warnings and the last morning won. */
internal sealed interface HomeMood {
    data object Empty : HomeMood
    data object Killed : HomeMood
    data object Fix : HomeMood
    data object AllOff : HomeMood
    data class Won(val at: Long, val streak: Int, val next: Long?) : HomeMood
    data class Next(val at: Long, val night: Boolean) : HomeMood
}

internal fun homeMood(alarms: List<Alarm>, warnings: List<PermissionState.Item>, wins: Wins.State, now: Long): HomeMood {
    val next = alarms.filter { it.enabled }.minOfOrNull { AlarmScheduler.nextRing(it.hour, it.minute, it.days, it.skipAt) }
    val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
    return when {
        PermissionState.Item.NOT_KILLED in warnings -> HomeMood.Killed
        alarms.isEmpty() -> HomeMood.Empty
        warnings.isNotEmpty() -> HomeMood.Fix
        wins.lastAt in (now - WON_FOR_MS)..now -> HomeMood.Won(wins.lastAt, wins.streak.coerceAtLeast(1), next)
        next == null -> HomeMood.AllOff
        else -> HomeMood.Next(next, hour >= NIGHT_FROM || hour < NIGHT_UNTIL)
    }
}

private const val WON_FOR_MS = 3 * 60 * 60 * 1000L
private const val NIGHT_FROM = 21
private const val NIGHT_UNTIL = 5
private const val TICK_MS = 30_000L
private const val POKE_SHOW_MS = 2_500L

/** D6: the top of the home screen. Sunrex shows how things stand; poke it for a line. */
@Composable
fun HomeHero(alarms: List<Alarm>, warnings: List<PermissionState.Item>, onAdd: () -> Unit = {}, onTest: () -> Unit = {}) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(TICK_MS)
            now = System.currentTimeMillis()
        }
    }
    val wins = remember(now) { Wins.read(context, now) }
    val state = homeMood(alarms, warnings, wins, now)
    val lines = stringArrayResource(R.array.dino_lines)
    var pokes by remember { mutableIntStateOf(0) }
    var showing by remember { mutableIntStateOf(-1) }
    LaunchedEffect(showing) {
        if (showing >= 0) {
            delay(POKE_SHOW_MS)
            showing = -1
        }
    }
    val time = { at: Long -> DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at)) }
    val (mood, title, hint) = when (state) {
        HomeMood.Empty -> Triple(Mood.DEADPAN, stringResource(R.string.empty_list), stringResource(R.string.home_empty_hint))

        HomeMood.Killed -> Triple(Mood.PANIC, stringResource(R.string.home_killed), stringResource(R.string.home_killed_hint))

        HomeMood.Fix -> Triple(Mood.SWEAT, stringResource(R.string.home_fix), stringResource(R.string.home_fix_hint))

        HomeMood.AllOff -> Triple(Mood.SLEEPING, stringResource(R.string.home_all_off), stringResource(R.string.home_all_off_hint))

        is HomeMood.Won -> Triple(
            if (state.streak >= 3) Mood.PROUD else Mood.GLEE,
            pluralStringResource(R.plurals.home_won, state.streak, time(state.at), state.streak),
            state.next?.let { stringResource(R.string.home_next, localizedDuration(context, it - now)) } ?: stringResource(R.string.home_won_hint)
        )

        is HomeMood.Next -> Triple(
            if (state.night) Mood.YAWN else Mood.GRIN,
            stringResource(if (state.night) R.string.home_next_night else R.string.home_next, localizedDuration(context, state.at - now)),
            stringResource(R.string.home_next_when, dayLabel(state.at, now), time(state.at))
        )
    }
    Card(
        Modifier.fillMaxWidth(),
        shape = HeroShape,
        border = Marker,
        colors = CardDefaults.cardColors(containerColor = MaroonDeep)
    ) {
        Column(Modifier.sunrays(MaroonLight.copy(alpha = 0.55f), 0.82f, 0.45f).padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    val big = MaterialTheme.typography.headlineSmall
                    Text(title, style = big.copy(fontSize = big.fontSize.capped(), lineHeight = big.lineHeight.capped()), color = Cream)
                    AnimatedContent(showing, label = "line") { s ->
                        Text(
                            if (s >= 0) lines[s] else hint,
                            // Only a poke's line is announced. The countdown above changes every minute; a live region
                            // here would make TalkBack read the whole card again each time.
                            Modifier.padding(top = 6.dp).then(if (s >= 0) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (s >= 0) Gold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Dino(if (showing >= 0) Mood.GIGGLE else mood, if (LocalDensity.current.fontScale > 1.3f) HERO_ART_SMALL else HERO_ART) {
                    showing = pokes % lines.size
                    pokes++
                }
            }
            Spacer(Modifier.height(12.dp))
            val empty = alarms.isEmpty()
            if (empty) {
                // A newcomer's first job is an alarm, so it gets the big labelled button; the + below stays as the
                // shortcut. The icon is decoration: the button's text names it, and only the + says "Add alarm" by
                // description.
                Button(
                    onClick = onAdd,
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp).heightIn(min = 56.dp),
                    shape = BigButtonShape,
                    border = Marker,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_alarm), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
            }
            // The brand guide's "prove it" button lives with Sunrex, not in the alarm list. With no alarm yet it is
            // the second step, so it steps back to look like a text button. One Button either way: swapping
            // composables would drop its focus the moment the first alarm is saved.
            Button(
                onClick = onTest,
                modifier = Modifier.padding(end = 8.dp).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (empty) Color.Transparent else MaroonLight, contentColor = Cream),
                contentPadding = PaddingValues(start = if (empty) 8.dp else 16.dp, end = 20.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.test_alarm_button))
            }
        }
    }
}

private val HERO_ART = 112.dp
private val HERO_ART_SMALL = 72.dp // big fonts: the words need the width
private val HeroShape = InkShape(30.dp)

/** "Today", "Tomorrow" or the weekday, in the phone's language. */
@Composable
internal fun dayLabel(at: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val days = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toEpochDay() - Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
    return when (days) {
        0L -> stringResource(R.string.home_today)
        1L -> stringResource(R.string.home_tomorrow)
        else -> Instant.ofEpochMilli(at).atZone(zone).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
    }
}
