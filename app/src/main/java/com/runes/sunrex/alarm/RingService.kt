package com.runes.sunrex.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.runes.sunrex.R
import com.runes.sunrex.data.AppDatabase
import com.runes.sunrex.ui.RingActivity
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Plays the alarm (sound ramp + vibration) until Stop is pressed. */
class RingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var savedVolume = -1
    private var ringVolume = -1
    private var volumeWatch: android.content.BroadcastReceiver? = null
    private var rampStep = 0

    override fun onBind(intent: Intent?): IBinder? = null

    private var startedAt = 0L
    private var sound: String? = null

    private var currentId = Long.MIN_VALUE
    private var currentAt = 0L
    private var countFrom = 0L // L1: the 3 h limit counts from here (the alarm time, or a clock-jump catch-up's start)

    /** Alarms that came due while another was ringing; each rings after the current mission. */
    private val queue = ArrayDeque<Intent>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startedAt = WallClock.now()
        if (intent?.action == ACTION_STOP) return nextOrStop()
        val id = intent?.getLongExtra(AlarmScheduler.EXTRA_ID, 0) ?: 0
        val at = intent?.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) ?: 0
        // Always meet the foreground-service contract first, whatever happens next.
        RingForeground.start(
            this,
            NOTIFICATION_ID,
            buildNotification(if (RingState.ringing.value) RingState.label.value else intent?.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty())
        )
        if (RingState.ringing.value && intent != null) {
            alarmWhileRinging(intent, id, at)
            return START_REDELIVER_INTENT
        }
        if (intent != null) {
            // This ring already started in an earlier process: Android restarted the service after the app died.
            // (Checked from the ring log: the redelivery flag isn't set on every Android version.)
            val redelivered = flags and START_FLAG_REDELIVERY != 0 || RingLog.hasStarted(this, id, at)
            if (redelivered) EventLog.add(this, "ring service restarted by Android after the app died: #$id again (flags $flags)")
            if (queue.isEmpty()) UnsolvedRing.restoreInto(this, queue, intent) // A4: the line a dead process left
            if (RingLog.isDone(this, id, at)) { // L1: solved, then the process died before it stopped
                EventLog.add(this, "ring #$id was already solved or reported missed: not ringing it again")
                scope.launch { scheduleNext(id) } // a repeating alarm still gets its next time
                return nextOrStop()
            }
            beginRing(intent)
            // A restarted process has no screen and no alarm-start privileges: use every route at once.
            if (redelivered) bringBack("restarted after the app died")
        } else {
            EventLog.add(this, "ring service restarted without its alarm (no intent)")
        }
        return START_REDELIVER_INTENT
    }

    /** The mission is over (solved, snoozed, ended, or solved before a restart): the next alarm in line rings, or none. */
    private fun nextOrStop(): Int {
        val next = UnsolvedRing.nextOwed(this, queue) ?: run {
            RingState.dismissing = true // nothing to resume: the saved ring is cleared on destroy
            stopSelf()
            return START_NOT_STICKY
        }
        EventLog.add(this, "next alarm in line: #${next.getLongExtra(AlarmScheduler.EXTRA_ID, 0)}")
        UnsolvedRing.saveQueue(this, queue)
        stopSound()
        beginRing(next)
        bringBack("next alarm in line")
        return START_REDELIVER_INTENT
    }

    /** Another alarm arrived while one is ringing: merge it (same minute), ignore duplicates, or queue it. */
    private fun alarmWhileRinging(intent: Intent, id: Long, at: Long) {
        when {
            id == currentId && at == currentAt -> Unit

            // backup or redelivery of the ring already playing

            // L1: a ring armed again for a time already solved (the clock was moved back): it doesn't queue
            RingLog.isDone(this, id, at) -> {
                EventLog.add(this, "ring #$id was already solved or reported missed: not queued again")
                scope.launch { scheduleNext(id) }
            }

            at / 60_000 == currentAt / 60_000 -> { // same minute: one ring, one mission
                RingLog.markStarted(this, id, at)
                RingTrace.note(RingTrace.Kind.RANG, id, at, Snooze.from(intent))
                MissedCheck.catchUpRang(this, id, at)
                if (id == AlarmScheduler.TEST_ID) {
                    TestLog.cancelled(this) // it rang, but as part of a real alarm: no result is better than "didn't ring"
                } else if (currentId == AlarmScheduler.TEST_ID) {
                    AlarmScheduler(this).oweCheck() // the test now stands for a real alarm too
                }
                EventLog.add(this, "merged #$id into the current ring (same minute)")
                scope.launch { scheduleNext(id) }
            }

            queue.any { it.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == id && it.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0) == at } -> Unit

            else -> {
                queue.addLast(Intent(intent))
                UnsolvedRing.saveQueue(this, queue) // A4: kept on disk, so a process death can't drop it
                RingState.queued = queue.size
                EventLog.add(this, "queued #$id: another alarm is ringing, it rings right after")
                scope.launch { scheduleNext(id) } // L1: its next time is armed now, even if it never gets its turn
            }
        }
    }

    /** The ring going on, for the ring guard. */
    private var ringIntent: Intent? = null

    /** Start (or switch to) ringing for one alarm intent. */
    private fun beginRing(intent: Intent) {
        ringIntent = Intent(intent).setAction(null)
        // If this process dies, the guard alarm rings again within seconds; Android's own restart can take minutes.
        RingGuard.arm(this, ringIntent!!)
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, 0)
        val at = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty()
        sound = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND)
        currentId = id
        currentAt = at
        countFrom = intent.getLongExtra(AlarmScheduler.EXTRA_COUNT_FROM, at)
        val restarted = RingLog.hasStarted(this, id, at)
        cycleStart = LongRing.origin(WallClock.now(), countFrom, restarted)
        cycleStartElapsed = android.os.SystemClock.elapsedRealtime() - (WallClock.now() - cycleStart)
        paused = false
        gentleDone = restarted
        if (!restarted) RingStats.rang(this, id, at, WallClock.now() - at)
        RingTrace.note(if (restarted) RingTrace.Kind.RESUMED else RingTrace.Kind.RANG, id, at, Snooze.from(intent))
        RingLog.markStarted(this, id, at)
        MissedCheck.catchUpRang(this, id, at)
        UnsolvedRing.save(this, intent) // H2: resumes after a reboot or force-stop until solved
        EventLog.add(this, "ringing #$id")
        RingState.label.value = label
        RingState.alarmId = id
        RingState.dueAt = at
        RingState.sound = sound.orEmpty()
        RingState.snooze = Snooze.from(intent)
        RingState.dismissing = false
        RingState.queued = queue.size
        RingState.serial.value++
        AlarmScheduler(this).ringReplacesWakeCheck(id) // a real ring supersedes any pending "Still up?"
        RingConditions.logPhoneMode(this)
        RingConditions.logBattery(this)
        EventLog.add(this, "background: ${EventLog.status(this)}")
        NotifyCheck.problem(this)?.let { EventLog.add(this, "WARNING: $it, so the ring screen alert can't show") }
        val before = ScreenCheck.state(this)
        RingState.ringStartedAt = WallClock.now()
        val serial = RingState.serial.value
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(label))
        showScreen()
        pendingJudge?.let {
            handler.removeCallbacks(it)
            it.run()
        } // the previous ring ended or moved on within 15 s
        pendingJudge = Runnable {
            pendingJudge = null
            ScreenCheck.judge(this, serial, before, id, if (restarted) 0 else at)
        }.also { handler.postDelayed(it, ScreenCheck.TIMEOUT_MS) }
        if (!RingState.ringing.value) {
            RingState.ringing.value = true
            RecentsGuard.hide(this) // A3: nothing of Sunrex to swipe away in recent apps while it rings
            acquire()
            handler.postDelayed(watchdog, WATCHDOG_MS)
        }
        startSound()
        if (at > 0) EventLog.add(this, "latency: sound started ${WallClock.now() - at}ms after the alarm time")
        scope.launch { scheduleNext(id) }
    }

    private suspend fun scheduleNext(id: Long) {
        try {
            scheduleNextInner(id)
        } catch (e: Exception) {
            // Disk full, corrupt or locked database: the ring goes on, and the snapshot re-arms the next one.
            EventLog.add(this, "database failed while ringing ($e): re-arming #$id from the snapshot")
            try {
                AlarmScheduler(this).scheduleNextLocked(id)
            } catch (e2: Exception) {
                EventLog.add(this, "snapshot re-arm failed too: $e2")
            }
        }
        try {
            StandbyService.update(this)
        } catch (e: Exception) {
            EventLog.add(this, "standby notice update failed: $e")
        }
    }

    private suspend fun scheduleNextInner(id: Long) {
        if (id == AlarmScheduler.TEST_ID) return
        if (!DeviceStorage.isUnlocked(this)) return AlarmScheduler(this).scheduleNextLocked(id) // database still locked
        val dao = AppDatabase.get(this).alarmDao()
        val alarm = dao.get(id) ?: return
        if (alarm.repeats) {
            AlarmScheduler(this).schedule(alarm)
        } else {
            dao.upsert(alarm.copy(enabled = false))
            AlarmScheduler(this).cancel(id)
        }
    }

    /**
     * A phone sound comes from another app, which may never answer: it gets [SOUND_WAIT_S] seconds off the main thread,
     * then the ring goes on with the built-in beeps. Built-in sounds are our own files and open directly.
     */
    private fun open(attrs: AudioAttributes, id: String): MediaPlayer? {
        if (Sounds.builtIn(id) != null) return play(attrs, id)
        val task = FutureTask { play(attrs, id) }
        thread(isDaemon = true, name = "ring-sound") { task.run() }
        return try {
            task.get(SOUND_WAIT_S, TimeUnit.SECONDS)
        } catch (_: Exception) {
            thread(isDaemon = true, name = "ring-sound-late") { runCatching { task.get()?.release() } } // never on top of the beeps
            null
        }
    }

    private fun play(attrs: AudioAttributes, id: String): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attrs)
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK) // keeps playing past our 30-min wake lock
            val builtIn = Sounds.builtIn(id)
            if (builtIn != null) {
                resources.openRawResourceFd(builtIn.res).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            } else {
                mp.setDataSource(this, android.net.Uri.parse(id))
            }
            mp.isLooping = true
            rampStart.let { mp.setVolume(it, it) }
            mp.prepare()
            // A file with no audio "plays" silently: treat it as a failure.
            check(mp.duration > 0) { "no audio in $id" }
            mp.start()
            mp
        } catch (_: Exception) {
            mp.release()
            null
        }
    }

    private var playing = ""

    private var focus: AudioFocusRequest? = null

    /** Alarm audio focus while ringing; never pause for other apps. */
    private fun requestFocus(attrs: AudioAttributes) {
        if (focus != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change -> EventLog.add(this, "audio focus changed: $change (still ringing)") }
            .build()
        val r = getSystemService(AudioManager::class.java).requestAudioFocus(req)
        focus = req
        if (r != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) EventLog.add(this, "audio focus not granted ($r), ringing anyway")
    }

    /** Once per ringing session: keep the CPU awake and make sure the alarm is loud enough. */
    private fun acquire() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sunrex:ring")
            .apply { acquire(RING_WAKE_LOCK_MS) }

        val audio = getSystemService(AudioManager::class.java)
        // Below half volume an alarm can sleep through you: raise it while ringing, restore it after.
        savedVolume = -1
        try {
            val cur = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (cur * 2 < max) {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
                savedVolume = cur
                EventLog.add(this, "alarm volume was $cur/$max, raised to $max while ringing")
            }
        } catch (e: Exception) {
            EventLog.add(this, "could not raise alarm volume: $e")
        }
        ringVolume = VolumeGuard.level(this) // H1: the keys can't take it lower while ringing
        if (volumeWatch == null) volumeWatch = VolumeGuard.watch(this) { ringVolume }
    }

    private fun stopSound() {
        handler.removeCallbacks(ramp)
        handler.removeCallbacks(callWatch)
        handler.removeCallbacks(beep)
        player?.run {
            try {
                stop()
            } catch (_: Exception) {}
            release()
        }
        player = null
        tone?.release()
        tone = null
        vibrator?.cancel()
    }

    private fun startSound() {
        val audio = getSystemService(AudioManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pick = MissionPick.forRing(this, RingState.alarmId, RingState.snooze)
        startVibration(attrs, pick.vibrate) // first: whatever the sound does, the phone already shakes
        quietStart = pick.gentle && !gentleDone
        gentleDone = true // a sound that comes back later (watchdog, long ring) is loud
        requestFocus(attrs)
        // Chosen sound first; anything that fails (gone, unreadable, storage locked) falls back to built-in beeps.
        val plan = Sounds.plan(sound, DeviceStorage.isUnlocked(this))
        if (plan.first() != (sound?.takeIf { it.isNotBlank() } ?: Sounds.DEFAULT.id)) {
            EventLog.add(this, "phone still locked: using the built-in sound instead of '$sound'")
        }
        player = null
        for (candidate in plan) {
            player = open(attrs, candidate)
            if (player != null) {
                playing = candidate
                break
            }
            EventLog.add(this, "sound '$candidate' failed")
        }
        val vol = try {
            "${audio.getStreamVolume(AudioManager.STREAM_ALARM)}/${audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)}"
        } catch (
            _: Exception
        ) {
            "?"
        }
        val took = WallClock.now() - startedAt
        EventLog.add(
            this,
            (if (player != null) "sound playing: $playing" else "sound FAILED, using beeps") + ", alarm volume $vol, ${took}ms after service start"
        )
        // Vibration is off for this alarm, but the sound can't be heard: shaking is all that is left.
        startVibration(attrs, !pick.vibrate && RingConditions.unheard(this, player))
        if (player == null) {
            // No usable ringtone on this phone: fall back to a built-in beep.
            tone = try {
                ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
            } catch (_: Exception) {
                null
            }
            handler.post(beep)
        } else {
            quietForCall = false
            rampStep = 0
            setVolume(rampStart)
            handler.postDelayed(ramp, RAMP_INTERVAL_MS)
        }
        RingConditions.logOutputs(this, audio)
        handler.removeCallbacks(callWatch)
        callWatch.run() // a call already going on makes it quiet at once
    }

    private fun startVibration(attrs: AudioAttributes, wanted: Boolean) {
        if (!wanted) return
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Alarm-usage vibration keeps going when the phone is on silent.
            vibrator?.vibrate(pattern, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, attrs)
        }
    }

    private var absentSince = 0L

    /** O1 long-ring cycle: where its 30 min count from, and whether the sound is in a pause. */
    private var cycleStart = 0L
    private var cycleStartElapsed = 0L
    private var paused = false

    /** S1/G1: this ring's screen check, run at 15 s, or earlier if the ring ends or the next one starts first. */
    private var pendingJudge: Runnable? = null

    /** While ringing, keep bringing the mission screen back if it was closed or lost focus. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (!RingState.ringing.value) return
            ringIntent?.let { RingGuard.arm(this@RingService, it) } // still alive: push the guard back
            VolumeGuard.hold(this@RingService, ringVolume) // H1: backup to the volume broadcast
            if (!cycle()) return
            keepSounding()
            if (RingState.dismissing) {
                // Mission just solved: nothing to bring back, but keep watching (a queued alarm rings next).
            } else if (RingState.screenVisible) {
                absentSince = 0
                cancelComeBack()
            } else {
                val now = WallClock.now()
                if (absentSince == 0L) absentSince = now
                // Log the first try and then once a minute, so a screen that never returns is explained.
                val gone = (now - absentSince) / 1000
                bringBack(if (gone % 60 < WATCHDOG_MS / 1000) "ring screen gone for ${gone}s" else null)
            }
            handler.postDelayed(this, WATCHDOG_MS)
        }

        /** Android's media service can die under a playing sound (or a phone's own sound app stop it): start it again. */
        private fun keepSounding() {
            val p = player ?: return // beeping, or no sound at all: nothing that can stop by itself
            if (paused || RingState.dismissing || runCatching { p.isPlaying }.getOrDefault(false)) return
            EventLog.add(this@RingService, "the sound stopped by itself: starting it again")
            stopSound()
            startSound()
        }

        /** O1: pause / re-ring / end an unsolved ring. False = the ring was ended. */
        private fun cycle(): Boolean {
            if (RingState.dismissing) return true
            val c = this@RingService
            val bm = getSystemService(android.os.BatteryManager::class.java)
            val low = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 0..LongRing.BATTERY_MIN_PERCENT && !bm.isCharging
            // H1: counted on the monotonic clock, so changing the phone's clock can't end (or stretch) the ring.
            val sinceStart = android.os.SystemClock.elapsedRealtime() - cycleStartElapsed
            val due = countFrom.takeIf { it > 0 } ?: cycleStart
            when (val p = LongRing.phase(sinceStart, sinceStart + cycleStart - due, low)) {
                LongRing.Phase.PAUSE -> if (!paused) {
                    paused = true
                    stopSound()
                    EventLog.add(c, "long ring: unsolved for ${sinceStart / 60_000} min, sound paused for 5 min")
                }

                LongRing.Phase.RING -> if (paused) {
                    paused = false
                    EventLog.add(c, "long ring: ringing again (unsolved for ${sinceStart / 60_000} min)")
                    startSound()
                    bringBack("long ring: ringing again")
                }

                else -> {
                    val why = getString(if (p == LongRing.Phase.END_TIME) R.string.why_unsolved else R.string.why_battery)
                    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(due))
                    EventLog.add(c, "MISSED #$currentId at $time: ring ended unsolved after ${sinceStart / 60_000} min ($why)")
                    MissedNotice.show(c, currentId, time, RingState.label.value, why)
                    RingTrace.note(RingTrace.Kind.ENDED_UNSOLVED, currentId, currentAt)
                    RingLog.markDone(c, currentId, currentAt) // a restart after this must not ring it again
                    RingState.dismissing = true
                    stop(c) // a queued alarm still rings next
                    return false
                }
            }
            return true
        }
    }

    /**
     * Routes to the ring screen, in this order (S5): the full-screen alert (posted just before this, with the ring
     * notification), then a direct start (allowed with "Display over other apps", and on Android 9 and older), then
     * another try each time the display turns on (some phones only drop starts while the screen is off).
     * Each route is logged with its time after the ring started, so a missing screen can be explained.
     */
    private fun showScreen() {
        val direct = try {
            startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "tried"
        } catch (e: Exception) {
            "failed ($e)"
        }
        EventLog.add(
            this,
            "screen routes: ${routeSwitches()}, " +
                "direct start $direct ${ScreenCheck.sinceRing()}, ${ScreenCheck.state(this)}${wakeScreen()}"
        )
        watchScreenOn()
    }

    private var screenOnWatch: android.content.BroadcastReceiver? = null

    /** While ringing: the moment the display turns on, open the ring screen again if it isn't up. */
    private fun watchScreenOn() {
        if (screenOnWatch != null) return
        screenOnWatch = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (!RingState.ringing.value || RingState.dismissing || RingState.screenVisible) return
                bringBack("display turned on ${ScreenCheck.sinceRing()}")
            }
        }
        // System broadcast, only receivable at runtime; not exported to other apps.
        ContextCompat.registerReceiver(this, screenOnWatch, android.content.IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private var comeBackId = COME_BACK_ID

    /**
     * Every route back to the ring screen at once: a direct start, a NEW full-screen alert (a re-post under the
     * same id can count as an update, and updates never launch), and on Android 13 and older a screen wake
     * (an already-open screen doesn't turn the display on again by itself there). [why] non-null = log it.
     */
    private fun bringBack(why: String?) {
        val open = Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val direct = try {
            startActivity(open)
            "tried"
        } catch (e: Exception) {
            "failed ($e)"
        } // Android 10+ may silently block this; the alert below still works
        val nm = getSystemService(NotificationManager::class.java)
        val old = comeBackId
        comeBackId = if (old == COME_BACK_ID) COME_BACK_ID_2 else COME_BACK_ID
        val pi = PendingIntent.getActivity(this, 5, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(
            comeBackId,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(getString(R.string.come_back_title))
                .setContentText(getString(R.string.come_back_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .build()
        )
        nm.cancel(old)
        val woke = wakeScreen()
        if (why != null) {
            EventLog.add(
                this,
                "bringing the ring screen back ($why) ${ScreenCheck.sinceRing()}: ${ScreenCheck.state(
                    this
                )}; ${routeSwitches()}; direct start $direct, full-screen alert posted$woke"
            )
        }
    }

    private fun cancelComeBack() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.cancel(COME_BACK_ID)
        nm.cancel(COME_BACK_ID_2)
    }

    /**
     * Turn the display on. Android 14+ honours this only with the "turn screen on" app op (TURN_SCREEN_ON), which a
     * build has only if it declares the permission (S4: measured in e2e first). Logs whether the display came on.
     */
    private fun wakeScreen(): String {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isInteractive) return ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !ScreenCheck.turnScreenOnAllowed(this)) return ", no screen wake (not allowed)"
        return try {
            @Suppress("DEPRECATION")
            pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "sunrex:screen").acquire(SCREEN_WAKE_MS)
            handler.postDelayed({ EventLog.add(this, "screen wake: display ${if (pm.isInteractive) "on" else "still off"}") }, SCREEN_WAKE_CHECK_MS)
            ", screen wake tried"
        } catch (e: Exception) {
            ", screen wake failed ($e)"
        }
    }

    private val ramp = object : Runnable {
        override fun run() {
            if (quietForCall) return // the call watch restarts the ramp when the call ends
            rampStep++
            val steps = if (quietStart) GENTLE_STEPS else RAMP_STEPS
            setVolume((rampStart + (1f - rampStart) * rampStep / steps).coerceAtMost(1f))
            if (rampStep < steps) handler.postDelayed(this, RAMP_INTERVAL_MS)
        }
    }

    /** Last player volume set (0..1), for tests. */
    internal var volume = RAMP_START
        private set
    private var quietForCall = false

    /** "Start quietly" for the ring going on; used once per ring. */
    private var quietStart = false
    private var gentleDone = false
    private val rampStart get() = if (quietStart) GENTLE_START else RAMP_START

    private fun setVolume(v: Float) {
        volume = v
        player?.setVolume(v, v)
    }

    /** Phone or VoIP call (or an incoming call ringing). Needs no permission: the audio mode says it. */
    private fun inCall() = when (getSystemService(AudioManager::class.java).mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE -> true
        else -> false
    }

    /** Like the Clock app: during a call, a quiet alarm plus vibration; the full alarm comes back after the call. */
    private val callWatch = object : Runnable {
        override fun run() {
            checkCall()
            handler.postDelayed(this, CALL_CHECK_MS)
        }
    }

    internal fun checkCall() {
        val call = inCall()
        if (call && !quietForCall) {
            quietForCall = true
            handler.removeCallbacks(ramp)
            setVolume(CALL_VOLUME)
            EventLog.add(this@RingService, "in a call: alarm plays quietly with vibration until the call ends")
        } else if (!call && quietForCall) {
            quietForCall = false
            quietStart = false
            rampStep = 0
            setVolume(RAMP_START)
            handler.postDelayed(ramp, RAMP_INTERVAL_MS)
            EventLog.add(this@RingService, "call ended: full alarm")
        }
    }

    private val beep = object : Runnable {
        override fun run() {
            tone?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onDestroy() {
        pendingJudge?.run() // solved within 15 s: still judged (and counted) now
        if (RingState.dismissing) UnsolvedRing.clear(this) // solved, snoozed or ended: nothing to resume
        handler.removeCallbacksAndMessages(null)
        screenOnWatch?.let { runCatching { unregisterReceiver(it) } }
        screenOnWatch = null
        ringVolume = -1 // before the restore below, which lowers it on purpose
        volumeWatch?.let { runCatching { unregisterReceiver(it) } }
        volumeWatch = null
        RingGuard.cancel(this)
        cancelComeBack()
        stopSound()
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        if (savedVolume >= 0) {
            try {
                getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
                EventLog.add(this, "alarm volume restored to $savedVolume")
            } catch (_: Exception) {}
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        RingState.ringing.value = false
        RecentsGuard.show(this)
        super.onDestroy()
    }

    private fun buildNotification(label: String): Notification {
        ensureChannel(this)
        val ringScreen = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(label.ifBlank { getString(R.string.wake_up) })
            .setContentText(getString(R.string.ring_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(ringScreen)
            .setFullScreenIntent(ringScreen, true)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.runes.sunrex.STOP"
        const val CHANNEL_ID = "ringing"

        /** Idempotent. Created early too, so Settings can check it before the first ring. */
        fun ensureChannel(c: Context) {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, c.getString(R.string.channel_ringing), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null) // the service plays the sound itself
                    enableVibration(false)
                }
            )
        }
        private const val NOTIFICATION_ID = 1
        private const val COME_BACK_ID = 5
        private const val COME_BACK_ID_2 = 6
        private const val SCREEN_WAKE_MS = 5_000L
        private const val SCREEN_WAKE_CHECK_MS = 700L
        private const val CALL_VOLUME = 0.1f
        private const val CALL_CHECK_MS = 2_000L

        // Safety cap: covers the whole O1 cycle (3 h after the alarm), including its silent pauses.
        private const val RING_WAKE_LOCK_MS = LongRing.MAX_AFTER_ALARM_MS + 15 * 60 * 1000L

        /** Off, buzz, pause (ms), repeated while ringing. */
        val VIBRATION_PATTERN = longArrayOf(0, 800, 600)
        private const val SOUND_WAIT_S = 3L // well under Android's 5 s "not responding" limit
        private const val WATCHDOG_MS = 10_000L
        private const val RAMP_START = 0.5f
        private const val RAMP_STEPS = 10
        private const val GENTLE_START = 0.1f
        private const val GENTLE_STEPS = 60 // one minute
        private const val RAMP_INTERVAL_MS = 1000L // half volume at once, full after ~10 s

        fun stop(context: Context) {
            context.startService(Intent(context, RingService::class.java).setAction(ACTION_STOP))
        }
    }
}

/**
 * CORE-2: the two switches that let Android open the ring screen from the background, read at each try. Android
 * blocks the start silently, so without this a log can't tell "switch off" from "phone dropped it".
 */
private fun Context.routeSwitches(): String {
    val overlay = android.provider.Settings.canDrawOverlays(this)
    val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    return "display over apps ${if (overlay) "allowed" else "off"}, full-screen alert ${if (fullScreen) "allowed" else "BLOCKED"}"
}
