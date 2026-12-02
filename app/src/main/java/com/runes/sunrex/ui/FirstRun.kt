package com.runes.sunrex.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.alarm.EventLog

private enum class Page { NOTIFICATIONS, FULL_SCREEN, EXACT, BATTERY, BRAND, TEST }

/** One-time setup: each needed permission on its own screen, then the brand guide, then a test alarm. */
@Composable
fun FirstRun(onTest: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    // Only the screens this phone actually needs, decided once.
    val pages = remember {
        buildList {
            if (!Permissions.notificationsAllowed(context)) add(Page.NOTIFICATIONS)
            if (!Permissions.fullScreenAllowed(context)) add(Page.FULL_SCREEN)
            if (!Permissions.exactAlarmsAllowed(context)) add(Page.EXACT)
            if (Permissions.batteryOptimized(context)) add(Page.BATTERY)
            add(Page.BRAND)
            add(Page.TEST)
        }
    }
    var index by remember { mutableIntStateOf(0) }
    fun next() { if (index < pages.lastIndex) index++ else onFinish() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }
    BackHandler(enabled = index > 0) { index-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row2(step = "${index + 1}/${pages.size}") { EventLog.add(context, "setup skipped"); onFinish() }
            when (pages[index]) {
                Page.NOTIFICATIONS -> Ask(
                    "Let me make noise", "Sunrex needs notifications to ring and show the mission over your lock screen.", "Allow",
                    onSkip = ::next,
                ) { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else next() }
                Page.FULL_SCREEN -> Ask(
                    "Take over the lock screen", "So the alarm fills your screen instead of hiding in a notification.", "Open setting",
                    onSkip = ::next,
                ) { Permissions.openFullScreenSetting(context); next() }
                Page.EXACT -> Ask(
                    "Ring on the exact minute", "Android lets alarms drift unless you allow exact alarms.", "Open setting",
                    onSkip = ::next,
                ) { Permissions.openExactAlarmSetting(context); next() }
                Page.BATTERY -> Ask(
                    "Don't let the battery saver win", "Battery optimization can put Sunrex to sleep. Choose \"Allow\" or \"Don't optimize\".", "Turn it off",
                    onSkip = ::next,
                ) { Permissions.openBatterySetting(context); next() }
                Page.BRAND -> {
                    SetupGuide(doneLabel = "I did these") { markSetupDone(context); next() }
                    TextButton(onClick = ::next) { Text("Later") }
                }
                Page.TEST -> Ask(
                    "Now prove it", "Tap the button, lock your phone and wait a minute. If Sunrex rings, you're golden.", "Test alarm in 1 minute",
                    onSkip = onFinish,
                ) { onTest(); onFinish() }
            }
        }
    }
}

@Composable
private fun Row2(step: String, onSkipAll: () -> Unit) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Setup $step", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = onSkipAll) { Text("Skip setup") }
    }
}

@Composable
private fun Ask(title: String, reason: String, action: String, onSkip: () -> Unit, onAction: () -> Unit) {
    Spacer(Modifier.height(48.dp))
    Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
    Text(reason, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(16.dp))
    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(action) }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Skip") }
}

private const val PREFS = "first_run"
fun firstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
fun markFirstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
