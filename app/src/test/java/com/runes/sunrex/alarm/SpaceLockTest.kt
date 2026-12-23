package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.core.app.NotificationCompat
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
import org.robolectric.shadows.ShadowActivityManager

/** CORE-27: a locked private space (Android stopped the profile) is not a force-close: no banner, missed notice stays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpaceLockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val am get() = shadowOf(context.getSystemService(ActivityManager::class.java))

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun clean() {
        EventLog.addNow(context, mark)
        AppDatabase.reset()
        context.deleteDatabase("sunrex.db")
        DeviceStorage.prefs(context, "scheduler").edit().clear().commit()
    }

    @After fun close() = AppDatabase.reset()

    @Test
    fun reasons() {
        assertTrue(SpaceLock.isSpaceLock(listOf(ApplicationExitInfo.REASON_USER_STOPPED), profile = false))
        assertTrue(SpaceLock.isSpaceLock(listOf(ApplicationExitInfo.REASON_OTHER, ApplicationExitInfo.REASON_USER_STOPPED), false))
        assertFalse(SpaceLock.isSpaceLock(listOf(ApplicationExitInfo.REASON_USER_REQUESTED), profile = false))
        assertFalse(SpaceLock.isSpaceLock(listOf(ApplicationExitInfo.REASON_USER_REQUESTED), profile = true))
        assertFalse(SpaceLock.isSpaceLock(listOf(ApplicationExitInfo.REASON_SIGNALED), profile = true))
        assertTrue("profile stopped while Sunrex wasn't running", SpaceLock.isSpaceLock(emptyList(), profile = true))
        assertFalse("main user, no record: still a force-close", SpaceLock.isSpaceLock(emptyList(), profile = false))
    }

    /** Arms one alarm that was due 10 min ago, then erases it the way Android does (force-stop or user stop). */
    private fun armThenErase(reason: Int?): AlarmScheduler = runBlocking {
        val alarm = Alarm(hour = 7, minute = 0, days = 127, label = "Work")
        val id = AppDatabase.get(context).alarmDao().upsert(alarm)
        val scheduler = AlarmScheduler(context)
        scheduler.schedule(alarm.copy(id = id))
        DeviceStorage.prefs(context, "scheduler").edit().putLong("at_$id", System.currentTimeMillis() - 10 * 60_000).commit()
        PendingIntent.getBroadcast(
            context,
            (id * 2).toInt(),
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )!!.cancel()
        Thread.sleep(5) // exit recorded after arming
        reason?.let {
            am.addApplicationExitInfo(
                ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(context.packageName)
                    .setReason(it).setTimestamp(System.currentTimeMillis()).build()
            )
        }
        scheduler.rescheduleAll()
        scheduler
    }

    private fun missedTexts() = shadowOf(nm).allNotifications.map { it.extras.getString(NotificationCompat.EXTRA_TEXT).orEmpty() }

    /** [text] logged since this test began (the log outlives a test). */
    private fun logHas(text: String) = (1..100).any { since().contains(text) || false.also { Thread.sleep(20) } }
    private fun since(): String {
        val log = EventLog.read(context)
        return log.substringAfter(mark, "(test start marker scrolled out of the log; tail:)\n" + log.lines().takeLast(60).joinToString("\n"))
    }

    @Test
    fun lockedSpaceIsNotAForceClose() {
        val scheduler = armThenErase(ApplicationExitInfo.REASON_USER_STOPPED)
        assertFalse("no force-closed banner", scheduler.wasKilled())
        assertTrue(since(), logHas("exit: space locked"))
        val texts = missedTexts()
        assertEquals(texts.toString(), 1, texts.size) // the missed-alarm notice stays
        assertFalse(texts[0], texts[0].contains("force-closed"))
    }

    @Test
    fun forceStopStillRaisesTheBanner() {
        val scheduler = armThenErase(ApplicationExitInfo.REASON_USER_REQUESTED)
        assertTrue(scheduler.wasKilled())
        assertTrue(missedTexts().single().contains("force-closed"))
        assertFalse(since().contains("exit: space locked"))
    }

    @Test
    fun profileWithNoExitRecordIsALockedSpace() {
        shadowOf(context.getSystemService(UserManager::class.java)).setManagedProfile(true)
        val scheduler = armThenErase(null)
        assertFalse(scheduler.wasKilled())
        assertTrue(since(), logHas("exit: space locked"))
        assertEquals(1, missedTexts().size)
    }

    @Test
    fun mainUserWithNoExitRecordIsStillAForceClose() {
        assertTrue(armThenErase(null).wasKilled())
    }
}
