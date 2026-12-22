package com.runes.sunrex.alarm

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.data.Alarm
import com.runes.sunrex.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RescheduleReceiverTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val am get() = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Before fun clean() {
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
    }

    @After fun close() = AppDatabase.reset()

    private fun waitFor(what: String, cond: () -> Boolean) {
        repeat(200) {
            if (cond()) return
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        throw AssertionError("timed out: $what")
    }

    private fun send(action: String) = context.sendBroadcast(Intent(action).setPackage(context.packageName))

    /** B4: granting "Alarms & reminders" (Android 12) arms alarms right away, without opening the app. */
    @Test
    fun exactAlarmGrantRearmsEverything() = runBlocking {
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 6, minute = 15, days = 127, label = "grant"))
        assertTrue(am.scheduledAlarms.isEmpty())
        send("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
        waitFor("alarm armed") { am.scheduledAlarms.isNotEmpty() }
        assertTrue(EventLog.read(context).contains("reschedule after SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"))
        assertTrue("no false force-stop warning", !AlarmScheduler(context).wasKilled())
    }

    @Test
    fun localeChangeRefreshesNotificationsWithoutRescheduling() {
        val line = "language changed: refreshing notifications"
        val before = EventLog.read(context).split(line).size // EventLog outlives each test: count, don't search
        send(Intent.ACTION_LOCALE_CHANGED)
        waitFor("logged") { EventLog.read(context).split(line).size == before + 1 }
    }

    /** CORE-43: the ring channel is re-created (in the new language) on a locale change, and nothing is re-armed. */
    @Test
    fun localeChangeRecreatesTheRingChannel() = runBlocking {
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        AppDatabase.get(context).alarmDao().upsert(Alarm(hour = 6, minute = 15, days = 127, label = "locale"))
        nm.deleteNotificationChannel(RingService.CHANNEL_ID)
        send(Intent.ACTION_LOCALE_CHANGED)
        waitFor("ring channel back") { nm.getNotificationChannel(RingService.CHANNEL_ID) != null }
        assertTrue("locale change re-arms nothing", am.scheduledAlarms.isEmpty())
    }

    /**
     * CORE-43: alarms gone after an app update or an exact-alarm grant are expected (no force-close banner); the same
     * loss seen on a clock change is a force-stop.
     */
    @Test
    fun onlyAnUnexpectedLossIsFlaggedAsAForceClose() = runBlocking {
        val manager = context.getSystemService(android.app.AlarmManager::class.java)
        val dao = AppDatabase.get(context).alarmDao()
        val alarm = Alarm(id = 7_700L, hour = 6, minute = 15, days = 127, label = "lost")
        dao.upsert(alarm)
        val scheduler = AlarmScheduler(context)
        fun loseAll() {
            am.scheduledAlarms.toList().forEach { manager.cancel(it.operation!!) }
            assertTrue(am.scheduledAlarms.isEmpty())
        }
        for (expected in listOf(Intent.ACTION_MY_PACKAGE_REPLACED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")) {
            scheduler.schedule(alarm)
            loseAll()
            // The whole re-arm, not just its first alarm: the rest landed after the next loseAll() (main run 51047048227).
            val pr = deliver(expected)
            waitFor("$expected handled") { finished(pr) }
            assertTrue("re-armed after $expected", am.scheduledAlarms.isNotEmpty())
            assertTrue("$expected is no force-close", !scheduler.wasKilled())
        }
        loseAll()
        send(Intent.ACTION_TIME_CHANGED)
        waitFor("flagged after TIME_SET") { scheduler.wasKilled() }
        waitFor("re-armed after TIME_SET") { am.scheduledAlarms.isNotEmpty() }
    }

    /** D6: a goAsync receiver must finish well inside Android's 10 s broadcast limit, even with 50 alarms. */
    @Test
    fun rearmingFiftyAlarmsIsFast() = runBlocking {
        val dao = AppDatabase.get(context).alarmDao()
        repeat(50) { dao.upsert(Alarm(hour = it % 24, minute = it, days = if (it % 2 == 0) 127 else 0, label = "a$it")) }
        val t0 = System.nanoTime()
        send(Intent.ACTION_TIME_CHANGED)
        waitFor("100 alarms armed (ring + backup each)") { am.scheduledAlarms.size >= 100 }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("RescheduleReceiver re-armed 50 alarms in $ms ms")
        assertTrue("took $ms ms", ms < 3_000)
    }

    /** A delivery as Android makes it: goAsync hands back a pending result the receiver must finish. */
    private fun deliver(action: String): android.content.BroadcastReceiver.PendingResult {
        val pr = Class.forName("org.robolectric.shadows.ShadowBroadcastPendingResult")
            .getDeclaredMethod("create", Int::class.java, String::class.java, android.os.Bundle::class.java, Boolean::class.java)
            .apply { isAccessible = true }.invoke(null, 0, null, null, false) as android.content.BroadcastReceiver.PendingResult
        val r = RescheduleReceiver()
        android.content.BroadcastReceiver::class.java.getDeclaredMethod("setPendingResult", android.content.BroadcastReceiver.PendingResult::class.java)
            .invoke(r, pr)
        r.onReceive(context, Intent(action))
        return pr
    }

    private fun finished(pr: android.content.BroadcastReceiver.PendingResult) = (
        Class.forName("org.robolectric.shadows.ShadowBroadcastPendingResult").getDeclaredMethod("getFuture").apply { isAccessible = true }
            .invoke(org.robolectric.shadow.api.Shadow.extract<Any>(pr)) as java.util.concurrent.Future<*>
        ).isDone

    /** D6: Android counts a goAsync broadcast as running until it is finished: an unfinished one is an ANR. */
    @Test
    fun aRescheduleFinishesItsBroadcast() {
        val pr = deliver(Intent.ACTION_TIME_CHANGED)
        waitFor("broadcast finished") { finished(pr) }
    }

    @Test
    fun anIgnoredBroadcastIsFinishedToo() {
        val mark = "test start " + java.util.UUID.randomUUID()
        // addNow: add() from the main thread queues the line, and the receiver (off the main thread) writes at once,
        // so its line could land before the mark and substringAfter(mark) missed it (flaky, run on claude/snooze-slot).
        EventLog.addNow(context, mark)
        val pr = deliver("com.example.POKE")
        waitFor("broadcast finished") { finished(pr) }
        assertTrue(EventLog.read(context).substringAfter(mark).contains("ignored unexpected broadcast: com.example.POKE"))
    }
}
