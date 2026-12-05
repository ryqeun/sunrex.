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

/**
 * CORE-43: what the locked-phone paths put into each armed alarm (label, sound, snooze, time), which snapshot entries
 * they skip, and the force-close check against Android's next alarm clock, so a wrong value can't pass unnoticed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchedulerSnapshotTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager get() = context.getSystemService(AlarmManager::class.java)
    private val am get() = shadowOf(manager)
    private val prefs get() = DeviceStorage.prefs(context, "scheduler")
    private val scheduler get() = AlarmScheduler(context)

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    // EventLog is process-wide and outlives each test: count a line before and after instead of searching for it.
    private fun count(line: String) = EventLog.read(context).split(line).size - 1
    private fun logs(line: String, block: () -> Unit) {
        val before = count(line)
        block()
        assertEquals(line, before + 1, count(line))
    }
    private val farHour get() = (java.time.LocalTime.now().hour + 12) % 24 // never due during the test

    /** The armed ring (not backup) intents, by trigger time. */
    private fun rings(): List<Pair<Long, Intent>> = am.scheduledAlarms
        .map { it.triggerAtTime to shadowOf(it.operation as PendingIntent).savedIntent }
        .filter { it.second.action == AlarmReceiver.ACTION_RING }
        .sortedBy { it.first }

    private fun backups(): List<Pair<Long, Intent>> = am.scheduledAlarms
        .map { it.triggerAtTime to shadowOf(it.operation as PendingIntent).savedIntent }
        .filter { it.second.action == AlarmReceiver.ACTION_BACKUP }

    @Test
    fun snapshotRearmCarriesLabelSoundAndSnoozeAndKeepsTheBootStamp() {
        val at = System.currentTimeMillis() + 3_600_000
        prefs.edit().putLong("at_4", at).putString("label_4", "gym").putString("sound_4", "siren")
            .putString("snz_4", "4,3,7,1").putInt("boot_count", 41).putLong("armed_at", 123L).commit()

        logs("phone still locked: re-armed 1 alarm(s) from snapshot") { scheduler.rearmFromSnapshot() }

        val (t, i) = rings().single()
        assertEquals(at, t)
        assertEquals(4L, i.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(at, i.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        assertEquals("gym", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals("siren", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(4, 3, 7, 1), Snooze.from(i))
        assertEquals(at + AlarmScheduler.BACKUP_DELAY_MS, backups().single().first)
        // Locked re-arm doesn't stamp the boot: after unlock, alarms that passed while off still count as "rebooted".
        assertEquals(41, prefs.getInt("boot_count", -1))
        assertEquals(123L, prefs.getLong("armed_at", 0))
    }

    @Test
    fun snapshotRearmDefaultsAndSkipsBadOrPastEntries() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("at_6", now + 600_000) // no label, sound or snooze saved
            .putLong("at_x", now + 600_000) // not an alarm id
            .putLong("at_7", now - 1) // already passed
            .putLong("at_8", now + 1_200_000).putString("snz_8", "garbage").commit()

        logs("re-armed 2 alarm(s) from snapshot") { scheduler.rearmFromSnapshot() }

        val r = rings()
        assertEquals(listOf(6L, 8L), r.map { it.second.getLongExtra(AlarmScheduler.EXTRA_ID, 0) })
        val six = r[0].second
        assertEquals("", six.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals(Sounds.DEFAULT.id, six.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze.NONE, Snooze.from(six))
        assertEquals(Snooze.NONE, Snooze.from(r[1].second))
        assertTrue(prefs.contains("at_7")) // kept: reported as missed after unlock
    }

    @Test
    fun snapshotWithNothingToArmSaysZero() {
        logs("re-armed 0 alarm(s) from snapshot") { scheduler.rearmFromSnapshot() }
        assertTrue(am.scheduledAlarms.isEmpty())
    }

    @Test
    fun lockedRingAtMidnightArmsTheNextOneWithFreshSnoozes() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val id = dao.upsert(Alarm(hour = 0, minute = 0, days = 127, label = "late", sound = "chimes", snoozeCount = 3, snoozeMinutes = 9))
        scheduler.schedule(dao.get(id)!!)
        prefs.edit().putString("snz_$id", "$id,3,9,2").commit() // two snoozes used on this ring
        am.scheduledAlarms.toList().forEach { manager.cancel(it.operation as PendingIntent) }

        scheduler.scheduleNextLocked(id)

        val (t, i) = rings().single()
        assertEquals(AlarmScheduler.nextTrigger(0, 0, 127), t)
        assertEquals("late", i.getStringExtra(AlarmScheduler.EXTRA_LABEL))
        assertEquals("chimes", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(Snooze(id, 3, 9, 0), Snooze.from(i))
    }

    @Test
    fun lockedRingWithoutSnapshotChangesNothing() {
        prefs.edit().putInt("days_5", 127).commit() // time missing
        scheduler.scheduleNextLocked(5)
        prefs.edit().putInt("hm_6", 420).commit() // days missing
        scheduler.scheduleNextLocked(6)
        assertTrue(am.scheduledAlarms.isEmpty())
        assertFalse(prefs.contains("disable_5"))
        assertFalse(prefs.contains("disable_6"))
    }

    @Test
    fun pendingDisablesSkipJunkAndMissingAlarmsAndLogEach() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val keep = dao.upsert(Alarm(hour = 9, minute = 0, label = "keep"))
        val off = dao.upsert(Alarm(hour = 8, minute = 0, label = "off"))
        prefs.edit().putBoolean("disable_$off", true).putBoolean("disable_999", true).putBoolean("disable_zz", true).commit()

        val lines = listOf("$off", "999", "zz").map { "switched off one-time alarm $it that rang before unlock" }
        val before = lines.map { count(it) }
        scheduler.rescheduleAll(detectKill = false)

        assertEquals(before.map { it + 1 }, lines.map { count(it) })
        assertFalse(dao.get(off)!!.enabled)
        assertTrue(dao.get(keep)!!.enabled)
        assertEquals(null, dao.get(999))
        assertTrue(prefs.all.keys.none { it.startsWith("disable_") })
        assertFalse(prefs.contains("at_$off")) // switched off: not re-armed
        assertTrue(prefs.contains("at_$keep"))
    }

    @Test
    fun laterAlarmClockOfOursOrAnAlarmFiringNowIsNoForceClose() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val a = Alarm(id = 9_300L, hour = farHour, minute = 0, days = 127, label = "Mine")
        dao.upsert(a)
        scheduler.schedule(a)
        // A snapshot time within the 5 s slack (firing right now) or in the past is not "our earliest future alarm".
        prefs.edit().putLong("at_9301", System.currentTimeMillis() + 2_000).putLong("at_9302", System.currentTimeMillis() - 90_000_000).commit()
        scheduler.rescheduleAll()
        assertFalse(scheduler.wasKilled())
    }

    @Test
    fun ourEarliestAlarmMissingFromAndroidIsAForceClose() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val a = Alarm(id = 9_400L, hour = farHour, minute = 0, days = 127, label = "Mine")
        dao.upsert(a)
        scheduler.schedule(a)
        // A second, earlier alarm of ours that Android no longer has (PendingIntent kept, alarm dropped: Android 8).
        val early = System.currentTimeMillis() + 120_000
        prefs.edit().putLong("at_9401", early).commit()
        scheduler.rescheduleAll()
        assertTrue(manager.nextAlarmClock!!.triggerTime > early)
        assertTrue(scheduler.wasKilled())
    }

    @Test
    fun alarmFiringNowIsNotMistakenForAnErasedOne() = runBlocking {
        // Only alarm of ours is due within the slack; Android has none left: nothing future to compare, not a kill.
        prefs.edit().putLong("at_9501", System.currentTimeMillis() + 4_000).putInt("boot_count", 0).commit()
        scheduler.rescheduleAll()
        assertFalse(scheduler.wasKilled())
    }

    @Test
    fun switchingAnAlarmOffDisarmsIt() {
        val on = Alarm(id = 31L, hour = farHour, minute = 5, days = 127, label = "on")
        scheduler.schedule(on)
        assertEquals(2, am.scheduledAlarms.size)
        scheduler.schedule(on.copy(enabled = false))
        assertTrue(am.scheduledAlarms.isEmpty())
        assertFalse(prefs.contains("at_31"))
    }

    @Test
    fun snoozeCountsOneMoreUseAndAlarmClocksOpenTheApp() {
        scheduler.scheduleSnooze(Snooze(5, 3, 10, 1), "work", "siren")
        val (_, i) = rings().single()
        assertEquals(Snooze(5, 3, 10, 2), Snooze.from(i))
        assertEquals("siren", i.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        scheduler.scheduleWakeCheck()
        // Every alarm clock we set (ring, backup, wake check) shows the app when its status-bar icon is tapped.
        assertTrue(am.scheduledAlarms.all { it.alarmClockInfo?.showIntent != null })
        assertEquals(3, am.scheduledAlarms.size)
    }

    @Test
    fun lockedPhoneRearmsFromTheSnapshotNotTheDatabase() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        dao.upsert(Alarm(id = 41L, hour = farHour, minute = 0, days = 127, label = "db only"))
        val at = System.currentTimeMillis() + 3_600_000
        prefs.edit().putLong("at_42", at).putString("label_42", "snap").commit()
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(false)
        try {
            logs("phone still locked: re-armed 1 alarm(s) from snapshot") { runBlocking { scheduler.rescheduleAll() } }
            assertEquals(listOf(42L), rings().map { it.second.getLongExtra(AlarmScheduler.EXTRA_ID, 0) })
            assertFalse(prefs.contains("at_41"))
        } finally {
            shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(true)
        }
    }

    @Test
    fun pendingTestAlarmIsRearmedOnlyWhileInTheFuture() = runBlocking {
        val at = scheduler.scheduleTest()
        am.scheduledAlarms.toList().forEach { manager.cancel(it.operation as PendingIntent) }
        prefs.edit().putInt("boot_count", -7).commit() // as after a reboot: not a force-close
        scheduler.rescheduleAll()
        assertEquals(listOf(AlarmScheduler.TEST_ID to at), rings().map { it.second.getLongExtra(AlarmScheduler.EXTRA_ID, 0) to it.first })

        am.scheduledAlarms.toList().forEach { manager.cancel(it.operation as PendingIntent) }
        prefs.edit().putLong("test_at", System.currentTimeMillis() - 1).commit()
        scheduler.rescheduleAll()
        assertTrue(rings().none { it.second.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == AlarmScheduler.TEST_ID })
    }

    @Test
    fun snapshotKeepsTheExactTimeAndDays() {
        scheduler.schedule(Alarm(id = 61L, hour = 6, minute = 37, days = 0b0011111))
        assertEquals(6 * 60 + 37, prefs.getInt("hm_61", -1))
        assertEquals(0b0011111, prefs.getInt("days_61", -1))
    }
}
