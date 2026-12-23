package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio get() = context.getSystemService(AudioManager::class.java)

    @Before fun setUp() {
        AppDatabase.reset()
        RingState.ringing.value = false
        // Every sound "exists" with 1 s of audio, so the built-in path is used without real decoding.
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
    }

    @After fun tearDown() = AppDatabase.reset()

    private fun ring(id: Long, at: Long, label: String) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)

    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)

    @Test
    fun wakeLockAndVolumeAreRestoredWhenRingingStops() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0) // too quiet: should be raised, then restored
        val c = Robolectric.buildService(RingService::class.java, ring(1, 60_000, "a")).create().startCommand(0, 1)
        assertTrue(RingState.ringing.value)
        assertEquals(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), audio.getStreamVolume(AudioManager.STREAM_ALARM))
        val lock = RingService::class.java.getDeclaredField("wakeLock").apply { isAccessible = true }
            .get(c.get()) as PowerManager.WakeLock // the service's own ring lock, not the media player's
        assertTrue(lock.isHeld)

        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertFalse(RingState.ringing.value)
        assertFalse(lock.isHeld)
        assertEquals(1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun sameMinuteMergesAndLaterAlarmQueues() {
        val minute = 120_000L
        val c = Robolectric.buildService(RingService::class.java, ring(1, minute, "first")).create().startCommand(0, 1)
        c.withIntent(ring(2, minute + 5_000, "twin")).startCommand(0, 2) // same minute: merged
        c.withIntent(ring(3, minute + 60_000, "second")).startCommand(0, 3) // next minute: queued
        assertEquals("first", RingState.label.value)
        assertTrue(RingLog.hasStarted(context, 2, minute + 5_000))
        assertFalse(RingLog.hasStarted(context, 3, minute + 60_000))

        c.withIntent(stop()).startCommand(0, 4) // mission done: the queued alarm rings now
        assertTrue(RingState.ringing.value)
        assertEquals("second", RingState.label.value)
        assertTrue(RingLog.hasStarted(context, 3, minute + 60_000))

        c.withIntent(stop()).startCommand(0, 5).destroy()
        assertFalse(RingState.ringing.value)
    }

    /** B5: during a call the alarm is quiet (vibration stays on); the ramp to full volume restarts after the call. */
    @Test
    fun quietDuringACallFullAfterIt() {
        // No looper idling here: the shadow media player re-posts its loop forever. The 2 s check is called directly.
        audio.mode = AudioManager.MODE_IN_CALL
        val c = Robolectric.buildService(RingService::class.java, ring(1, 60_000, "call")).create().startCommand(0, 1)
        val service = c.get()
        assertTrue(RingState.ringing.value)
        assertEquals("quiet in a call", 0.1f, service.volume, 0.001f)
        service.checkCall()
        assertEquals("stays quiet while the call lasts", 0.1f, service.volume, 0.001f)

        audio.mode = AudioManager.MODE_NORMAL
        service.checkCall()
        assertEquals("ramp restarts at half volume after the call", 0.5f, service.volume, 0.001f)
        assertTrue(EventLog.read(context).contains("call ended: full alarm"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun outputsAreLogged() {
        Robolectric.buildService(RingService::class.java, ring(2, 120_000, "out")).create().startCommand(0, 1).destroy()
        assertTrue(EventLog.read(context).contains("audio outputs:"))
    }

    /** A1: while ringing a guard alarm stays ~30 s ahead; it is gone once the ring ends. */
    @Test
    fun ringGuardIsArmedWhileRingingAndCancelledAfter() {
        val am = shadowOf(context.getSystemService(android.app.AlarmManager::class.java))
        fun guards() = am.scheduledAlarms.count { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_RESUME }
        val c = Robolectric.buildService(RingService::class.java, ring(4, 240_000, "guard")).create().startCommand(0, 1)
        assertEquals(1, guards())
        val guard = am.scheduledAlarms.first { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_RESUME }
        assertEquals(4L, shadowOf(guard.operation).savedIntent.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals(0, guards())
    }

    /** S5: while ringing, the display turning on retries the ring screen (if it isn't up); the watch ends with the ring. */
    @Test
    fun displayTurningOnBringsTheScreenBack() {
        val app = shadowOf(context as android.app.Application)
        fun watches() = app.registeredReceivers.filter { it.intentFilter.hasAction(Intent.ACTION_SCREEN_ON) }
        val c = Robolectric.buildService(RingService::class.java, ring(5, 300_000, "on")).create().startCommand(0, 1)

        // Log lines from the main thread are written in the background: poll briefly.
        fun logged(s: String) = (1..100).any { EventLog.read(context).contains(s) || false.also { Thread.sleep(20) } }
        assertTrue(logged("direct start tried +"))
        assertEquals(1, watches().size)
        RingState.screenVisible = false
        watches().first().broadcastReceiver.onReceive(context, Intent(Intent.ACTION_SCREEN_ON))
        assertTrue(logged("bringing the ring screen back (display turned on +"))
        // CORE-2: each try names the switches Android checks, so a blocked screen can be explained from the log.
        val line = Regex("bringing the ring screen back \\(display turned on .*")
        assertTrue(
            Regex("display over apps (allowed|off), full-screen alert (allowed|BLOCKED); direct start tried")
                .containsMatchIn(line.find(EventLog.read(context))?.value.orEmpty())
        )
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals(0, watches().size)
    }

    /** G1: a real alarm solved within the 15 s screen check is still judged and counted when the ring ends. */
    @Test
    fun quickSolveStillCountsTheScreen() {
        DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
        val at = System.currentTimeMillis() - 1_000
        val c = Robolectric.buildService(RingService::class.java, ring(6, at, "quick")).create().startCommand(0, 1)
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        ScreenCheck.seen(context, RingState.serial.value, RingState.ringStartedAt)
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals("30 days: 1/1 on time, screen 1/1", RingStats.summary(context))
        assertFalse(ScreenCheck.blocked(context))
    }

    // O1 / G4: the watchdog's long-ring cycle, driven by an alarm time in the past (a restarted ring counts from it).
    private fun battery(percent: Int) = shadowOf(context.getSystemService(android.os.BatteryManager::class.java)).run {
        setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, percent)
        setIsCharging(false)
    }

    private fun tick() = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11))

    // The event log outlives a test: count only what this test wrote (after its own marker).
    private val mark = "test start " + java.util.UUID.randomUUID()
    private fun since() = EventLog.read(context).substringAfter(mark, "")
    private fun count(s: String): Int {
        repeat(50) { if (since().contains(s)) return@repeat else Thread.sleep(20) }
        return since().split(s).size - 1
    }
    private fun logged(s: String) = count(s) > 0
    private fun player(c: org.robolectric.android.controller.ServiceController<RingService>) =
        RingService::class.java.getDeclaredField("player").apply { isAccessible = true }.get(c.get()) as android.media.MediaPlayer?
    private fun shiftStart(c: org.robolectric.android.controller.ServiceController<RingService>, ms: Long) =
        RingService::class.java.getDeclaredField("cycleStartElapsed").apply { isAccessible = true }
            .let { f -> f.setLong(c.get(), f.getLong(c.get()) - ms) }

    private fun ringSince(id: Long, minutesAgo: Long): org.robolectric.android.controller.ServiceController<RingService> {
        EventLog.addNow(context, mark)
        val at = System.currentTimeMillis() - minutesAgo * 60_000
        RingLog.markStarted(context, id, at)
        return Robolectric.buildService(RingService::class.java, ring(id, at, "long")).create().startCommand(0, 1)
    }

    private val traced = mutableListOf<Pair<RingTrace.Kind, Long>>()

    @After fun noTrace() {
        RingTrace.listener = null
    }

    private fun trace() {
        RingTrace.listener = { k, id, _, _ -> traced += k to id }
    }

    @Test
    fun unsolvedRingPausesThenRingsAgain() {
        battery(80)
        val c = ringSince(11, 31)
        RingState.screenVisible = true
        tick()
        assertEquals(1, count("long ring: unsolved for 31 min, sound paused for 5 min"))
        assertEquals(null, player(c)) // the sound really stopped
        tick() // still in the pause: logged once, not again
        assertEquals(1, count("sound paused for 5 min"))
        assertTrue(RingState.ringing.value)
        shiftStart(c, 5 * 60_000)
        tick()
        assertEquals(1, count("long ring: ringing again (unsolved for 36 min)"))
        assertTrue(player(c) != null) // the sound really started again
        tick() // ringing on: not logged again
        assertEquals(1, count("long ring: ringing again (unsolved for"))
        assertEquals(0, count("MISSED #11"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun ringEndsUnsolvedAfterThreeHours() {
        battery(80)
        trace()
        val nm = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val before = nm.allNotifications.size
        val c = ringSince(12, 181)
        val at = RingService::class.java.getDeclaredField("currentAt").apply { isAccessible = true }.getLong(c.get())
        tick()
        assertEquals(1, count("ring ended unsolved after 181 min (" + context.getString(com.runes.sunrex.R.string.why_unsolved) + ")"))
        assertTrue(RingState.dismissing)
        assertTrue(RingLog.isDone(context, 12, at))
        assertEquals(listOf(RingTrace.Kind.ENDED_UNSOLVED to 12L), traced.filter { it.first == RingTrace.Kind.ENDED_UNSOLVED })
        assertTrue(nm.allNotifications.size > before) // the missed notice
    }

    @Test
    fun lowBatteryEndsTheRingAfterThirtyMinutes() {
        battery(5) // at the limit counts as low
        ringSince(13, 31)
        tick()
        assertEquals(1, count("ring ended unsolved after 31 min (" + context.getString(com.runes.sunrex.R.string.why_battery) + ")"))
    }

    @Test
    fun batteryJustAboveTheLimitOrChargingKeepsRinging() {
        battery(6)
        val c = ringSince(16, 31)
        RingState.screenVisible = true
        tick()
        assertEquals(0, count("ring ended unsolved"))
        assertEquals(1, count("sound paused for 5 min"))
        c.withIntent(stop()).startCommand(0, 2).destroy()

        battery(2)
        shadowOf(context.getSystemService(android.os.BatteryManager::class.java)).setIsCharging(true)
        val d = ringSince(17, 31)
        RingState.screenVisible = true
        tick()
        assertEquals(0, count("ring ended unsolved"))
        d.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun theFirstThirtyMinutesRingOnEvenOnLowBattery() {
        battery(1)
        val c = ringSince(18, 29)
        RingState.screenVisible = true
        tick()
        assertEquals(0, count("ring ended unsolved"))
        assertEquals(0, count("sound paused"))
        assertTrue(RingState.ringing.value)
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun clockChangeCannotEndTheRing() {
        battery(80)
        val c = ringSince(15, 1)
        RingService::class.java.getDeclaredField("cycleStart").apply { isAccessible = true }
            .let { f -> f.setLong(c.get(), f.getLong(c.get()) - 4 * 60 * 60_000) } // as if the wall clock jumped 4 h
        RingService::class.java.getDeclaredField("currentAt").apply { isAccessible = true }
            .let { f -> f.setLong(c.get(), f.getLong(c.get()) - 4 * 60 * 60_000) }
        tick()
        assertTrue(RingState.ringing.value)
        assertFalse(EventLog.read(context).contains("MISSED #15"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun goneScreenIsBroughtBack() {
        battery(80)
        EventLog.addNow(context, mark)
        val c = Robolectric.buildService(RingService::class.java, ring(14, System.currentTimeMillis(), "gone")).create().startCommand(0, 1)
        RingState.screenVisible = false
        tick()
        assertEquals(1, count("ring screen gone for"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }
}
