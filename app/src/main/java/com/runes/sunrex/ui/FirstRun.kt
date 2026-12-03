package com.runes.sunrex.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog

private enum class Page { NOTIFICATIONS, FULL_SCREEN, OVERLAY, EXACT, BATTERY, BRAND, TEST }

/** One-time setup: each needed permission on its own screen, then the brand guide, then a test alarm. */
@Composable
fun FirstRun(onTest: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    // Only the screens this phone actually needs, decided once.
    val pages = remember {
        buildList {
            if (!Permissions.notificationsAllowed(context)) add(Page.NOTIFICATIONS)
            if (!Permissions.fullScreenAllowed(context)) add(Page.FULL_SCREEN)
            if (!Permissions.overlayAllowed(context)) add(Page.OVERLAY)
            if (!Permissions.exactAlarmsAllowed(context)) add(Page.EXACT)
            if (Permissions.batteryOptimized(context)) add(Page.BATTERY)
            add(Page.BRAND)
            add(Page.TEST)
        }
    }
    var index by remember { mutableIntStateOf(0) }
    fun next() {
        if (index < pages.lastIndex) index++ else onFinish()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }
    BackHandler(enabled = index > 0) { index-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row2(step = "${index + 1}/${pages.size}") {
                EventLog.add(context, "setup skipped")
                onFinish()
            }
            when (pages[index]) {
                Page.NOTIFICATIONS -> Ask(
                    stringResource(R.string.setup_notif_title),
                    stringResource(R.string.setup_notif_body),
                    stringResource(R.string.allow),
                    onSkip = ::next
                ) {
                    if (!Permissions.notificationPermissionGranted(context)) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Permissions.openNotificationSetting(context) // switched off in system settings
                        next()
                    }
                }

                Page.OVERLAY -> Ask(
                    stringResource(R.string.setup_overlay_title),
                    stringResource(R.string.setup_overlay_body),
                    stringResource(R.string.open_setting),
                    onSkip = ::next
                ) {
                    Permissions.openOverlaySetting(context)
                    next()
                }

                Page.FULL_SCREEN -> Ask(
                    stringResource(R.string.setup_fsi_title),
                    stringResource(R.string.setup_fsi_body),
                    stringResource(R.string.open_setting),
                    onSkip = ::next
                ) {
                    Permissions.openFullScreenSetting(context)
                    next()
                }

                Page.EXACT -> Ask(
                    stringResource(R.string.setup_exact_title),
                    stringResource(R.string.setup_exact_body),
                    stringResource(R.string.open_setting),
                    onSkip = ::next
                ) {
                    Permissions.openExactAlarmSetting(context)
                    next()
                }

                Page.BATTERY -> Ask(
                    stringResource(R.string.setup_battery_title),
                    stringResource(R.string.setup_battery_body),
                    stringResource(R.string.turn_it_off),
                    onSkip = ::next
                ) {
                    Permissions.openBatterySetting(context)
                    next()
                }

                Page.BRAND -> {
                    SetupGuide(doneLabel = stringResource(R.string.setup_brand_done)) {
                        markSetupDone(context)
                        next()
                    }
                    TextButton(onClick = ::next) { Text(stringResource(R.string.later)) }
                }

                Page.TEST -> Ask(
                    stringResource(R.string.setup_test_title),
                    stringResource(R.string.setup_test_body),
                    stringResource(R.string.test_alarm_button),
                    onSkip = onFinish
                ) {
                    onTest()
                    onFinish()
                }
            }
        }
    }
}

@Composable
private fun Row2(step: String, onSkipAll: () -> Unit) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.setup_step, step), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = onSkipAll) { Text(stringResource(R.string.skip_setup)) }
    }
}

@Composable
private fun Ask(title: String, reason: String, action: String, onSkip: () -> Unit, onAction: () -> Unit) {
    SunrexArt(R.drawable.sunrex_phone_sit, 140.dp)
    Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
    Text(reason, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(16.dp))
    Button(onClick = onAction, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(action) }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.skip)) }
}

private const val PREFS = "first_run"
fun firstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
fun markFirstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
