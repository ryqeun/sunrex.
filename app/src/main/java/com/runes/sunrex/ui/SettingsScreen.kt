package com.runes.sunrex.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.PermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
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
                Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // PERMS-3/4: every status on this screen comes from PermissionState, read again on each resume.
                val perms = PermissionState.read(context)
                fun ok(i: PermissionState.Item) = perms[i] != PermissionState.Status.MISSING
                fun shown(i: PermissionState.Item) = perms[i] == PermissionState.Status.ALLOWED || perms[i] == PermissionState.Status.MISSING
                // D6: one look tells you whether Sunrex can do its job.
                val allSet = banners(perms).isEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dino(if (allSet) Mood.PROUD else Mood.SWEAT, 72.dp)
                    Text(
                        stringResource(if (allSet) R.string.settings_all_set else R.string.settings_needs_fixing),
                        Modifier.padding(start = 12.dp).weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                SetupGuide(onDone = {
                    PermissionState.markBrandGuideDone(context)
                    tick++
                })
                val optimized = !ok(PermissionState.Item.BATTERY)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.battery_title), fontWeight = FontWeight.Bold)
                        Text(stringResource(if (optimized) R.string.battery_on else R.string.battery_off))
                        if (optimized) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { Permissions.openBatterySetting(context) }) { Text(stringResource(R.string.turn_it_off)) }
                                OutlinedButton(onClick = { Permissions.openBatteryList(context) }) { Text(stringResource(R.string.full_list)) }
                            }
                        }
                        if (optimized) Text(stringResource(R.string.battery_list_hint))
                        if (optimized && !needed(PermissionState.Item.BATTERY)) Text(stringResource(R.string.optional_here))
                    }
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
                    // LITE: an extra that this phone doesn't need says so, so a "Not allowed" here doesn't read as broken.
                    val why2 = if (needed(item)) stringResource(why) else stringResource(why) + " " + stringResource(R.string.optional_here)
                    CheckRow(stringResource(title), why2, ok(item)) { Permissions.openFor(context, item) }
                }

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.log_title), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.log_body))
                        val log by produceState(stringResource(R.string.loading), tick) { value = withContext(Dispatchers.IO) { EventLog.read(context) } }
                        Button(onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Sunrex log", log))
                        }) { Text(stringResource(R.string.copy_log)) }
                        OutlinedButton(onClick = {
                            runCatching { context.startActivity(ReportProblem.intent(context, log)) }
                        }) { Text(stringResource(R.string.report_problem)) }
                        Text(log.lines().takeLast(40).joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }

                Card(Modifier.fillMaxWidth()) {
                    // A6 (#8)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.privacy_title), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.privacy_body))
                        val policy = PrivacyPolicy.intent()
                        OutlinedButton(onClick = { policy?.let { runCatching { context.startActivity(it) } } }, enabled = policy != null) {
                            Text(stringResource(R.string.privacy_open))
                        }
                    }
                }

                Text(stringResource(R.string.why_title), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                stringArrayResource(R.array.why_permissions).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun CheckRow(title: String, why: String, ok: Boolean, fix: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.check_state, title, stringResource(if (ok) R.string.allowed else R.string.not_allowed)), fontWeight = FontWeight.Bold)
            Text(why)
            if (!ok) Button(onClick = fix) { Text(stringResource(R.string.fix_it)) }
        }
    }
}
