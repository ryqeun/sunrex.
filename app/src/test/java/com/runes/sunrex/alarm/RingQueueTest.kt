package com.runes.sunrex.alarm

import android.content.Context
import android.content.Intent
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

/** A4 (issue #9): alarms waiting behind a ring are kept on disk, so they still ring after the process dies. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingQueueTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        AppDatabase.reset()
        RingState.ringing.value = false
        RingState.dismissing = false
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
    }

    @After fun tearDown() {
        RingState.ringing.value = false
        RingState.dismissing = false
        AppDatabase.reset()
    }

    private fun ring(id: Long, at: Long, label: String) = Intent(context, RingService::class.java)
        .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label)
    private fun stop() = Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)

    /** Like kill -9 or a crash: no mission solved, the process is gone, nothing in memory survives. */
    private fun die(c: org.robolectric.android.controller.ServiceController<RingService>) {
        RingState.dismissing = false
        c.destroy()
        RingState.ringing.value = false
        RingState.queued = 0
    }

    @Test
    fun queuedAlarmRingsAfterTheProcessDies() {
        val first = Robolectric.buildService(RingService::class.java, ring(1, now - 60_000, "first")).create().startCommand(0, 1)
        first.withIntent(ring(2, now, "second").also { Snooze(2, 2, 5, 0).putInto(it) }).startCommand(0, 2) // queued
        die(first)

        // Android redelivers the ring (or the ring guard fires): the new process gets the line back.
        val again = Robolectric.buildService(RingService::class.java, ring(1, now - 60_000, "first")).create().startCommand(1, 3)
        assertEquals("first", RingState.label.value)
        assertEquals(1, RingState.queued)
        again.withIntent(stop()).startCommand(0, 4) // mission done: the waiting alarm rings
        assertTrue(RingState.ringing.value)
        assertEquals("second", RingState.label.value)
        assertEquals(Snooze(2, 2, 5, 0), RingState.snooze)
        RingState.dismissing = true
        again.withIntent(stop()).startCommand(0, 5).destroy()
        assertFalse(RingState.ringing.value)
        assertFalse(UnsolvedRing.resume(context, "app start")) // solved: nothing left to resume
    }

    @Test
    fun waitingAlarmFirstInANewProcessKeepsTheCutOffRingInLine() {
        val first = Robolectric.buildService(RingService::class.java, ring(1, now - 60_000, "first")).create().startCommand(0, 1)
        first.withIntent(ring(2, now, "second")).startCommand(0, 2)
        die(first)
        // The waiting alarm's backup reaches the new process before the cut-off ring comes back.
        val again = Robolectric.buildService(RingService::class.java, ring(2, now, "second")).create().startCommand(0, 3)
        assertEquals("second", RingState.label.value)
        assertEquals(1, RingState.queued)
        again.withIntent(stop()).startCommand(0, 4)
        assertEquals("first", RingState.label.value)
        RingState.dismissing = true
        again.withIntent(stop()).startCommand(0, 5).destroy()
    }

    @Test
    fun duplicatesAndOldEntriesAreNotRestored() {
        UnsolvedRing.save(context, ring(1, now, "cur"))
        UnsolvedRing.saveQueue(context, listOf(ring(2, now, "b"), ring(2, now, "b"), ring(3, now - LongRing.MAX_AFTER_ALARM_MS - 1, "old")))
        val back = UnsolvedRing.restoreQueue(context, ring(1, now, "cur"), now)
        assertEquals(listOf(2L), back.map { it.getLongExtra(AlarmScheduler.EXTRA_ID, 0) })
    }

    @Test
    fun labelsAndSoundsSurviveTheRoundTrip() {
        val odd = "a\tb, c;d\nnext"
        UnsolvedRing.saveQueue(
            context,
            listOf(ring(5, now, odd).putExtra(AlarmScheduler.EXTRA_SOUND, "content://media/x?a=1,2").also { Snooze(5, 3, 7, 1).putInto(it) })
        )
        val i = UnsolvedRing.restoreQueue(context, ring(1, now, "cur"), now).single()
        assertEquals("a\tb, c;d next", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals("content://media/x?a=1,2", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(5, 3, 7, 1), Snooze.from(i))
        assertEquals(now, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
    }

    @Test
    fun staleRingHandsOverToTheWaitingAlarmOnResume() {
        UnsolvedRing.save(context, ring(1, now - LongRing.MAX_AFTER_ALARM_MS - 60_000, "stale"))
        UnsolvedRing.saveQueue(context, listOf(ring(2, now - 60 * 60_000, "waiting")))
        assertTrue(UnsolvedRing.resume(context, "app start", now))
        val guard = shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(2L, shadowOf(guard.operation).savedIntent.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
    }
}
