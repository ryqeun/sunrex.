package com.runes.sunrex.ui

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.runes.sunrex.R
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.PermissionState

/**
 * PERMS-2: the setup flow. Runs at first launch and at any launch where an item is missing and not skipped: one page
 * per missing item, most important first, then (first launch only) the brand guide's test alarm. A page's button opens
 * the exact settings page; on return the state is read again and the flow moves on by itself once the item is allowed.
 * Skips are remembered ([SetupFlow]); the item stays missing and keeps its banner.
 */
@Composable
fun FirstRun(firstRun: Boolean = true, onTest: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf(SetupFlow.pendingNow(context)) }
    var testDone by remember { mutableStateOf(!firstRun) }
    val total = remember { pages(pending) + if (firstRun) 1 else 0 }
    fun refresh() {
        pending = SetupFlow.pendingNow(context, PermissionState.logIfChanged(context, "setup"))
        if (pending.isEmpty() && testDone) onFinish()
    }
    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose {}
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Denied for good (or switched off in settings): the settings page is the only fix left.
        if (!granted && !Permissions.notificationPermissionGranted(context)) Permissions.openNotificationSetting(context)
        refresh()
    }
    fun skip(item: PermissionState.Item) {
        SetupFlow.skip(context, listOf(item))
        EventLog.add(context, "setup: skipped ${item.label}")
        refresh()
    }
    val current = pending.firstOrNull()
    if (current == null && testDone) return
    // LITE: Vivo/Xiaomi/Oppo put both switches on one page: one step, one trip.
    val makerBoth = current == PermissionState.Item.MAKER_LOCK && PermissionState.Item.MAKER_POPUPS in pending
    fun skipAll() {
        SetupFlow.skip(context, pending)
        EventLog.add(context, "setup skipped: ${pending.joinToString { it.label }.ifEmpty { "test only" }}")
        onFinish()
    }
    // Back leaves the flow like "Skip setup" (the skips are remembered, the banners stay), instead of closing the app.
    BackHandler { skipAll() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val step = (total - pages(pending) - if (testDone) 0 else 1).coerceIn(0, total - 1) + 1
            Row2(step = "$step/$total") { skipAll() }
            // A plain bar: LinearProgressIndicator pulls in animation code the APK budget can't spare.
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Card).clearAndSetSemantics {}) {
                Box(Modifier.fillMaxWidth(step / total.toFloat()).fillMaxHeight().background(Action))
            }
            if (!firstRun && step == 1) {
                Text(stringResource(R.string.setup_after_save), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            when (current) {
                null -> Ask(
                    stringResource(R.string.setup_test_title),
                    stringResource(R.string.setup_test_body),
                    stringResource(R.string.test_alarm_button),
                    onSkip = onFinish
                ) {
                    onTest()
                    onFinish()
                }

                PermissionState.Item.BRAND_GUIDE -> {
                    Text(stringResource(R.string.group_you, brandName()), style = MaterialTheme.typography.headlineMedium)
                    SetupGuide { refresh() } // moves on by itself once every step is ticked
                    Button(onClick = {
                        PermissionState.markBrandGuideDone(context)
                        refresh()
                    }, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text(stringResource(R.string.setup_brand_done)) }
                    TextButton(onClick = { skip(current) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.later)) }
                }

                else -> {
                    val spec = stepSpec(current)
                    val title = if (makerBoth) stringResource(R.string.setup_maker_both_title) else stringResource(spec.title)
                    val onSkip = {
                        if (makerBoth) skipBoth(context) else skip(current)
                        refresh()
                    }
                    Ask(title, stringResource(spec.body), stringResource(spec.action), onSkip = onSkip) {
                        if (current == PermissionState.Item.RECENTS_LOCK) {
                            PermissionState.confirmRecentsLock(context)
                            EventLog.add(context, "setup: user confirmed Sunrex is locked in recent apps")
                            refresh()
                        } else if (current == PermissionState.Item.NOTIFICATIONS) {
                            Permissions.fixNotifications(context) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        } else {
                            Permissions.openFor(context, current)
                        }
                    }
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
    // The button is the point of the page: on a short screen or with big letters he makes room for it.
    val short = LocalConfiguration.current.screenHeightDp < 640 || LocalDensity.current.fontScale > 1.3f
    Dino(Mood.PHONE, if (short) 88.dp else 180.dp, Modifier.fillMaxWidth())
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Text(reason, style = MaterialTheme.typography.bodyLarge, color = Soft)
    Spacer(Modifier.height(16.dp))
    Button(onClick = onAction, Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
        Text(action, style = MaterialTheme.typography.titleMedium)
    }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.skip)) }
}

/** Pages left: the two maker switches share one page. */
internal fun pages(pending: List<PermissionState.Item>) =
    pending.size - if (PermissionState.Item.MAKER_LOCK in pending && PermissionState.Item.MAKER_POPUPS in pending) 1 else 0

private fun skipBoth(c: Context) {
    val both = listOf(PermissionState.Item.MAKER_LOCK, PermissionState.Item.MAKER_POPUPS)
    SetupFlow.skip(c, both)
    EventLog.add(c, "setup: skipped ${both.joinToString { it.label }}")
}

private const val PREFS = "first_run"
fun firstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
fun markFirstRunDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
