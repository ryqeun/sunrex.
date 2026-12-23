package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.MainActivity
import com.runes.sunrex.R
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import java.time.ZoneId
import java.time.ZonedDateTime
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
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAppTask

/** L3 (CORE-43): scheduler, re-arm receiver and recent-apps guard edges, each effect checked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchedulingEdgesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val now = System.currentTimeMillis()
    private val max = LongRing.MAX_AFTER_ALARM_MS

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        prefs.edit().clear().commit()
        DeviceStorage.prefs(context, "ring_log").edit().clear().commit()
        WallClock.source = { now }
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        AppDatabase.reset()
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1
    private fun wakeChecks() = am.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_WAKE_CHECK }
    private fun rings(id: Long) = am.scheduledAlarms.filter {
        val i = shadowOf(it.operation).savedIntent
        i.action == AlarmReceiver.ACTION_RING && i.getLongExtra(AlarmScheduler.EXTRA_ID, 0) == id
    }

    // ---- the saved "Still up?" check ----

    @Test
    fun aWakeCheckDueMeanwhileIsShownInAMomentAndAFutureOneKeepsItsTime() {
        prefs.edit().putLong("wake_check_at", now - max + 1).commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertEquals(now + AlarmScheduler.CATCH_UP_IN_MS, wakeChecks().single().triggerAtTime)
        assertEquals(1, count("wake check re-armed"))

        prefs.edit().putLong("wake_check_at", now + 120_000).commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertEquals(now + 120_000, wakeChecks().single().triggerAtTime)
    }

    @Test
    fun aWakeCheckThreeHoursLateIsDropped() {
        prefs.edit().putLong("wake_check_at", now - max).commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertTrue(wakeChecks().isEmpty())
        assertFalse(prefs.contains("wake_check_at"))
        assertEquals(1, count("wake check not re-armed: 180 min after its time"))
    }

    @Test
    fun theWakeReRingIsAMinuteAfterTheCheck() {
        AlarmScheduler(context).scheduleWakeRing()
        assertEquals(now + AlarmScheduler.WAKE_CONFIRM_MS, prefs.getLong("at_${AlarmScheduler.WAKE_ID}", 0))
        assertEquals(context.getString(R.string.label_wake_ring), prefs.getString("label_${AlarmScheduler.WAKE_ID}", null))
        assertEquals(1, rings(AlarmScheduler.WAKE_ID).size)
    }

    // ---- test alarm, cancel, skip ----

    @Test
    fun theTestAlarmIsSavedAndComesBackAfterARestart() = runBlocking {
        val at = AlarmScheduler(context).scheduleTest()
        assertEquals(now + 60_000, at)
        assertEquals(at, AlarmScheduler.pendingTest(context))
        assertEquals(context.getString(R.string.label_test), prefs.getString("label_${AlarmScheduler.TEST_ID}", null))
        am.scheduledAlarms.toList().forEach { context.getSystemService(AlarmManager::class.java).cancel(it.operation!!) }
        AlarmScheduler(context).rescheduleAll(detectKill = false)
        assertEquals(1, rings(AlarmScheduler.TEST_ID).size)
    }

    @Test
    fun cancelRemovesEverySlotAndEverySavedDetail() {
        val s = AlarmScheduler(context)
        s.schedule(Alarm(id = 40, hour = 7, minute = 0, days = 127, label = "c", sound = "x"))
        prefs.edit().putString("cu_40", "1,1").commit()
        MissedCheck(context, false, false).catchUp(40, now, "x")
        assertTrue(am.scheduledAlarms.size >= 3)
        s.cancel(40)
        assertTrue(am.scheduledAlarms.isEmpty())
        for (k in listOf("at_", "label_", "sound_", "snz_", "days_", "hm_")) assertFalse(k, prefs.contains("${k}40"))
    }

    @Test
    fun theSkippedRingIsPassedOverOnlyForRepeatingAlarms() {
        val zone = ZoneId.of("UTC")
        val mon = ZonedDateTime.of(2030, 1, 7, 6, 0, 0, 0, zone) // a Monday, 06:00
        val first = AlarmScheduler.nextTrigger(7, 0, 127, mon)
        assertEquals(first + 86_400_000L, AlarmScheduler.nextRing(7, 0, 127, first, mon))
        assertEquals(first, AlarmScheduler.nextRing(7, 0, 127, first - 1, mon))
        assertEquals(first, AlarmScheduler.nextRing(7, 0, 0, first, mon)) // one-time: no skip
    }

    // ---- re-arm with a broken database ----

    private fun breakDatabase() {
        AppDatabase.reset()
        context.getDatabasePath("sunrex.db").apply {
            parentFile?.mkdirs()
            writeText("not a database")
        }
    }

    @Test
    fun aBrokenDatabaseStillGivesEachRepeatingAlarmItsNextTime() = runBlocking {
        prefs.edit()
            .putInt("days_41", 127).putInt("hm_41", 6 * 60 + 30).putString("label_41", "daily").putString("snz_41", "41,3,5,2")
            .putInt("days_42", 0).putInt("hm_42", 7 * 60) // one-time: nothing next
            .putInt("days_43", 127).putInt("hm_43", -1) // no time saved
            .putInt("days_44", 127).putInt("hm_44", 8 * 60).putLong("at_44", now + 3_600_000) // still armed
            .putInt("days_-5", 127).putInt("hm_-5", 8 * 60) // not a real alarm
            .commit()
        breakDatabase()
        AlarmScheduler(context).rescheduleAll(cause = "BOOT_COMPLETED")
        assertEquals(1, count("database unavailable while re-arming"))
        val next = prefs.getLong("at_41", 0)
        assertEquals(AlarmScheduler.nextTrigger(6, 30, 127), next)
        assertEquals("41,3,5,0", prefs.getString("snz_41", null)) // a new wake-up: no snoozes used
        assertEquals("daily", prefs.getString("label_41", null))
        assertFalse(prefs.contains("at_42"))
        assertFalse(prefs.contains("at_43"))
        assertEquals(now + 3_600_000, prefs.getLong("at_44", 0))
        assertFalse(prefs.contains("at_-5"))
    }

    @Test
    fun aOneTimeAlarmThatRangBeforeUnlockIsSwitchedOffAfter() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        val id = dao.upsert(Alarm(hour = 7, minute = 0, label = "once"))
        prefs.edit().putBoolean("disable_$id", true).putBoolean("disable_999", true).commit()
        AlarmScheduler(context).rescheduleAll(detectKill = false)
        assertFalse(dao.get(id)!!.enabled)
        assertFalse(prefs.contains("disable_$id"))
        assertFalse(prefs.contains("disable_999"))
        assertEquals(1, count("switched off one-time alarm $id that rang before unlock"))
        assertTrue(rings(id).isEmpty())
    }

    @Test
    fun aDeletedAlarmsLeftoverIsCancelledAtReArm() = runBlocking {
        prefs.edit().putLong("at_77", now + 3_600_000).putString("label_77", "gone").commit()
        AlarmScheduler(context).rescheduleAll(detectKill = false)
        assertFalse(prefs.contains("at_77"))
        assertFalse(prefs.contains("label_77"))
        assertTrue(rings(77).isEmpty())
    }

    // ---- the re-arm receiver ----

    @Test
    fun anUnexpectedBroadcastIsIgnored() = runBlocking {
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0, days = 127))
        RescheduleReceiver().handle(context, Intent("com.example.POKE"))
        assertEquals(1, count("ignored unexpected broadcast: com.example.POKE"))
        assertTrue(am.scheduledAlarms.isEmpty())
    }

    @Test
    fun eachSystemBroadcastReArmsWithItsCause() = runBlocking {
        val id = AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 7, minute = 0, days = 127))
        for (a in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_TIMEZONE_CHANGED)) {
            am.scheduledAlarms.toList().forEach { context.getSystemService(AlarmManager::class.java).cancel(it.operation!!) }
            RescheduleReceiver().handle(context, Intent(a))
            assertEquals(a, 1, count("reschedule after ${a.substringAfterLast('.')}"))
            assertEquals(a, 1, rings(id).size)
        }
    }

    @Test
    fun aFailedReArmIsLoggedNotThrown() {
        val bad = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun createDeviceProtectedStorageContext(): Context = context.createDeviceProtectedStorageContext()
            override fun getSystemService(name: String): Any? =
                if (name == Context.ALARM_SERVICE) throw IllegalStateException("no alarms") else super.getSystemService(name)
        }
        val line = "reschedule after android.intent.action.TIME_SET FAILED: java.lang.IllegalStateException: no alarms"
        try {
            RescheduleReceiver().onReceive(bad, Intent(Intent.ACTION_TIME_CHANGED))
        } catch (_: NullPointerException) {} // no broadcast to hold open outside a real delivery
        val until = System.currentTimeMillis() + 30_000 // pitest's coverage run is slow: wait, then check exactly
        while (count(line) == 0 && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals(1, count(line))
    }

    // ---- recent apps ----

    private fun task(excluded: Boolean): ActivityManager.AppTask = ShadowAppTask.newInstance().also { t ->
        Shadow.extract<ShadowAppTask>(t).setTaskInfo(
            ActivityManager.RecentTaskInfo().apply {
                baseIntent = Intent().setComponent(ComponentName(context, MainActivity::class.java))
                    .addFlags(if (excluded) Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS else 0)
            }
        )
    }

    private fun excluded(t: ActivityManager.AppTask) = Shadow.extract<ShadowAppTask>(t).isExcludedFromRecents

    @Test
    fun onlyTasksNotAlreadyHiddenAreHiddenAndCounted() {
        val shown = task(false)
        val hidden = task(true)
        val other = ShadowAppTask.newInstance().also {
            Shadow.extract<ShadowAppTask>(it).setTaskInfo(ActivityManager.RecentTaskInfo().apply { baseIntent = Intent() })
        }
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(shown, hidden, other))
        RecentsGuard.hide(context)
        assertTrue(excluded(shown))
        assertFalse(excluded(hidden)) // already flagged: left alone
        assertFalse(excluded(other))
        assertEquals(1, count("main screen hidden from recent apps (1)"))

        RecentsGuard.show(context) // the hidden one (flag set) comes back; the shown one has no flag yet
        assertEquals(1, count("main screen back in recent apps (1)"))
    }

    @Test
    fun nothingToHideLogsNothing() {
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(task(true)))
        RecentsGuard.hide(context)
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(task(false)))
        RecentsGuard.show(context)
        assertEquals(0, count("recent apps ("))
    }

    @Test
    fun aRefusedTaskListIsLogged() {
        val bad = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.ACTIVITY_SERVICE) throw SecurityException("no tasks") else super.getSystemService(name)
        }
        RecentsGuard.hide(bad)
        RecentsGuard.show(bad)
        assertEquals(1, count("recent apps: could not hide the main screen: java.lang.SecurityException: no tasks"))
        assertEquals(1, count("recent apps: could not show the main screen: java.lang.SecurityException: no tasks"))
    }

    // ---- exact boundaries (L3) ----

    @Test
    fun aZeroWakeCheckTimeMeansNoneAndAnUnreadableOneIsRemoved() {
        prefs.edit().putLong("wake_check_at", 0).commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertEquals(0, count("wake check not re-armed"))
        assertTrue(wakeChecks().isEmpty())
        prefs.edit().putString("wake_check_at", "soon").commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertFalse(prefs.contains("wake_check_at"))
        assertEquals(1, count("wake check time unreadable: dropped"))
    }

    @Test
    fun aSavedRingDueThisVeryMomentIsLeftToTheMissedCheck() {
        prefs.edit().putLong("at_7", now).putLong("at_8", now + 1).commit()
        AlarmScheduler(context).rearmFromSnapshot()
        assertTrue(rings(7).isEmpty())
        assertEquals(now + 1, rings(8).single().triggerAtTime)
    }

    @Test
    fun aBrokenDatabaseStillArmsAMidnightAlarmWhoseSavedRingIsDueNow() = runBlocking {
        prefs.edit().putInt("days_45", 127).putInt("hm_45", 0).putLong("at_45", now)
            .putInt("days_0", 127).putInt("hm_0", 9 * 60).commit()
        breakDatabase()
        AlarmScheduler(context).rescheduleAll(cause = "BOOT_COMPLETED")
        assertEquals(AlarmScheduler.nextTrigger(0, 0, 127), prefs.getLong("at_45", 0))
        assertTrue(rings(0).isEmpty()) // id 0 is no alarm
    }

    @Test
    fun aNormalRingCarriesNoCountFromAndIsLogged() {
        AlarmScheduler(context).schedule(Alarm(id = 46, hour = 6, minute = 0, days = 127, label = "x"))
        assertFalse(shadowOf(rings(46).single().operation).savedIntent.hasExtra(AlarmScheduler.EXTRA_COUNT_FROM))
        assertEquals(1, count("scheduled #46 for "))
    }

    @Test
    fun theBootCountIsRememberedWithTheArmedTime() {
        android.provider.Settings.Global.putInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 7)
        AlarmScheduler(context).schedule(Alarm(id = 47, hour = 6, minute = 0, days = 127))
        assertEquals(7, prefs.getInt(AlarmScheduler.BOOT_COUNT, -1))
        assertEquals(now, prefs.getLong(AlarmScheduler.ARMED_AT, 0))
        android.provider.Settings.Global.putInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0)
    }

    @Test
    fun aDueTimeNotYetRungIsKeptWhenTheNextTimeIsArmed() {
        prefs.edit().putLong("at_48", now - 60_000).commit()
        AlarmScheduler(context).schedule(Alarm(id = 48, hour = 6, minute = 0, days = 127))
        assertTrue(prefs.getString("cu_48", null).orEmpty().startsWith("${now - 60_000}"))
        prefs.edit().putLong("at_49", now - 60_000).putInt("days_49", 127).putInt("hm_49", 6 * 60).commit()
        AlarmScheduler(context).scheduleNextLocked(49)
        assertTrue(prefs.getString("cu_49", null).orEmpty().startsWith("${now - 60_000}"))
    }

    @Test
    fun theNextTimeIsStrictlyAfterNow() {
        val z = ZonedDateTime.of(2026, 3, 2, 6, 0, 0, 0, ZoneId.of("UTC"))
        assertEquals(z.plusDays(1).toInstant().toEpochMilli(), AlarmScheduler.nextTrigger(6, 0, 0, z))
        assertEquals(z.plusMinutes(1).toInstant().toEpochMilli(), AlarmScheduler.nextTrigger(6, 1, 0, z))
    }
}
