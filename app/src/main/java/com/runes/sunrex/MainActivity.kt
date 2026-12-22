package com.runes.sunrex

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.ui.AlarmListScreen
import com.runes.sunrex.ui.AlarmViewModel
import com.runes.sunrex.ui.FirstRun
import com.runes.sunrex.ui.MorningsScreen
import com.runes.sunrex.ui.SettingsScreen
import com.runes.sunrex.ui.SetupFlow
import com.runes.sunrex.ui.SunrexTheme
import com.runes.sunrex.ui.askedAlarm
import com.runes.sunrex.ui.markFirstRunDone

class MainActivity : ComponentActivity() {
    private val vm: AlarmViewModel by viewModels()
    private var asked by mutableStateOf<Alarm?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        askedAlarm(intent)?.let { asked = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always light icons: the app is always dark, so a phone in light mode must not get dark icons on maroon.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) asked = askedAlarm(intent)
        // The view model's init is the app-open safety net (re-arm every alarm, resume a cut-off ring): create it now,
        // not when the alarm list first shows, so it also runs while the setup flow is on screen (PERMS-2, e2e H2).
        vm.alarms
        // A3: a ring cut off by a process death left the main screen hidden from recent apps: list it again.
        if (!com.runes.sunrex.alarm.RingState.ringing.value) com.runes.sunrex.alarm.RecentsGuard.show(this)
        setContent {
            SunrexTheme {
                var mornings by rememberSaveable { mutableStateOf(false) }
                var settings by rememberSaveable { mutableStateOf(false) }
                // LITE (2026-12-18): no setup wall at launch. The app opens on the alarm list; the setup flow comes up
                // right after an alarm is saved or tested, and only for what this phone needs (SetupFlow.pending).
                // Anything still missing later shows as a banner on the list.
                var firstRun by rememberSaveable { mutableStateOf(false) }
                // Asked for from outside: whatever was open, the list comes up with the editor on it.
                if (asked != null) {
                    settings = false
                    mornings = false
                }
                if (firstRun) {
                    FirstRun(
                        firstRun = false,
                        onTest = { vm.scheduleTest() },
                        onFinish = {
                            markFirstRunDone(this)
                            firstRun = false
                        }
                    )
                } else if (settings) {
                    BackHandler { settings = false }
                    val alarms by vm.alarms.collectAsState()
                    SettingsScreen(onBack = { settings = false }, alarms, vm::pauseAll)
                } else if (mornings) {
                    BackHandler { mornings = false }
                    MorningsScreen(onBack = { mornings = false })
                } else {
                    AlarmListScreen(vm, asked, { asked = null }, onMornings = { mornings = true }, onOpenSettings = { settings = true }, onAskSetup = {
                        if (SetupFlow.pendingNow(this).isNotEmpty()) firstRun = true
                    })
                }
            }
        }
    }
}
