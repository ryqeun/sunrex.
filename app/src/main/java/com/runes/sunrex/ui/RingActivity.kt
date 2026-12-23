package com.runes.sunrex.ui

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmReceiver
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.DeviceStorage
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.LongRing
import com.runes.sunrex.alarm.MissionPick
import com.runes.sunrex.alarm.MissionProgress
import com.runes.sunrex.alarm.RingActions
import com.runes.sunrex.alarm.RingLog
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.ScreenCheck
import com.runes.sunrex.alarm.TestLog
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** Full-screen ringing screen, shown over the lock screen. */
class RingActivity : ComponentActivity() {
    // Same screen instance is reused when the alarm re-rings after a missed wake check.
    private var check by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        check = intent.getBooleanExtra(EXTRA_CHECK, false)
        if (RingState.ringing.value && !RingState.screenVisible) EventLog.add(this, "ring screen asked to come back")
    }

    override fun onStart() {
        super.onStart()
        RingState.screenVisible = true
    }

    override fun onStop() {
        super.onStop()
        RingState.screenVisible = false
        if (RingState.ringing.value && !RingState.dismissing && !isChangingConfigurations) {
            EventLog.add(this, "ring screen left while ringing")
        }
    }

    // O1: dim to minimum brightness after 2 min without a touch (the sound keeps going); any touch restores it.
    private var lastTouch = System.currentTimeMillis()
    private var dimmed = false
    private val dimHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val dimmer = object : Runnable {
        override fun run() {
            if (!dimmed && System.currentTimeMillis() - lastTouch >= LongRing.DIM_AFTER_MS) setDimmed(true)
            dimHandler.postDelayed(this, DIM_CHECK_MS)
        }
    }

    private fun setDimmed(dim: Boolean) {
        dimmed = dim
        window.attributes = window.attributes.apply {
            screenBrightness = if (dim) MIN_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastTouch = System.currentTimeMillis()
        if (dimmed) setDimmed(false)
    }

    override fun onPause() {
        super.onPause()
        dimHandler.removeCallbacks(dimmer)
    }

    /**
     * H3: a touch that went through another app's window (tapjacking, but also screen filters and floating bubbles)
     * never reaches the mission. The user is told why once per ring, so a screen filter can be switched off.
     */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.flags and android.view.MotionEvent.FLAG_WINDOW_IS_OBSCURED == 0) return super.dispatchTouchEvent(ev)
        if (obscuredToldFor != RingState.serial.value) {
            obscuredToldFor = RingState.serial.value
            EventLog.add(this, "touch blocked: another app is drawing over the ring screen")
            android.widget.Toast.makeText(this, R.string.touch_obscured, android.widget.Toast.LENGTH_LONG).show()
        }
        return true
    }

    private var obscuredToldFor = -1

    /** H1: volume keys do nothing on the ring screen (they would lower the alarm). Any key still wakes the dim screen. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean = when (keyCode) {
        android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_MUTE ->
            RingState.ringing.value || super.onKeyDown(keyCode, event)

        else -> super.onKeyDown(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) markSeen()
    }

    /** S1: the screen is up with the display on; the ring service judges this 15 s after the ring started. */
    private fun markSeen() {
        if (RingState.ringing.value) ScreenCheck.seen(this, RingState.serial.value, RingState.ringStartedAt)
    }

    override fun onResume() {
        super.onResume()
        markSeen()
        dimHandler.removeCallbacks(dimmer)
        dimHandler.postDelayed(dimmer, DIM_CHECK_MS)
        val serial = RingState.serial.value
        if (RingState.ringing.value && RingState.dueAt > 0 && RingState.screenLoggedFor != serial) {
            RingState.screenLoggedFor = serial
            EventLog.add(this, "latency: ring screen shown ${System.currentTimeMillis() - RingState.dueAt}ms after the alarm time")
        }
        // Opened by the alarm or the fallback notification: start the sound once per alarm.
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
        val at = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
        if (intent.hasExtra(AlarmScheduler.EXTRA_ID) && !RingState.ringing.value && !RingLog.hasStarted(this, id, at)) {
            EventLog.add(this, "ring screen opened #$id")
            try {
                ContextCompat.startForegroundService(this, Intent(this, RingService::class.java).putExtras(intent))
                getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
                EventLog.add(this, "ring screen started the service")
            } catch (e: Exception) {
                EventLog.add(this, "ring screen could not start service, notification keeps ringing: $e")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always light icons: this screen is always dark, so a phone in light mode must not get dark icons on maroon.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        check = intent.getBooleanExtra(EXTRA_CHECK, false)
        if (RingState.ringing.value) {
            EventLog.add(this, "ring screen ${if (savedInstanceState != null) "restored from saved state" else "opened"} while ringing")
        }
        setContent { SunrexTheme(dark = true) { RingScreen(fallback = intent.hasExtra(AlarmScheduler.EXTRA_ID)) } }
    }

    @Composable
    private fun RingScreen(fallback: Boolean) {
        var waited by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(3000)
            waited = true
        }
        var seenRinging by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        BackHandler { } // no escaping the mission
        val ringing by RingState.ringing.collectAsState()
        val label by RingState.label.collectAsState()
        // In fallback mode the notification is ringing, so stay until the mission is done.
        LaunchedEffect(ringing, waited, check) {
            val ringIsOver = seenRinging || (waited && !fallback)
            if (ringing) {
                seenRinging = true
                check = false
            } else if (!check && ringIsOver) {
                if (!RingState.dismissing) EventLog.add(this@RingActivity, "ring screen closed: no alarm is ringing")
                finish()
            }
        }
        // Ringing always means the mission, even if this screen opened as a wake check.
        val serial by RingState.serial.collectAsState()
        if (check && !ringing) {
            WakeCheck()
        } else {
            // Keyed by the ring itself (not a per-process counter), so progress matches after the app is killed.
            // Before the service is up (or if it can't start) the alarm that opened this screen says which ring it is.
            val ringKey = serial.let {
                if (RingState.dueAt == 0L) {
                    MissionProgress.key(intent.getLongExtra(AlarmScheduler.EXTRA_ID, 0), intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
                } else {
                    MissionProgress.key(RingState.alarmId, RingState.dueAt)
                }
            }
            androidx.compose.runtime.key(ringKey) {
                val pick = MissionPick.forRing(this, RingState.alarmId, RingState.snooze)
                Mission(label, RingState.snooze, ringKey, pick, onSnooze = { onSnoozed(label) }, onSolved = ::onSolved)
            }
        }
    }

    private fun onSnoozed(label: String) {
        RingActions.snoozed(this, label)
        finish()
    }

    // Another alarm waiting: stay on screen, the mission resets for it.
    private fun onSolved() {
        // D6: your mornings, for the home screen
        if (RingState.alarmId == AlarmScheduler.TEST_ID) {
            TestLog.passed(this, RingState.dueAt, RingState.ringStartedAt, ScreenCheck.shownInTime(RingState.serial.value))
        } else {
            Wins.record(this, tookMs = System.currentTimeMillis() - RingState.ringStartedAt)
        }
        if (RingActions.solved(this)) return
        openAlarmList()
        finish()
    }

    /**
     * A3: Android can drop the hidden main task during a ring (seen on a Galaxy S24), which takes Sunrex out of recent
     * apps (and with it any "Lock" there) and leaves the user on the home screen after the mission. Bring the alarm
     * list back as its own task, so the next alarm is in view and the recents card returns. Over a secure lock screen
     * it waits behind the lock until the user unlocks. Before the first unlock after a reboot only this screen can run
     * (direct boot), so it is skipped then.
     */
    private fun openAlarmList() {
        if (!DeviceStorage.isUnlocked(this)) return
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            EventLog.add(this, "alarm list not opened after the mission: ${e.javaClass.simpleName}")
        }
    }

    @Composable
    private fun WakeCheck() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // D5: centred when it fits, scrolls at 200% font; the art steps aside on a small screen or big font.
            BoxWithConstraints(Modifier.fillMaxSize().sunburst(0.5f, 260.dp, 260.dp, Glow, RayLight).safeDrawingPadding()) {
                val roomForArt = maxHeight > WAKE_ART_MIN_HEIGHT && LocalDensity.current.fontScale <= WAKE_ART_MAX_FONT_SCALE
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (roomForArt) Dino(Mood.MUG, 200.dp)
                    Text(stringResource(R.string.still_up_title), fontSize = 48.sp, lineHeight = 56.sp, fontFamily = Loud, fontWeight = FontWeight.Black)
                    Text(stringResource(R.string.still_up_body), style = MaterialTheme.typography.titleMedium, color = Soft)
                    var left by remember { mutableIntStateOf(secondsToRing()) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            delay(COUNT_MS)
                            left = secondsToRing()
                        }
                    }
                    if (left > 0) {
                        Text(
                            stringResource(R.string.still_up_left, left),
                            Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.titleLarge,
                            color = Accent
                        )
                    }
                    Spacer(Modifier.height(40.dp))
                    Button(
                        onClick = {
                            RingActions.confirmedAwake(this@RingActivity)
                            finish()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp)
                    ) { Text(stringResource(R.string.still_up_confirm), fontSize = 24.sp, fontFamily = Loud, fontWeight = FontWeight.Black) }
                }
            }
        }
    }

    private fun secondsToRing() = ((AlarmScheduler.wakeRingAt(this) - System.currentTimeMillis() + 999) / 1000).toInt().coerceIn(0, 60)

    companion object {
        private const val COUNT_MS = 250L
        const val EXTRA_CHECK = "wake_check"
        private const val DIM_CHECK_MS = 10_000L
        private const val MIN_BRIGHTNESS = 0.01f
        private val WAKE_ART_MIN_HEIGHT = 600.dp
        private const val WAKE_ART_MAX_FONT_SCALE = 1.3f
    }
}
