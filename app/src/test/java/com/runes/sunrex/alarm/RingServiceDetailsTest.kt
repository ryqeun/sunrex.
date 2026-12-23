package com.runes.sunrex.alarm

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.AppDatabase
import com.runes.sunrex.ui.RingActivity
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowToneGenerator
import org.robolectric.shadows.util.DataSource

/**
 * L3 (CORE-43): the finer effects of a ring that RingServiceTest and RingServiceEffectsTest leave open: what the
 * next alarm in line takes over, which timers a stopped sound leaves behind, the values the ring log reports, the
 * screen routes, and where the three-hour limit counts from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingServiceDetailsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val app get() = shadowOf(context as android.app.Application)
    private val mark = "test start " + java.util.UUID.randomUUID()
    private var clock = System.currentTimeMillis()

    @Before fun setUp() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        DeviceStorage.prefs(context, AlarmScheduler.PREFS).edit().clear().commit()
        DeviceStorage.prefs(context, "unsolved_ring").edit().clear().commit()
        RingState.ringing.value = false
        RingState.dismissing = false
        RingState.screenVisible = true
        RingState.queued = 0
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
        shadowOf(context.getSystemService(android.os.BatteryManager::class.java)).run {
            setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, 80)
            setIsCharging(false)
        }
        EventLog.addNow(context, mark)
        while (app.nextStartedActivity != null) Unit
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        RingState.ringing.value = false
        RingState.dismissing = false
        AppDatabase.reset()
    }

    private fun log() = EventLog.read(context).substringAfter(mark, "")
    private fun count(text: String) = log().split(text).size - 1
    private fun number(pattern: String) = Regex(pattern).findAll(log()).map { it.groupValues[1].toLong() }.toList()

    private fun ring(id: Long, at: Long, label: String = "l", sound: String? = null) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)
        .apply { if (sound != null) putExtra(AlarmScheduler.EXTRA_SOUND, sound) }

    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)
    private fun start(i: Intent): ServiceController<RingService> = Robolectric.buildService(RingService::class.java, i).create().startCommand(0, 1)
    private fun end(c: ServiceController<RingService>) = c.withIntent(stop()).startCommand(0, 9).destroy()

    private fun <T> field(s: RingService, name: String): T =
        @Suppress("UNCHECKED_CAST")
        (RingService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(s) as T)

    private fun player(s: RingService) = field<MediaPlayer?>(s, "player")
    private fun handler(s: RingService) = field<Handler>(s, "handler")
    private fun pending(s: RingService, name: String) = handler(s).hasCallbacks(field<Runnable>(s, name))
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun beepsOnly() = ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(0, 0) }

    /** Moves this ring's start [ms] into the past, on the monotonic clock the long-ring cycle counts on. */
    private fun shiftStart(s: RingService, ms: Long) =
        RingService::class.java.getDeclaredField("cycleStartElapsed").apply { isAccessible = true }.let { f -> f.setLong(s, f.getLong(s) - ms) }

    /** One watchdog round, run by hand (the posted one is taken off first, so exactly one round runs). */
    private fun tick(s: RingService) {
        val w = field<Runnable>(s, "watchdog")
        handler(s).removeCallbacks(w)
        w.run()
    }

    // ---- the next alarm in line ----

    @Test
    fun aSecondAlarmWhileRingingIsKeptForRedelivery() {
        val c = start(ring(201, 60_000, label = "first"))
        assertEquals(Service.START_REDELIVER_INTENT, c.get().onStartCommand(ring(202, 180_000, label = "second"), 0, 2))
        end(c)
    }

    @Test
    fun theNextAlarmInLineTakesOverTheSoundTheStateAndTheNotification() {
        val c = start(ring(203, 60_000, label = "first"))
        val s = c.get()
        c.withIntent(ring(204, 180_000, label = "second")).startCommand(0, 2)
        val old = player(s)!!
        c.withIntent(stop()).startCommand(0, 3)
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(old).state) // the first sound is released, not left playing
        assertTrue(player(s) !== old)
        assertEquals(204L, RingState.alarmId)
        assertEquals(180_000L, RingState.dueAt)
        val n = shadowOf(nm).getNotification(1)
        assertEquals("second", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        end(c)
    }

    @Test
    fun theFirstRingsScreenCheckIsJudgedWhenTheNextOneStartsAndOnlyOnce() {
        beepsOnly()
        val c = start(ring(205, 60_000))
        c.withIntent(ring(206, 180_000)).startCommand(0, 2)
        assertEquals(0, count("screen check: "))
        c.withIntent(stop()).startCommand(0, 3)
        assertEquals(1, count("screen check: ")) // the first ring's check, at once
        idle(16_000)
        assertEquals(2, count("screen check: ")) // and the second ring's, at 15 s: not the first one again
        end(c)
    }

    // ---- what a ring records ----

    @Test
    fun ringStateTakesThisRingsIdSoundAndStartTime() {
        RingState.alarmId = -5
        RingState.sound = "old"
        RingState.ringStartedAt = 0
        val before = System.currentTimeMillis()
        val c = start(ring(207, 60_000, sound = "content://media/7"))
        assertEquals(207L, RingState.alarmId)
        assertEquals("content://media/7", RingState.sound)
        assertTrue(RingState.ringStartedAt >= before)
        end(c)
    }

    @Test
    fun theRingLogsThePhoneModeAndTheBattery() {
        val c = start(ring(208, 60_000))
        assertEquals(1, count("phone mode: ringer "))
        assertEquals(1, Regex("battery -?\\d+%, (not )?charging, battery saver o").findAll(log()).count())
        end(c)
    }

    @Test
    fun latencyIsLoggedFromTheAlarmTimeAndOnlyForARealAlarmTime() {
        val c = start(ring(209, System.currentTimeMillis() - 2_000))
        val latency = number("latency: sound started (-?\\d+)ms after the alarm time")
        assertEquals(1, latency.size)
        assertTrue("$latency", latency[0] in 2_000..60_000)
        val took = number("alarm volume [^,]+, (-?\\d+)ms after service start")
        assertTrue("$took", took.isNotEmpty() && took.all { it in 0..60_000 })
        end(c)
        val c2 = start(ring(210, 0))
        assertEquals(1, count("latency: sound started")) // still only the first ring's
        end(c2)
    }

    @Test
    fun anAlarmTimeTheClockJumpedPastTooIsDoneWithThisRing() {
        val now = System.currentTimeMillis()
        val earlier = now - 3_600_000
        DeviceStorage.prefs(context, AlarmScheduler.PREFS).edit().putString("cu_211", "$earlier;$now,${now - 10}").commit()
        val c = start(ring(211, now))
        assertTrue(RingLog.isDone(context, 211, earlier))
        assertEquals(1, count("ring #211 also covers its time"))
        end(c)
    }

    @Test
    fun aSameMinuteAlarmTheClockJumpedPastTooIsDoneWithThisRing() {
        val now = System.currentTimeMillis() / 60_000 * 60_000
        val earlier = now - 3_600_000
        val c = start(ring(212, now))
        DeviceStorage.prefs(context, AlarmScheduler.PREFS).edit().putString("cu_213", "$earlier;${now + 1},${now - 10}").commit()
        c.withIntent(ring(213, now + 1)).startCommand(0, 2)
        assertTrue(RingLog.isDone(context, 213, earlier))
        end(c)
    }

    // ---- what a stopped sound leaves behind ----

    @Test
    fun aPausedRingLeavesNoRampOrCallTimerBehind() {
        val c = start(ring(214, System.currentTimeMillis()))
        val s = c.get()
        assertTrue(pending(s, "ramp"))
        assertTrue(pending(s, "callWatch"))
        val mp = player(s)!!
        shiftStart(s, 31 * 60_000)
        tick(s)
        assertEquals(1, count("long ring: unsolved for 31 min, sound paused"))
        assertFalse(pending(s, "ramp"))
        assertFalse(pending(s, "callWatch"))
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(mp).state)
        end(c)
    }

    @Test
    fun aPausedBeepingRingLeavesNoBeepTimerBehind() {
        beepsOnly()
        val c = start(ring(215, System.currentTimeMillis()))
        val s = c.get()
        assertTrue(pending(s, "beep"))
        shiftStart(s, 31 * 60_000)
        tick(s)
        assertFalse(pending(s, "beep"))
        assertNull(field<Any?>(s, "tone"))
        end(c)
    }

    @Test
    fun ringingAgainAfterAPauseStartsQuietAgainAndBringsTheScreenBack() {
        val c = start(ring(216, System.currentTimeMillis()))
        val s = c.get()
        idle(11_000)
        assertEquals(1f, s.volume, 0.001f)
        assertFalse(pending(s, "ramp")) // full volume: the ramp is done, no extra step queued
        shiftStart(s, 31 * 60_000)
        tick(s)
        while (app.nextStartedActivity != null) Unit
        shiftStart(s, 5 * 60_000)
        tick(s)
        assertEquals(1, count("long ring: ringing again (unsolved for 36 min)"))
        assertEquals(0.5f, s.volume, 0.001f)
        assertEquals(RingActivity::class.java.name, app.nextStartedActivity?.component?.className)
        end(c)
    }

    // ---- where the three hours count from ----

    @Test
    fun aRingStartingLateCountsItsThreeHoursFromTheAlarmTime() {
        beepsOnly()
        val at = System.currentTimeMillis() - 179 * 60_000
        val c = start(ring(217, at))
        shiftStart(c.get(), 31 * 60_000)
        tick(c.get())
        assertEquals(1, count("MISSED #217"))
    }

    @Test
    fun aRingWithoutAnAlarmTimeCountsFromItsStart() {
        beepsOnly()
        val c = start(ring(218, 0))
        shiftStart(c.get(), 31 * 60_000)
        tick(c.get())
        assertEquals(0, count("MISSED #218"))
        assertEquals(1, count("long ring: unsolved for 31 min, sound paused"))
        end(c)
    }

    // ---- the watchdog ----

    @Test
    fun theWatchdogKeepsWatchingWhileDismissingAndStopsWhenTheRingEnds() {
        beepsOnly()
        val c = start(ring(219, System.currentTimeMillis()))
        val s = c.get()
        RingState.dismissing = true
        tick(s)
        assertTrue(pending(s, "watchdog")) // a queued alarm may still ring next
        RingState.dismissing = false
        end(c)
        val c2 = start(ring(220, System.currentTimeMillis() - 181 * 60_000))
        val s2 = c2.get()
        shiftStart(s2, 31 * 60_000)
        tick(s2)
        assertEquals(1, count("MISSED #220"))
        assertFalse(pending(s2, "watchdog"))
    }

    @Test
    fun theGoneTimeCountsFromWhenTheScreenLeftAndRestartsWhenItCameBack() {
        beepsOnly()
        WallClock.source = { clock }
        val c = start(ring(221, clock))
        val s = c.get()
        RingState.screenVisible = false
        tick(s)
        assertEquals(listOf(0L), number("ring screen gone for (\\d+)s"))
        assertEquals(RingActivity::class.java.name, app.nextStartedActivity?.component?.className)
        clock += 65_000
        tick(s)
        assertEquals(listOf(0L, 65L), number("ring screen gone for (\\d+)s"))
        RingState.screenVisible = true
        tick(s)
        clock += 200_000
        RingState.screenVisible = false
        tick(s)
        assertEquals(listOf(0L, 65L, 0L), number("ring screen gone for (\\d+)s"))
        end(c)
    }

    // ---- screen routes, vibration, clean-up ----

    @Test
    fun aNewRingOpensTheRingScreen() {
        val c = start(ring(222, 60_000))
        assertEquals(RingActivity::class.java.name, app.nextStartedActivity?.component?.className)
        end(c)
    }

    @Test
    @Config(sdk = [33])
    fun aDarkScreenGetsAScreenWakeLockAndItsResultIsLogged() {
        val pm = context.getSystemService(PowerManager::class.java)
        shadowOf(pm).setIsInteractive(false)
        beepsOnly() // no media player: its own wake lock would be the latest
        val c = start(ring(224, 60_000))
        RingState.screenVisible = false
        ShadowPowerManager.clearWakeLocks()
        tick(c.get()) // the screen is gone: brought back with a screen wake
        val wl = ShadowPowerManager.getLatestWakeLock()
        assertNotNull(wl)
        assertEquals("sunrex:screen", shadowOf(wl).tag)
        assertTrue(wl.isHeld)
        idle(800)
        assertEquals(2, count("screen wake: display still off")) // the ring's own wake, then the one bringing it back
        RingState.screenVisible = true
        end(c)
        shadowOf(pm).setIsInteractive(false)
        val c2 = start(ring(225, 60_000))
        shadowOf(pm).setIsInteractive(true)
        idle(800)
        assertEquals(1, count("screen wake: display on"))
        end(c2)
    }

    @Test
    fun aCallAtRingStartIsLogged() {
        audio.mode = AudioManager.MODE_IN_CALL
        val c = start(ring(227, 60_000))
        assertEquals(1, count("in a call: alarm plays quietly with vibration until the call ends"))
        end(c)
        audio.mode = AudioManager.MODE_NORMAL
    }

    @Test
    fun aMutedAlarmVolumeIsRestoredToZeroAndNoTimerOutlivesTheRing() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 0, 0)
        val c = start(ring(228, 60_000))
        val s = c.get()
        assertEquals(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), audio.getStreamVolume(AudioManager.STREAM_ALARM))
        RingState.dismissing = true
        c.destroy()
        assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertFalse(pending(s, "watchdog"))
        assertFalse(pending(s, "callWatch"))
        val tones = ShadowToneGenerator.getPlayedTones().size
        idle(5_000)
        assertEquals(tones, ShadowToneGenerator.getPlayedTones().size)
    }

    @Test
    fun theRingingChannelIsMadeBeforeTheRingAndNeitherSoundsNorVibrates() {
        nm.deleteNotificationChannel(RingService.CHANNEL_ID)
        val c = start(ring(229, 60_000))
        val ch = nm.getNotificationChannel(RingService.CHANNEL_ID)
        assertNotNull(ch)
        assertNull(ch.sound)
        assertFalse(ch.shouldVibrate())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, ch.importance)
        end(c)
    }
}
