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
import com.runes.sunrex.data.NewAlarm
import com.runes.sunrex.ui.AlarmListScreen
import com.runes.sunrex.ui.AlarmViewModel
import com.runes.sunrex.ui.FirstRun
import com.runes.sunrex.ui.Looks
import com.runes.sunrex.ui.MorningsScreen
import com.runes.sunrex.ui.Page
import com.runes.sunrex.ui.SettingsScreen
import com.runes.sunrex.ui.SetupFlow
import com.runes.sunrex.ui.SunrexTheme
import com.runes.sunrex.ui.Tester
import com.runes.sunrex.ui.askedAlarm
import com.runes.sunrex.ui.markFirstRunDone

class MainActivity : ComponentActivity() {
    private val vm: AlarmViewModel by viewModels()
    private var asked by mutableStateOf<Alarm?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        askedAlarm(intent, NewAlarm.of(this))?.let { asked = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Looks.load(this)
        // See-through bars; SunrexTheme gives their icons the colour that shows on the current look.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) asked = askedAlarm(intent, NewAlarm.of(this))
        // The view model's init is the app-open safety net (re-arm every alarm, resume a cut-off ring): create it now,
        // not when the alarm list first shows, so it also runs while the setup flow is on screen (PERMS-2, e2e H2).
        vm.alarms
        // A3: a ring cut off by a process death left the main screen hidden from recent apps: list it again.
        if (!com.runes.sunrex.alarm.RingState.ringing.value) com.runes.sunrex.alarm.RecentsGuard.show(this)
        setContent {
            SunrexTheme {
                var mornings by rememberSaveable { mutableStateOf(false) }
                var settings by rememberSaveable { mutableStateOf<Page?>(null) } // the page it opens on
                // LITE (2026-12-18): no setup wall at launch. The app opens on the alarm list; the setup flow comes up
                // right after an alarm is saved or tested, and only for what this phone needs (SetupFlow.pending).
                // Anything still missing later shows as a banner on the list.
                var firstRun by rememberSaveable { mutableStateOf(false) }
                // Asked for from outside: whatever was open, the list comes up with the editor on it.
                if (asked != null) {
                    settings = null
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
                } else if (settings != null) {
                    val alarms by vm.alarms.collectAsState()
                    SettingsScreen({ settings = null }, alarms, vm::pauseAll, settings!!, Tester({ vm.scheduleTest(it) }, vm::cancelTest))
                } else if (mornings) {
                    BackHandler { mornings = false }
                    MorningsScreen(onBack = { mornings = false })
                } else {
                    AlarmListScreen(vm, asked, { asked = null }, onMornings = { mornings = true }, onOpenSettings = { settings = it }, onAskSetup = {
                        if (SetupFlow.pendingNow(this).isNotEmpty()) firstRun = true
                    })
                }
            }
        }
    }
}
