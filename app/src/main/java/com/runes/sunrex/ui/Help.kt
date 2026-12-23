package com.runes.sunrex.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.alarm.PermissionState.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Something wrong?": pick what happened; Sunrex has already looked at this phone for what causes it. */
@Composable
internal fun HelpPage(tick: Int, onChecks: () -> Unit, onTest: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val perms = PermissionState.read(context)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    Headline(stringResource(R.string.help_what), Mood.BETRAYED)
    var open by rememberSaveable { mutableIntStateOf(-1) }
    Symptom.entries.forEachIndexed { i, s ->
        val found = s.causes.filter { perms[it] == PermissionState.Status.MISSING }
        Fold(
            stringResource(s.title),
            if (found.isEmpty()) "" else pluralStringResource(R.plurals.help_found, found.size, found.size),
            open == i,
            { open = if (open == i) -1 else i },
            warn = found.isNotEmpty()
        ) {
            found.forEach { item ->
                ProblemRow(item) { fixProblem(context, item, { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }, onChecks, onChanged) }
            }
            Text(stringResource(s.advice), color = Soft)
            OutlinedButton(onTest, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.test_title)) }
        }
    }
    Fold(stringResource(R.string.help_tell), stringResource(R.string.help_tell_short), open == LOG, { open = if (open == LOG) -1 else LOG }) {
        Text(stringResource(R.string.log_body), color = Soft)
        val log by produceState(stringResource(R.string.loading), tick) { value = withContext(Dispatchers.IO) { EventLog.read(context) } }
        FitRow {
            OutlinedButton({
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Sunrex log", log))
            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.copy_log)) }
            OutlinedButton({
                runCatching { context.startActivity(ReportProblem.intent(context, log)) }
            }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.report_problem)) }
        }
        var showLog by remember { mutableStateOf(false) }
        TextButton(onClick = { showLog = !showLog }, Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (showLog) R.string.log_hide else R.string.log_show))
        }
        if (showLog) {
            Text(
                log.lines().takeLast(40).joinToString("\n"),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private const val LOG = 99
