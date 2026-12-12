package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.robolectric.shadows.util.DataSource

/**
 * L3: every way an alarm reaches the ring service (rings, merges into the current ring, waits in line, or was already
 * solved) settles its next time: a one-time alarm is switched off, a repeating one is armed for its next day.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingServiceNextTimeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = AppDatabase.get(context).alarmDao()
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        AppDatabase.reset()
        RingState.ringing.value = false
        RingState.dismissing = false
        RingState.queued = 0
        DeviceStorage.prefs(context, "ring_log").edit().clear().commit()
        DeviceStorage.prefs(context, "unsolved_ring").edit().clear().commit()
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(0, 0) }
    }

    @After fun tearDown() = AppDatabase.reset()

    private fun add(id: Long, days: Int = 0) = runBlocking { dao.upsert(Alarm(id = id, hour = 7, minute = 0, days = days)) }
    private fun ring(id: Long, at: Long) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at)
    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)

    /** The service's database work runs on its own thread: wait for it (at most 5 s). */
    private fun eventually(what: String, check: () -> Boolean) {
        repeat(250) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (check()) return
            Thread.sleep(20)
        }
        assertTrue(what, check())
    }

    private fun switchedOff(id: Long) = runBlocking { dao.get(id)?.enabled } == false
    private fun armed(id: Long) = am.scheduledAlarms.any { shadowOf(it.operation).savedIntent.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == id }

    private fun start(id: Long, at: Long): ServiceController<RingService> =
        Robolectric.buildService(RingService::class.java, ring(id, at)).create().startCommand(0, 1)

    @Test
    fun aOneTimeAlarmThatRingsIsSwitchedOff() {
        add(1)
        val c = start(1, now - 1_000)
        eventually("#1 switched off") { switchedOff(1) }
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun aRepeatingAlarmThatRingsIsArmedForItsNextDay() {
        add(2, days = 0b1111111)
        val c = start(2, now - 1_000)
        eventually("#2 armed again") { armed(2) }
        assertEquals(true, runBlocking { dao.get(2)?.enabled })
        c.withIntent(stop()).startCommand(0, 2).destroy()
    }

    @Test
    fun anAlarmMergedIntoTheCurrentRingIsSettledToo() {
        add(3)
        add(4)
        val at = (now / 60_000) * 60_000
        val c = start(3, at)
        c.withIntent(ring(4, at + 1)).startCommand(0, 2)
        eventually("#4 switched off") { switchedOff(4) }
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }

    @Test
    fun anAlarmWaitingInLineIsSettledAtOnce() {
        add(5)
        add(6, days = 0b1111111)
        val c = start(5, now - 3 * 60_000)
        c.withIntent(ring(6, now - 1_000)).startCommand(0, 2)
        eventually("#6 armed for its next day while waiting") { armed(6) }
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }

    @Test
    fun anAlreadySolvedRingIsSettledWithoutRinging() {
        add(7)
        RingLog.markDone(context, 7, now - 1_000)
        val c = start(7, now - 1_000)
        eventually("#7 switched off") { switchedOff(7) }
        c.destroy()
    }

    @Test
    fun anAlreadySolvedRingArrivingWhileRingingIsSettledWithoutQueueing() {
        add(8)
        add(9)
        RingLog.markDone(context, 9, now - 1_000)
        val c = start(8, now - 3 * 60_000)
        c.withIntent(ring(9, now - 1_000)).startCommand(0, 2)
        eventually("#9 switched off") { switchedOff(9) }
        assertEquals(0, RingState.queued)
        c.withIntent(stop()).startCommand(0, 3).destroy()
    }
}
