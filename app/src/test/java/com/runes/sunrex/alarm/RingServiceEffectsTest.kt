package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Looper
import android.os.PowerManager
import android.os.UserManager
import android.os.Vibrator
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.Duration
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowToneGenerator
import org.robolectric.shadows.util.DataSource

/**
 * L3 (CORE-43): each effect of a ring, checked on its own, so a change that drops one (focus, vibration, ramp, the
 * queue, the next time, the clean-up) fails a test. Complements RingServiceTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingServiceEffectsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val app get() = shadowOf(context as android.app.Application)
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val trace = mutableListOf<Pair<RingTrace.Kind, Long>>()

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
        DeviceStorage.prefs(context, "unsolved_ring").edit().clear().commit()
        RingState.ringing.value = false
        RingState.dismissing = false
        RingState.screenVisible = false
        RingState.queued = 0
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
        battery(80)
        RingTrace.listener = { k, id, _, _ -> trace += k to id }
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        RingTrace.listener = null
        RingState.ringing.value = false
        AppDatabase.reset()
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1

    private fun battery(percent: Int) = shadowOf(context.getSystemService(android.os.BatteryManager::class.java)).run {
        setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, percent)
        setIsCharging(false)
    }

    private fun ring(id: Long, at: Long, label: String = "l", sound: String? = null) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)
        .apply { if (sound != null) putExtra(AlarmScheduler.EXTRA_SOUND, sound) }

    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)

    private fun start(i: Intent, flags: Int = 0): ServiceController<RingService> =
        Robolectric.buildService(RingService::class.java, i).create().startCommand(flags, 1)

    private fun <T> field(s: RingService, name: String): T =
        @Suppress("UNCHECKED_CAST")
        (RingService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(s) as T)

    private fun player(s: RingService) = field<MediaPlayer?>(s, "player")
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun eventually(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check()) {
            if (System.currentTimeMillis() > until) throw AssertionError("never: $what")
            Thread.sleep(20)
        }
    }

    /** Long looper idles with a looping shadow player flood the queue (Robolectric): these tests ring with beeps. */
    private fun beepsOnly() = ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(0, 0) }

    private val vibrator get() = context.getSystemService(VibratorManager::class.java).defaultVibrator

    // ---- sound, focus, vibration, ramp ----

    @Test
    fun ringTakesAlarmFocusVibratesAsAnAlarmAndRampsToFullVolume() {
        val c = start(ring(101, 60_000))
        val s = c.get()
        val focus = shadowOf(audio).lastAudioFocusRequest.audioFocusRequest
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, focus.focusGain)
        assertEquals(AudioAttributes.USAGE_ALARM, focus.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, focus.audioAttributes.contentType)
        assertFalse(focus.willPauseWhenDucked())
        assertTrue(shadowOf(vibrator).isVibrating)
        val va = shadowOf(vibrator).vibrationAttributesFromLastVibration as android.os.VibrationAttributes
        assertEquals(android.os.VibrationAttributes.USAGE_ALARM, va.usage)

        val mp = player(s)!!
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(mp).state)
        assertTrue(mp.isLooping)
        assertEquals(AudioAttributes.USAGE_ALARM, shadowOf(mp).audioAttributes.usage)
        assertEquals(0.5f, shadowOf(mp).leftVolume, 0.001f)
        idle(1_000)
        assertEquals(0.55f, s.volume, 0.001f)
        assertEquals(0.55f, shadowOf(mp).rightVolume, 0.001f)
        idle(9_000)
        assertEquals(1f, s.volume, 0.001f)
        idle(5_000)
        assertEquals(1f, s.volume, 0.001f) // stays at full, no step past it
        assertEquals(1, count("sound playing: ${Sounds.DEFAULT.id}, alarm volume"))
        assertEquals(1, count("latency: sound started"))

        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(mp).state)
        assertFalse(shadowOf(vibrator).isVibrating)
        assertEquals(focus, shadowOf(audio).lastAbandonedAudioFocusRequest)
        assertNull(player(s))
    }

    @Test
    fun deniedFocusStillRings() {
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        val c = start(ring(102, 60_000))
        assertTrue(RingState.ringing.value)
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(player(c.get())!!).state)
        assertEquals(1, count("audio focus not granted (0), ringing anyway"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aBrokenChosenSoundFallsBackToTheBuiltInOne() {
        ShadowMediaPlayer.setMediaInfoProvider { d: DataSource ->
            if (d ==
                DataSource.toDataSource(context, android.net.Uri.parse("content://gone/1"))
            ) {
                ShadowMediaPlayer.MediaInfo(0, 0)
            } else {
                ShadowMediaPlayer.MediaInfo(1000, 0)
            }
        }
        val c = start(ring(103, 60_000, sound = "content://gone/1"))
        assertEquals(1, count("sound 'content://gone/1' failed"))
        assertEquals(1, count("sound playing: ${Sounds.DEFAULT.id}"))
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(player(c.get())!!).state)
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    /** Security audit 2026-12-22: the app behind a chosen sound never answers. The ring must not wait for it. */
    @Test
    fun aSoundThatHangsGivesWayToTheBuiltInOne() {
        val hang = DataSource.toDataSource(context, android.net.Uri.parse("content://hang/1"))
        ShadowMediaPlayer.setMediaInfoProvider { d: DataSource ->
            if (d == hang) Thread.sleep(20_000)
            ShadowMediaPlayer.MediaInfo(1000, 0)
        }
        val t0 = System.nanoTime()
        val c = start(ring(109, 60_000, sound = "content://hang/1"))
        assertTrue("took too long", System.nanoTime() - t0 < 6_000_000_000L)
        assertEquals(1, count("sound 'content://hang/1' failed"))
        assertEquals(1, count("sound playing: ${Sounds.DEFAULT.id}"))
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(player(c.get())!!).state)
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aSoundThatDiesMidRingStartsAgain() {
        val c = start(ring(70, 7_000_000L))
        val first = player(c.get())!!
        idle(11_000)
        assertTrue("left alone while it plays", first === player(c.get()))
        first.stop() // what a crash of Android's media service leaves behind
        idle(10_500)
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(player(c.get())!!).state)
        assertTrue(first !== player(c.get()))
        eventually("logged") { count("the sound stopped by itself") == 1 }
        c.destroy()
    }

    private fun options(id: Long, vibrate: Boolean = true, gentle: Boolean = false) =
        MissionPick.save(ApplicationProvider.getApplicationContext(), com.runes.sunrex.data.Alarm(id, 7, 0, vibrate = vibrate, gentle = gentle))

    @Test
    fun aQuietStartTakesAMinuteAndASoundThatComesBackIsLoud() {
        options(71, gentle = true)
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(600_000, 0) } // a short loop floods the queue
        val c = start(ring(71, 7_100_000L))
        assertEquals(0.1f, c.get().volume, 0.001f)
        idle(10_500)
        assertTrue("${c.get().volume}", c.get().volume < 0.4f)
        idle(51_000)
        assertEquals(1f, c.get().volume, 0.001f)
        player(c.get())!!.stop()
        idle(10_500)
        assertTrue("${c.get().volume}", c.get().volume >= 0.5f)
        c.destroy()
    }

    @Test
    fun vibrationCanBeOffButNeverWhenTheSoundCantBeHeard() {
        options(72, vibrate = false)
        val c = start(ring(72, 7_200_000L))
        assertTrue(!shadowOf(vibrator).isVibrating)
        c.destroy()
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(0, 0) }
        val d = start(ring(72, 7_300_000L))
        assertTrue(shadowOf(vibrator).isVibrating)
        d.destroy()
    }

    @Test
    fun noPlayableSoundBeepsEverySecond() {
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(0, 0) }
        val c = start(ring(104, 60_000))
        assertNull(player(c.get()))
        assertEquals(1, count("sound FAILED, using beeps"))
        val before = ShadowToneGenerator.getPlayedTones().size
        idle(3_000)
        assertTrue(ShadowToneGenerator.getPlayedTones().size - before >= 3)
        assertTrue(shadowOf(vibrator).isVibrating) // vibration does not depend on the sound
        c.withIntent(stop()).startCommand(0, 2).destroy()
        val after = ShadowToneGenerator.getPlayedTones().size
        idle(3_000)
        assertEquals(after, ShadowToneGenerator.getPlayedTones().size) // beeps end with the ring
    }

    @Test
    fun lockedPhoneUsesTheBuiltInSound() {
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        val c = start(ring(105, 60_000, sound = "content://media/1"))
        assertEquals(1, count("phone still locked: using the built-in sound instead of 'content://media/1'"))
        assertEquals(1, count("sound playing: ${Sounds.DEFAULT.id}"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(true)
    }

    @Test
    fun theChosenBuiltInSoundPlaysWithoutTheLockedNote() {
        val other = Sounds.BUILT_IN.first { it != Sounds.DEFAULT }.id
        val c = start(ring(106, 60_000, sound = other))
        assertEquals(1, count("sound playing: $other"))
        assertEquals(0, count("phone still locked"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aCallInCommunicationOrRingingIsQuietToo() {
        for (mode in listOf(AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)) {
            audio.mode = mode
            val c = start(ring(107, 60_000))
            assertEquals(0.1f, c.get().volume, 0.001f)
            idle(3_000) // no ramp during the call
            assertEquals(0.1f, c.get().volume, 0.001f)
            audio.mode = AudioManager.MODE_NORMAL
            idle(2_000) // the 2 s call check notices the end
            assertTrue(c.get().volume >= 0.5f)
            c.withIntent(stop()).startCommand(0, 2).destroy()
        }
        assertEquals(2, count("in a call: alarm plays quietly"))
    }

    // ---- volume and wake lock ----

    @Test
    fun halfVolumeIsLoudEnoughAndIsLeftAlone() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val half = (max + 1) / 2 // cur * 2 >= max
        audio.setStreamVolume(AudioManager.STREAM_ALARM, half, 0)
        val c = start(ring(108, 60_000))
        assertEquals(half, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(0, count("raised to"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals(half, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(0, count("alarm volume restored"))
    }

    @Test
    fun lowVolumeIsRaisedAndRestoredWithLogs() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val low = max / 2 - 1
        audio.setStreamVolume(AudioManager.STREAM_ALARM, low, 0)
        val c = start(ring(109, 60_000))
        assertEquals(1, count("alarm volume was $low/$max, raised to $max while ringing"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertEquals(1, count("alarm volume restored to $low"))
    }

    @Test
    fun theWakeLockIsHeldWithATimeout() {
        ShadowPowerManager.clearWakeLocks()
        val c = start(ring(110, 60_000))
        val lock = field<PowerManager.WakeLock>(c.get(), "wakeLock")
        assertTrue(lock.isHeld)
        assertEquals("sunrex:ring", shadowOf(lock).tag)
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertFalse(lock.isHeld)
    }

    @Test
    fun keysCannotLowerTheVolumeWhileRinging() {
        beepsOnly()
        val c = start(ring(111, 60_000))
        val ringing = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        assertTrue(app.registeredReceivers.any { it.intentFilter.hasAction("android.media.VOLUME_CHANGED_ACTION") })
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        RingState.screenVisible = true
        idle(10_500) // the watchdog holds it too, even without the broadcast
        assertEquals(ringing, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertFalse(app.registeredReceivers.any { it.intentFilter.hasAction("android.media.VOLUME_CHANGED_ACTION") })
    }

    // ---- start, restart, stop ----

    @Test
    fun theRingIsAForegroundServiceWithItsLabel() {
        val c = start(ring(112, 60_000, label = "standup"))
        val n = shadowOf(c.get()).lastForegroundNotification
        assertEquals("standup", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertNotNull(n.fullScreenIntent)
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(RingService.CHANNEL_ID, n.channelId)
        val ch = nm.getNotificationChannel(RingService.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, ch.importance)
        assertNull(ch.sound) // the service plays it
        assertFalse(ch.shouldVibrate())
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun anUnlabelledRingSaysWakeUp() {
        val c = start(ring(113, 60_000, label = ""))
        assertEquals(
            context.getString(com.runes.sunrex.R.string.wake_up),
            shadowOf(c.get()).lastForegroundNotification.extras.getString(android.app.Notification.EXTRA_TITLE)
        )
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aRestartWithoutItsIntentIsLoggedAndWaits() {
        val c = Robolectric.buildService(RingService::class.java).create()
        assertEquals(Service.START_REDELIVER_INTENT, c.get().onStartCommand(null, 0, 1))
        assertEquals(1, count("ring service restarted without its alarm (no intent)"))
        assertFalse(RingState.ringing.value)
        c.destroy()
    }

    @Test
    fun aRedeliveredRingIsResumedAndBroughtBack() {
        val at = System.currentTimeMillis() - 60_000
        val c = start(ring(114, at), flags = Service.START_FLAG_REDELIVERY)
        assertEquals(1, count("ring service restarted by Android after the app died: #114 again (flags 1)"))
        assertEquals(1, count("bringing the ring screen back (restarted after the app died)"))
        assertTrue(RingState.ringing.value)
        assertTrue(trace.contains(RingTrace.Kind.RANG to 114L)) // the flag alone isn't a started ring
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aRingStartedBeforeTheDeathResumesWithoutCountingAgain() {
        DeviceStorage.prefs(context, "ring_stats").edit().clear().commit()
        val at = System.currentTimeMillis() - 60_000
        RingLog.markStarted(context, 115, at)
        val c = start(ring(115, at))
        assertEquals(listOf(RingTrace.Kind.RESUMED to 115L), trace)
        assertEquals(1, count("bringing the ring screen back (restarted after the app died)"))
        assertEquals(0, RingStats.totals(context)[RingStats.Kind.DUE.ordinal]) // counted once, before the death
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aSolvedRingRedeliveredStopsAtOnce() {
        val at = 1_800_000_000_000L
        RingLog.markStarted(context, 116, at)
        RingLog.markDone(context, 116, at)
        val c = Robolectric.buildService(RingService::class.java, ring(116, at)).create()
        assertEquals(Service.START_NOT_STICKY, c.get().onStartCommand(ring(116, at), Service.START_FLAG_REDELIVERY, 1))
        assertFalse(RingState.ringing.value)
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        assertTrue(RingState.dismissing)
        assertEquals(1, count("ring #116 was already solved or reported missed: not ringing it again"))
        assertTrue(trace.isEmpty())
        c.destroy()
    }

    @Test
    fun aNewRingReturnsRedeliverAndStopReturnsNotSticky() {
        val c = Robolectric.buildService(RingService::class.java).create()
        assertEquals(Service.START_REDELIVER_INTENT, c.get().onStartCommand(ring(117, 60_000), 0, 1))
        assertEquals(Service.START_NOT_STICKY, c.get().onStartCommand(stop(), 0, 2))
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        c.destroy()
        assertFalse(RingState.ringing.value)
    }

    @Test
    fun ringStateDescribesTheRing() {
        val serial = RingState.serial.value
        RingState.dismissing = true
        val snz = Snooze(118, 3, 9, 1)
        val i = ring(118, 1_800_000_000_000L, label = "gym", sound = Sounds.DEFAULT.id).also { snz.putInto(it) }
        val c = start(i)
        assertEquals(118L, RingState.alarmId)
        assertEquals(1_800_000_000_000L, RingState.dueAt)
        assertEquals("gym", RingState.label.value)
        assertEquals(Sounds.DEFAULT.id, RingState.sound)
        assertEquals(snz, RingState.snooze)
        assertFalse(RingState.dismissing)
        assertEquals(serial + 1, RingState.serial.value)
        assertEquals(0, RingState.queued)
        assertTrue(RingState.ringStartedAt > 0)
        assertEquals(1, count("ringing #118"))
        assertEquals(1, count("background: "))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aRealRingCancelsThePendingWakeCheck() {
        AlarmScheduler(context).scheduleWakeCheck()
        prefs.edit().putLong("at_${AlarmScheduler.WAKE_ID}", System.currentTimeMillis() + 60_000).commit()
        val c = start(ring(119, 60_000))
        assertEquals(0L, prefs.getLong("wake_check_at", 0))
        assertFalse(prefs.contains("at_${AlarmScheduler.WAKE_ID}"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun theRingIsSavedUntilSolvedAndKeptIfTheServiceDiesUnsolved() {
        val ur = DeviceStorage.prefs(context, "unsolved_ring")
        val c = start(ring(120, 60_000, label = "keep"))
        assertEquals(120L, ur.getLong("id", 0))
        assertEquals("keep", ur.getString("label", null))
        c.destroy() // died without a stop: still owed
        assertEquals(120L, ur.getLong("id", 0))

        val c2 = start(ring(121, 120_000))
        c2.withIntent(stop()).startCommand(0, 2).destroy() // stopped: nothing to resume
        assertFalse(ur.contains("id"))
    }

    // ---- alarms arriving while ringing ----

    @Test
    fun aDuplicateOfTheRingingAlarmChangesNothing() {
        val c = start(ring(122, 60_000))
        val before = RingState.serial.value
        c.withIntent(ring(122, 60_000)).startCommand(0, 2)
        assertEquals(before, RingState.serial.value)
        assertEquals(0, RingState.queued)
        assertEquals(0, count("queued #122"))
        assertEquals(0, count("merged #122"))
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }

    @Test
    fun aQueuedAlarmIsQueuedOnceSavedAndRingsNextWithItsScreen() {
        val c = start(ring(123, 60_000, label = "a"))
        c.withIntent(ring(124, 180_000, label = "b")).startCommand(0, 2)
        c.withIntent(ring(124, 180_000, label = "b")).startCommand(0, 3) // its backup: already queued
        assertEquals(1, RingState.queued)
        assertEquals(1, count("queued #124: another alarm is ringing, it rings right after"))
        assertTrue(DeviceStorage.prefs(context, "unsolved_ring").getString("queue", "").orEmpty().contains("b"))

        assertEquals(Service.START_REDELIVER_INTENT, c.get().onStartCommand(stop(), 0, 4))
        assertEquals("b", RingState.label.value)
        assertEquals(0, RingState.queued)
        assertEquals(1, count("next alarm in line: #124"))
        assertEquals(1, count("bringing the ring screen back (next alarm in line)"))
        assertTrue(RingState.ringing.value)
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(player(c.get())!!).state)
        assertFalse(DeviceStorage.prefs(context, "unsolved_ring").getString("queue", "").orEmpty().contains("b"))
        c.withIntent(stop()).startCommand(0, 5).destroy()
    }

    @Test
    fun aSolvedTimeArrivingWhileRingingIsNotQueued() {
        RingLog.markDone(context, 125, 240_000)
        val c = start(ring(126, 60_000))
        c.withIntent(ring(125, 240_000)).startCommand(0, 2)
        assertEquals(0, RingState.queued)
        assertEquals(1, count("ring #125 was already solved or reported missed: not queued again"))
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }

    @Test
    fun aSameMinuteAlarmIsMergedAndTraced() {
        val c = start(ring(127, 60_000))
        c.withIntent(ring(128, 119_999)).startCommand(0, 2)
        assertEquals(1, count("merged #128 into the current ring (same minute)"))
        assertTrue(trace.contains(RingTrace.Kind.RANG to 128L))
        assertTrue(RingLog.hasStarted(context, 128, 119_999))
        c.withIntent(ring(129, 120_000)).startCommand(0, 3) // next minute: queued, not merged
        assertEquals(1, RingState.queued)
        c.withIntent(stop()).startCommand(0, 4).withIntent(stop()).startCommand(0, 5).destroy()
    }

    // ---- the next time of each alarm ----

    @Test
    fun aOneTimeAlarmIsSwitchedOffAndARepeatingOneArmedAgainAfterItRings() = runBlocking<Unit> {
        val dao = AppDatabase.get(context).alarmDao()
        val once = dao.upsert(Alarm(hour = 7, minute = 0, label = "once"))
        val daily = dao.upsert(Alarm(hour = 8, minute = 0, days = 127, label = "daily"))
        AlarmScheduler(context).schedule(dao.get(once)!!)
        val c = start(ring(once, 60_000))
        eventually("one-time alarm switched off") { runBlocking { dao.get(once)?.enabled == false } }
        eventually("its saved time dropped") { !prefs.contains("at_$once") }
        c.withIntent(ring(daily, 60_000 + 5_000)).startCommand(0, 2) // merged: its next day is armed
        eventually("repeating alarm armed again") { prefs.getLong("at_$daily", 0) > System.currentTimeMillis() }
        assertTrue(runBlocking { dao.get(daily)!!.enabled })
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }

    @Test
    fun theTestAlarmHasNoNextTime() {
        val c = start(ring(AlarmScheduler.TEST_ID, 60_000))
        Thread.sleep(200)
        assertFalse(prefs.contains("at_${AlarmScheduler.TEST_ID}"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun beforeFirstUnlockTheNextTimeComesFromTheSnapshot() {
        val id = 130L
        prefs.edit().putInt("days_$id", 127).putInt("hm_$id", 6 * 60 + 30).putString("label_$id", "snap").commit()
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        try {
            val c = start(ring(id, 60_000))
            eventually("next time from the snapshot") { prefs.getLong("at_$id", 0) > System.currentTimeMillis() }
            c.withIntent(stop()).startCommand(0, 2).destroy()
        } finally {
            shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(true)
        }
    }

    @Test
    fun aBrokenDatabaseStillArmsTheNextTimeFromTheSnapshot() {
        val id = 131L
        prefs.edit().putInt("days_$id", 127).putInt("hm_$id", 6 * 60 + 30).commit()
        AppDatabase.reset()
        context.getDatabasePath("sunrex.db").apply {
            parentFile?.mkdirs()
            writeText("not a database")
        }
        val c = start(ring(id, 60_000))
        eventually("database failure logged") { count("database failed while ringing") == 1 }
        eventually("next time from the snapshot") { prefs.getLong("at_$id", 0) > System.currentTimeMillis() }
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    // ---- watchdog, screen routes, clean-up ----

    @Test
    fun theWatchdogBringsTheScreenBackWithTwoAlternatingAlerts() {
        beepsOnly()
        val c = start(ring(132, System.currentTimeMillis()))
        RingState.screenVisible = false
        idle(10_500)
        val first = listOf(5, 6).filter { shadowOf(nm).getNotification(it) != null }
        assertEquals(1, first.size)
        idle(10_000)
        val second = listOf(5, 6).filter { shadowOf(nm).getNotification(it) != null }
        assertEquals(1, second.size)
        assertTrue(first != second) // a NEW alert each time: an update never launches the screen
        val n = shadowOf(nm).getNotification(second[0])
        assertNotNull(n.fullScreenIntent)
        RingState.screenVisible = true
        idle(10_000)
        assertTrue(listOf(5, 6).none { shadowOf(nm).getNotification(it) != null }) // back on screen: alerts gone
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun theWatchdogPushesTheGuardBackWhileRinging() {
        beepsOnly()
        val am = shadowOf(context.getSystemService(AlarmManager::class.java))
        fun guardAt() = am.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_RESUME }.maxOfOrNull { it.triggerAtTime }
        val c = start(ring(133, System.currentTimeMillis()))
        RingState.screenVisible = true
        val first = guardAt()!!
        idle(10_500)
        assertTrue(guardAt()!! > first)
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertNull(guardAt())
    }

    @Test
    fun whileDismissingTheWatchdogLeavesTheScreenAlone() {
        beepsOnly()
        val c = start(ring(134, System.currentTimeMillis()))
        RingState.screenVisible = false
        RingState.dismissing = true
        idle(30_500)
        assertEquals(0, count("ring screen gone"))
        assertTrue(listOf(5, 6).none { shadowOf(nm).getNotification(it) != null })
        RingState.dismissing = false
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aGoneScreenIsLoggedOnceAMinute() {
        beepsOnly()
        val c = start(ring(135, System.currentTimeMillis()))
        RingState.screenVisible = false
        idle(130_000)
        val lines = Regex("ring screen gone for (\\d+)s").findAll(EventLog.read(context)).map { it.groupValues[1].toLong() }.toList()
            .takeLast(3)
        assertTrue("$lines", lines.size >= 3 && lines.all { it % 60 < 10 })
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun anEndedUnsolvedRingIsReportedOnceAndStops() {
        beepsOnly()
        val at = System.currentTimeMillis() - 181 * 60_000
        RingLog.markStarted(context, 136, at)
        start(ring(136, at, label = "late"))
        RingState.screenVisible = true
        while (app.nextStartedService != null) Unit
        idle(10_500)
        assertEquals(1, count("MISSED #136"))
        assertTrue(trace.contains(RingTrace.Kind.ENDED_UNSOLVED to 136L))
        assertTrue(RingLog.isDone(context, 136, at))
        assertTrue(RingState.dismissing)
        assertEquals(RingService.ACTION_STOP, app.nextStartedService?.action)
        assertTrue(
            shadowOf(nm).allNotifications.any {
                it.channelId != RingService.CHANNEL_ID &&
                    it.extras.getString(android.app.Notification.EXTRA_TITLE).orEmpty().isNotEmpty()
            }
        )
        idle(30_000)
        assertEquals(1, count("MISSED #136")) // the watchdog stopped
    }

    @Test
    fun aCatchUpRingCountsItsThreeHoursFromWhenItWasArmed() {
        beepsOnly()
        val at = System.currentTimeMillis() - 4 * 60 * 60_000 // wall-clock time long past (the clock jumped)
        val i = ring(137, at).putExtra(AlarmScheduler.EXTRA_COUNT_FROM, System.currentTimeMillis())
        RingLog.markStarted(context, 137, at)
        val c = start(i)
        RingState.screenVisible = true
        idle(10_500)
        assertEquals(0, count("MISSED #137"))
        assertTrue(RingState.ringing.value)
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    @Config(sdk = [33])
    fun aDarkScreenIsWokenOnAndroid13() {
        val pm = context.getSystemService(PowerManager::class.java)
        shadowOf(pm).setIsInteractive(false)
        ShadowPowerManager.clearWakeLocks()
        val c = start(ring(141, 60_000))
        assertEquals(1, count(", screen wake tried"))
        assertEquals(1, count("screen routes: display over apps "))
        assertEquals(1, count("full-screen alert allowed")) // always allowed before Android 14
        idle(800)
        assertEquals(1, count("screen wake: display "))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aDarkScreenOnAndroid14IsWokenOnlyWithTheAppOp() {
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(false)
        val ops = shadowOf(context.getSystemService(android.app.AppOpsManager::class.java))
        ops.setMode("android:turn_screen_on", android.os.Process.myUid(), context.packageName, android.app.AppOpsManager.MODE_IGNORED)
        val c = start(ring(142, 60_000))
        assertEquals(1, count(", no screen wake (not allowed)"))
        assertEquals(0, count(", screen wake tried"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        ops.setMode("android:turn_screen_on", android.os.Process.myUid(), context.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        val c2 = start(ring(144, 60_000))
        assertEquals(1, count(", screen wake tried"))
        c2.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aLitScreenIsNotWoken() {
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        val c = start(ring(143, 60_000))
        assertEquals(0, count("screen wake"))
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun theRouteSwitchesAreNamed() {
        ShadowSettings.setCanDrawOverlays(true)
        val c = start(ring(138, 60_000))
        assertEquals(1, count("screen routes: display over apps allowed, full-screen alert "))
        c.withIntent(stop()).startCommand(0, 2).destroy()
        ShadowSettings.setCanDrawOverlays(false)
        val c2 = start(ring(139, 60_000))
        assertEquals(1, count("screen routes: display over apps off, full-screen alert "))
        c2.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun destroyCleansUpEverything() {
        beepsOnly()
        val c = start(ring(140, 60_000))
        RingState.screenVisible = false
        idle(10_500) // a come-back alert is up
        val s = c.get()
        c.withIntent(stop()).startCommand(0, 2).destroy()
        assertTrue(listOf(5, 6).none { shadowOf(nm).getNotification(it) != null })
        assertFalse(app.registeredReceivers.any { it.intentFilter.hasAction(Intent.ACTION_SCREEN_ON) })
        assertFalse(RingState.ringing.value)
        assertNull(player(s))
        val before = s.volume
        idle(5_000)
        assertEquals(before, s.volume, 0.0001f) // no ramp step after the end
    }
}
