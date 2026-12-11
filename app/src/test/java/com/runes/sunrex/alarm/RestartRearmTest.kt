package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A1: every saved ring (snooze, "Still up?" check and its re-ring) is armed again when the app starts after a restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestartRearmTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager get() = context.getSystemService(AlarmManager::class.java)
    private val am get() = shadowOf(manager)
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")
    private val scheduler get() = AlarmScheduler(context)
    private val users get() = shadowOf(context.getSystemService(android.os.UserManager::class.java))

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
    }

    @After fun close() {
        users.setUserUnlocked(true)
        AppDatabase.reset()
    }

    /** What Android does to an app's alarms on a force-stop or a reboot. */
    private fun eraseAll() = am.scheduledAlarms.toList().forEach { manager.cancel(it.operation as PendingIntent) }

    private fun armed(): List<Pair<Long, Intent>> = am.scheduledAlarms.map { it.triggerAtTime to shadowOf(it.operation as PendingIntent).savedIntent }
    private fun rings(id: Long) = armed().filter { it.second.action == AlarmReceiver.ACTION_RING && it.second.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == id }
    private fun wakeChecks() = armed().filter { it.second.action == AlarmReceiver.ACTION_WAKE_CHECK }

    @Test
    fun pendingSnoozeAndWakeCheckComeBackOnAppStart() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val id = dao.upsert(Alarm(hour = 7, minute = 0, days = 127, label = "work"))
        scheduler.schedule(dao.get(id)!!)
        val snoozeAt = scheduler.scheduleSnooze(Snooze(id, 3, 10, 0), "work", "siren")
        scheduler.scheduleWakeCheck()
        val wakeAt = wakeChecks().single().first
        eraseAll()

        scheduler.rescheduleAll()
        val snooze = rings(AlarmScheduler.snoozeId(id)).single()
        assertEquals(snoozeAt, snooze.first)
        assertEquals("siren", snooze.second.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(id, 3, 10, 1), Snooze.from(snooze.second)) // the use it already counted, not one more
        assertEquals(wakeAt, wakeChecks().single().first)
        assertEquals(1, rings(id).size) // the alarm itself too
    }

    @Test
    fun wakeReRingComesBackAndConfirmingDropsEverything() = runBlocking {
        scheduler.scheduleWakeRing()
        val at = rings(AlarmScheduler.WAKE_ID).single().first
        eraseAll()
        scheduler.rescheduleAll()
        assertEquals(at, rings(AlarmScheduler.WAKE_ID).single().first)

        scheduler.scheduleWakeCheck()
        scheduler.confirmAwake()
        eraseAll()
        scheduler.rescheduleAll()
        assertTrue(wakeChecks().isEmpty())
        assertTrue(rings(AlarmScheduler.WAKE_ID).isEmpty())
    }

    @Test
    fun firedWakeCheckIsNotArmedAgain() = runBlocking {
        scheduler.scheduleWakeCheck()
        scheduler.wakeCheckFired()
        eraseAll()
        scheduler.rescheduleAll()
        assertTrue(wakeChecks().isEmpty())
    }

    @Test
    fun overdueWakeCheckShowsNowButNotAfterThreeHours() = runBlocking {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("wake_check_at", now - 10 * 60_000).commit()
        scheduler.rescheduleAll()
        assertTrue(wakeChecks().single().first - now in 1_000L..5_000L)

        eraseAll()
        prefs.edit().putLong("wake_check_at", now - LongRing.MAX_AFTER_ALARM_MS - 1_000).commit()
        scheduler.rescheduleAll()
        assertTrue(wakeChecks().isEmpty())
        assertFalse(prefs.contains("wake_check_at"))
    }

    @Test
    fun lockedPhoneAfterRebootRearmsSnoozeAndWakeCheck() = runBlocking {
        val snoozeAt = scheduler.scheduleSnooze(Snooze(7, 2, 5, 0), "nap", Sounds.DEFAULT.id)
        scheduler.scheduleWakeCheck()
        eraseAll()
        prefs.edit().putInt("boot_count", -7).commit() // a reboot
        users.setUserUnlocked(false)
        scheduler.rescheduleAll()
        assertEquals(snoozeAt, rings(AlarmScheduler.snoozeId(7)).single().first)
        assertEquals(1, wakeChecks().size)
        assertEquals(-7, prefs.getInt("boot_count", 0)) // still "armed before the reboot": no force-close read later
    }

    @Test
    fun deletedAlarmLeftoverIsDroppedNotRearmed() = runBlocking {
        prefs.edit().putLong("at_77", System.currentTimeMillis() + 3_600_000).putString("label_77", "gone").commit()
        scheduler.rescheduleAll()
        assertTrue(rings(77).isEmpty())
        assertFalse(prefs.contains("at_77"))
    }

    @Test
    fun wakeCheckCountsForTheForceStopCheck() = runBlocking {
        scheduler.scheduleWakeCheck()
        eraseAll()
        scheduler.rescheduleAll()
        assertTrue(scheduler.wasKilled()) // its alarm vanished without a reboot
    }
}
