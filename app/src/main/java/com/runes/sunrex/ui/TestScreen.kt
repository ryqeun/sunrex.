package com.runes.sunrex.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.TestLog
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

/** A real alarm in 10 seconds or a minute, and afterwards what this phone did with it: measured, not guessed. */
@Composable
internal fun TestPage(tester: Tester, onWhy: () -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }
    var wanted by remember { mutableLongStateOf(0L) }
    fun start(inMs: Long) {
        tester.start(inMs)
        now = System.currentTimeMillis()
    }
    // Without notifications a test only proves they are off: Android's question comes first, the clock starts after it.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start(wanted) }
    fun go(inMs: Long) {
        wanted = inMs
        if (Permissions.notificationPermissionGranted(context)) start(inMs) else ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val at = AlarmScheduler.pendingTest(context)
    if (at > now) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Dino(Mood.PHONE, 160.dp)
            // Said once by the line below; a screen reader doesn't need every second.
            BigTime("${(at - now + 999) / 1000}", 96.sp, Accent, Modifier.clearAndSetSemantics {})
            Text(
                stringResource(if (wanted == QUICK_MS) R.string.test_wait_quick else R.string.test_wait_lock),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            TextButton({
                tester.cancel()
                now = System.currentTimeMillis()
            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_cancel)) }
        }
        return
    }

    // Yesterday's "told you I'd ring" has no place while today's test is late.
    if (TestLog.overdue(context, now) > 0) {
        Headline(stringResource(R.string.test_overdue), Mood.SWEAT)
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
            Text(stringResource(R.string.test_overdue_about), Modifier.padding(20.dp), color = Soft)
        }
        return
    }

    var answered by remember { mutableStateOf(0) }
    val results = remember(now / 2_000, answered) { TestLog.read(context) }
    val last = results.firstOrNull()
    Headline(
        stringResource(
            when {
                last == null -> R.string.test_never_title
                last.passed -> R.string.test_passed_title
                else -> R.string.test_failed_title
            }
        ),
        when {
            last == null -> Mood.REALLY
            last.passed -> Mood.PROUD
            else -> Mood.SWEAT
        }
    )
    if (last != null) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(whenText(last.at), style = MaterialTheme.typography.bodyMedium, color = Soft)
                StatusLine(
                    last.onTime,
                    when {
                        !last.rang -> stringResource(R.string.test_no_ring)
                        last.onTime -> stringResource(R.string.test_on_time)
                        else -> stringResource(R.string.test_late, localizedSeconds(last.lateMs))
                    }
                )
                if (last.rang) {
                    StatusLine(last.shown, stringResource(if (last.shown) R.string.test_screen_ok else R.string.test_screen_hidden))
                    if (last.heard == null) {
                        // The one thing a phone can't know.
                        Text(stringResource(R.string.test_heard), style = MaterialTheme.typography.titleMedium)
                        FitRow {
                            OutlinedButton({
                                TestLog.heard(context, true)
                                answered++
                            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_heard_yes)) }
                            OutlinedButton({
                                TestLog.heard(context, false)
                                answered++
                            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_heard_no)) }
                        }
                    } else {
                        StatusLine(last.heard, stringResource(if (last.heard) R.string.test_heard_ok else R.string.test_heard_bad))
                    }
                }
                if (!last.passed) Button(onWhy, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_why)) }
            }
        }
    }
    Choice(R.string.test_quick, R.string.test_quick_about) { go(QUICK_MS) }
    Choice(R.string.test_real, R.string.test_real_about) { go(REAL_MS) }
    if (results.size > 1) {
        Text(stringResource(R.string.test_before), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        results.drop(1).forEach { StatusLine(it.passed, whenText(it.at), quiet = true) }
    }
}

@Composable
private fun Choice(title: Int, about: Int, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(about), color = Soft)
            Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** One line for the rows that lead here: "Worked, 23 Dec, 14:03". */
@Composable
internal fun lastTestText(): Pair<String, Boolean> {
    val last = TestLog.read(LocalContext.current).firstOrNull() ?: return stringResource(R.string.test_none) to true
    return stringResource(if (last.passed) R.string.test_worked else R.string.test_went_wrong, whenText(last.at)) to last.passed
}

internal fun whenText(at: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))

@Composable
private fun localizedSeconds(ms: Long): String {
    val s = (ms / 1000).toInt()
    return if (s < 60) stringResource(R.string.seconds, s) else stringResource(R.string.minutes_seconds, s / 60, s % 60)
}

private const val QUICK_MS = 10_000L
private const val REAL_MS = 60_000L
