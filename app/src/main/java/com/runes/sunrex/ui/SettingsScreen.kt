package com.runes.sunrex.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.Holiday
import com.runes.sunrex.alarm.PermissionState
import com.runes.sunrex.data.Alarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, alarms: List<Alarm> = emptyList(), onHoliday: (Long) -> Unit = {}) {
    val context = LocalContext.current
    // Bumped on resume so statuses refresh after returning from system settings.
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        key(tick) {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // PERMS-3/4: every status on this screen comes from PermissionState, read again on each resume.
                val perms = PermissionState.read(context)
                fun ok(i: PermissionState.Item) = perms[i] != PermissionState.Status.MISSING
                fun shown(i: PermissionState.Item) = perms[i] == PermissionState.Status.ALLOWED || perms[i] == PermissionState.Status.MISSING
                // D6: one look tells you whether Sunrex can do its job.
                val allSet = banners(perms).isEmpty()
                var open by rememberSaveable { mutableIntStateOf(0) } // bit per section; a section with a problem starts open
                fun toggle(i: Int) {
                    open = open xor (1 shl i)
                }
                fun isOpen(i: Int, startOpen: Boolean = false) = startOpen != (open and (1 shl i) != 0)
                Row(Modifier.padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        stringResource(if (allSet) R.string.settings_all_set else R.string.settings_needs_fixing),
                        Modifier.padding(bottom = 20.dp, end = 8.dp).weight(1f),
                        style = MaterialTheme.typography.titleLarge.let { it.copy(fontSize = it.fontSize.capped(), lineHeight = it.lineHeight.capped()) }
                    )
                    Dino(if (allSet) Mood.PROUD else Mood.SWEAT, if (LocalDensity.current.fontScale > 1.3f) 72.dp else 120.dp)
                }
                Column(Modifier.offset(y = (-12).dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val guideDone = perms[PermissionState.Item.BRAND_GUIDE] != PermissionState.Status.MISSING && ok(PermissionState.Item.SCREEN)
                    Fold(
                        stringResource(R.string.guide_title, brandName()),
                        stringResource(if (guideDone) R.string.guide_is_done else R.string.guide_not_done),
                        isOpen(0, !guideDone),
                        { toggle(0) },
                        warn = !guideDone
                    ) {
                        SetupGuide(onDone = {
                            PermissionState.markBrandGuideDone(context)
                            tick++
                        })
                    }
                    // One list for every check: a passing check is one quiet line with a tick, a failing one opens up
                    // with the reason and the button that fixes it. The state is the layout, not a word to read.
                    val off = CHECKED.count { !ok(it) }
                    Fold(
                        stringResource(R.string.checks_title),
                        if (off == 0) stringResource(R.string.checks_ok) else pluralStringResource(R.plurals.checks_off, off, off),
                        isOpen(1, off > 0),
                        { toggle(1) },
                        warn = !allSet
                    ) {
                        val optimized = !ok(PermissionState.Item.BATTERY)
                        CheckRow(
                            stringResource(R.string.battery_title),
                            stringResource(if (optimized) R.string.battery_on else R.string.battery_off),
                            !optimized,
                            optional = !needed(PermissionState.Item.BATTERY),
                            state = stringResource(if (optimized) R.string.state_on else R.string.state_off)
                        ) {
                            FitRow {
                                Button(onClick = {
                                    Permissions.openBatterySetting(context)
                                }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.turn_it_off)) }
                                OutlinedButton(onClick = {
                                    Permissions.openBatteryList(context)
                                }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.full_list)) }
                            }
                            Text(stringResource(R.string.battery_list_hint), style = MaterialTheme.typography.bodyMedium)
                        }
                        val rows = listOf(
                            Triple(PermissionState.Item.NOTIFICATIONS, R.string.check_notifications, R.string.check_notifications_why),
                            Triple(PermissionState.Item.FULL_SCREEN, R.string.check_fsi, R.string.check_fsi_why),
                            Triple(PermissionState.Item.OVERLAY, R.string.check_overlay, R.string.check_overlay_why),
                            Triple(PermissionState.Item.MAKER_LOCK, R.string.check_maker_lock, R.string.check_maker_lock_why),
                            Triple(PermissionState.Item.MAKER_POPUPS, R.string.check_maker_popups, R.string.check_maker_lock_why),
                            Triple(PermissionState.Item.EXACT, R.string.check_exact, R.string.check_exact_why),
                            Triple(PermissionState.Item.DND, R.string.check_dnd, R.string.check_dnd_why)
                        )
                        rows.filter { shown(it.first) }.forEach { (item, title, why) ->
                            HorizontalDivider(color = MaroonLight)
                            // LITE: an extra that this phone doesn't need says so, so a "Not allowed" here doesn't read as broken.
                            CheckRow(stringResource(title), stringResource(why), ok(item), optional = !needed(item)) {
                                Button(onClick = {
                                    Permissions.openFor(context, item)
                                }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.fix_it)) }
                            }
                        }
                    }

                    if (alarms.any { it.enabled && it.repeats }) {
                        val away = Holiday.current(alarms, System.currentTimeMillis())
                        Fold(
                            stringResource(R.string.holiday_title),
                            if (away > 0) stringResource(R.string.holiday_until, dateText(away)) else stringResource(R.string.off),
                            isOpen(4),
                            { toggle(4) }
                        ) {
                            Text(stringResource(R.string.holiday_about), color = Soft)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Holiday.CHOICES.forEach { d ->
                                    OutlinedButton(
                                        { onHoliday(Holiday.until(d)) },
                                        Modifier.weight(1f).heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(4.dp)
                                    ) { Text(pluralStringResource(R.plurals.unit_days, d, d), textAlign = TextAlign.Center) }
                                }
                            }
                            if (away > 0) Button({ onHoliday(0) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.holiday_end)) }
                        }
                    }

                    Fold(stringResource(R.string.help_title), "", isOpen(2), { toggle(2) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.log_body), color = Soft)
                            val log by produceState(stringResource(R.string.loading), tick) { value = withContext(Dispatchers.IO) { EventLog.read(context) } }
                            // Help tools, not fixes: quiet outlined buttons, so they don't compete with the checklist above.
                            FitRow {
                                OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = {
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("Sunrex log", log))
                                }) { Text(stringResource(R.string.copy_log)) }
                                OutlinedButton(modifier = Modifier.heightIn(min = 48.dp), onClick = {
                                    runCatching { context.startActivity(ReportProblem.intent(context, log)) }
                                }) { Text(stringResource(R.string.report_problem)) }
                            }
                            var showLog by remember { mutableStateOf(false) }
                            TextButton(onClick = { showLog = !showLog }, Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(if (showLog) R.string.log_hide else R.string.log_show))
                            }
                            if (showLog) Text(log.lines().takeLast(40).joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }

                    // A6 (#8)
                    Fold(stringResource(R.string.privacy_title), stringResource(R.string.privacy_short), isOpen(3), { toggle(3) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.privacy_body), color = Soft)
                            val policy = PrivacyPolicy.intent()
                            OutlinedButton(
                                onClick = { policy?.let { runCatching { context.startActivity(it) } } },
                                Modifier.heightIn(min = 48.dp),
                                enabled =
                                    policy != null
                            ) {
                                Text(stringResource(R.string.privacy_open))
                            }
                            Text(stringResource(R.string.why_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                            stringArrayResource(R.array.why_permissions).forEach {
                                Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Soft)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private val CHECKED = listOf(
    PermissionState.Item.BATTERY,
    PermissionState.Item.NOTIFICATIONS,
    PermissionState.Item.FULL_SCREEN,
    PermissionState.Item.OVERLAY,
    PermissionState.Item.MAKER_LOCK,
    PermissionState.Item.MAKER_POPUPS,
    PermissionState.Item.EXACT,
    PermissionState.Item.DND
)

@Composable
private fun CheckRow(title: String, why: String, ok: Boolean, optional: Boolean, state: String? = null, fix: @Composable () -> Unit) {
    val shownState = state ?: stringResource(if (ok) R.string.allowed else R.string.not_allowed)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (ok) Gold else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            Text(
                stringResource(R.string.check_state, title, shownState),
                Modifier.padding(start = 12.dp).weight(1f),
                style = MaterialTheme.typography.titleMedium
            )
        }
        // A failing check reads as a task: what's wrong (above), whether this phone really needs it, why, then the fix.
        if (!ok) {
            if (optional) {
                Text(
                    stringResource(R.string.optional_here),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(why, style = MaterialTheme.typography.bodyMedium)
            fix()
        }
    }
}
