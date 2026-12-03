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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.runes.sunrex.R
import com.runes.sunrex.alarm.AlarmReceiver
import com.runes.sunrex.alarm.AlarmScheduler
import com.runes.sunrex.alarm.EventLog
import com.runes.sunrex.alarm.LongRing
import com.runes.sunrex.alarm.MissionProgress
import com.runes.sunrex.alarm.RingLog
import com.runes.sunrex.alarm.RingService
import com.runes.sunrex.alarm.RingState
import com.runes.sunrex.alarm.ScreenCheck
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
        enableEdgeToEdge() // Android 15+ draws edge to edge anyway; this keeps system bar contrast right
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
        setContent { SunrexTheme { RingScreen(fallback = intent.hasExtra(AlarmScheduler.EXTRA_ID)) } }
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
            val ringKey = serial.let { MissionProgress.key(RingState.alarmId, RingState.dueAt) }
            androidx.compose.runtime.key(ringKey) {
                Mission(label, RingState.snooze, ringKey, onSnooze = { onSnoozed(label) }) { onSolved() }
            }
        }
    }

    private fun onSnoozed(label: String) {
        EventLog.add(this, "snooze sum solved")
        RingState.dismissing = true
        getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
        AlarmScheduler(this).scheduleSnooze(RingState.snooze, label, RingState.sound)
        if (RingState.ringing.value) RingService.stop(this)
        finish()
    }

    private fun onSolved() {
        EventLog.add(this, "mission solved")
        RingState.dismissing = true
        getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.FALLBACK_ID)
        if (RingState.queued > 0) {
            // Another alarm is waiting: stay on screen, the mission resets for it.
            RingService.stop(this)
        } else {
            if (RingState.ringing.value) RingService.stop(this)
            AlarmScheduler(this).scheduleWakeCheck()
            finish()
        }
    }

    @Composable
    private fun WakeCheck() {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // D5: centred when it fits, scrolls at 200% font; the art steps aside on a small screen or big font.
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val roomForArt = maxHeight > WAKE_ART_MIN_HEIGHT && LocalDensity.current.fontScale <= WAKE_ART_MAX_FONT_SCALE
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (roomForArt) SunrexArt(R.drawable.sunrex_mug, 160.dp)
                    Text(stringResource(R.string.still_up_title), fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.still_up_body), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(48.dp))
                    Button(
                        onClick = {
                            AlarmScheduler(this@RingActivity).confirmAwake()
                            getSystemService(NotificationManager::class.java).cancel(AlarmReceiver.WAKE_ID_NOTIFICATION)
                            finish()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                    ) { Text(stringResource(R.string.still_up_confirm), fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    companion object {
        const val EXTRA_CHECK = "wake_check"
        private const val DIM_CHECK_MS = 10_000L
        private const val MIN_BRIGHTNESS = 0.01f
        private val WAKE_ART_MIN_HEIGHT = 600.dp
        private const val WAKE_ART_MAX_FONT_SCALE = 1.3f
    }
}
