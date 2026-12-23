package com.runes.sunrex.alarm

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioAttributes
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** L3: the alarm receiver, each path and what it leaves behind (service start, fallback alert, wake check). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmReceiverTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app get() = shadowOf(context as android.app.Application)
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val prefs get() = DeviceStorage.prefs(context, AlarmScheduler.PREFS)
    private val trace = mutableListOf<Pair<RingTrace.Kind, Long>>()
    private var now = 1_800_000_000_000L

    private val mark = "test start " + java.util.UUID.randomUUID()

    @Before fun setUp() {
        prefs.edit().clear().commit()
        WallClock.source = { now }
        RingTrace.listener = { k, id, _, _ -> trace += k to id }
        while (app.nextStartedService != null) Unit
        EventLog.addNow(context, mark)
    }

    @After fun tearDown() {
        WallClock.source = System::currentTimeMillis
        RingTrace.listener = null
    }

    /** Lines logged since this test began (the log outlives a test; its tail is 300 lines). */
    private fun count(text: String) = EventLog.read(context).substringAfter(mark, "").split(text).size - 1

    private fun ring(action: String, id: Long, at: Long, label: String = "work") = Intent(action).putExtra(AlarmScheduler.EXTRA_ID, id)
        .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, at).putExtra(AlarmScheduler.EXTRA_LABEL, label).putExtra(AlarmScheduler.EXTRA_SOUND, "snd")

    private fun handle(c: Context, i: Intent) = AlarmReceiver().handle(c, i)

    @Test
    fun ringStartsTheServiceWithEveryExtraAndLogsHowLate() {
        val at = now - 4_000
        handle(context, ring(AlarmReceiver.ACTION_RING, 31, at))
        val s = app.nextStartedService
        assertEquals(RingService::class.java.name, s.component?.className)
        assertEquals(31L, s.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(at, s.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 0))
        assertEquals("snd", s.getStringExtra(AlarmScheduler.EXTRA_SOUND))
        assertEquals(1, count("RING fired #31, 4s after its time (already ringing: false)"))
    }

    @Test
    fun backupAndCatchUpRingOnlyIfTheRingNeverStarted() {
        val at = now
        handle(context, ring(AlarmReceiver.ACTION_BACKUP, 32, at))
        assertEquals(32L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        handle(context, ring(AlarmReceiver.ACTION_CATCH_UP, 33, at))
        assertEquals(33L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))

        RingLog.markStarted(context, 32, at)
        RingLog.markStarted(context, 33, at)
        handle(context, ring(AlarmReceiver.ACTION_BACKUP, 32, at))
        handle(context, ring(AlarmReceiver.ACTION_CATCH_UP, 33, at))
        assertNull(app.nextStartedService)
        assertEquals(1, count("BACKUP fired #32, 0s after its time (already ringing: true)"))

        // RING and RESUME ring whatever the log says (a resume is exactly a ring that started and died)
        handle(context, ring(AlarmReceiver.ACTION_RESUME, 32, at))
        assertEquals(32L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        handle(context, ring(AlarmReceiver.ACTION_RING, 33, at))
        assertEquals(33L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
    }

    @Test
    fun anUnreadableRingLogCountsAsNotStarted() {
        RingLog.markStarted(context, 34, now) // started, but the log can't be read: the backup rings anyway
        val dp = DeviceStorage.context(context)
        val broken = object : ContextWrapper(context) {
            override fun createDeviceProtectedStorageContext(): Context = object : ContextWrapper(dp) {
                override fun getSharedPreferences(name: String, mode: Int) =
                    if (name == "ring_log") throw IllegalStateException("unreadable") else super.getSharedPreferences(name, mode)
            }
        }
        handle(broken, ring(AlarmReceiver.ACTION_BACKUP, 34, now))
        assertEquals(34L, app.nextStartedService.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        assertEquals(1, count("BACKUP fired #34, 0s after its time (already ringing: false)"))
    }

    @Test
    fun aBlockedServiceStartPostsAnInsistentAlarmNotification() {
        val blocked = object : ContextWrapper(context) {
            override fun startForegroundService(service: Intent) = throw IllegalStateException("not allowed")
        }
        handle(blocked, ring(AlarmReceiver.ACTION_RING, 35, now, label = ""))
        assertEquals(1, count("service start BLOCKED: java.lang.IllegalStateException: not allowed -> fallback notification"))
        val n = shadowOf(nm).getNotification(AlarmReceiver.FALLBACK_ID)
        assertNotNull(n)
        assertEquals(AlarmReceiver.FALLBACK_CHANNEL, n.channelId)
        assertTrue(n.flags and Notification.FLAG_INSISTENT != 0)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(n.fullScreenIntent)
        assertEquals(context.getString(com.runes.sunrex.R.string.wake_up), n.extras.getString(Notification.EXTRA_TITLE))
        val open = shadowOf(n.fullScreenIntent).savedIntent
        assertEquals(35L, open.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
        val ch = nm.getNotificationChannel(AlarmReceiver.FALLBACK_CHANNEL)
        assertEquals(AudioAttributes.USAGE_ALARM, ch.audioAttributes.usage)
        assertNotNull(ch.sound)
        assertTrue(ch.shouldVibrate())
        assertArrayEquals(RingService.VIBRATION_PATTERN, ch.vibrationPattern)
        assertTrue(ch.canBypassDnd())

        handle(blocked, ring(AlarmReceiver.ACTION_RING, 36, now, label = "gym"))
        assertEquals("gym", shadowOf(nm).getNotification(AlarmReceiver.FALLBACK_ID).extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun wakeCheckFiresOnceArmsTheReRingAndShowsStillUp() {
        AlarmScheduler(context).scheduleWakeCheck()
        assertTrue(prefs.getLong("wake_check_at", 0) > 0)
        val before = count("wake check shown")
        handle(context, Intent(AlarmReceiver.ACTION_WAKE_CHECK))
        assertEquals(0L, prefs.getLong("wake_check_at", 0)) // fired: not re-armed after a restart
        assertEquals(now + AlarmScheduler.WAKE_CONFIRM_MS, prefs.getLong("at_${AlarmScheduler.WAKE_ID}", 0))
        assertEquals(before + 1, count("wake check shown"))
        assertEquals(listOf(RingTrace.Kind.WAKE_CHECK_SHOWN to AlarmScheduler.WAKE_ID), trace)
        val n = shadowOf(nm).getNotification(AlarmReceiver.WAKE_ID_NOTIFICATION)
        assertNotNull(n)
        assertEquals(AlarmReceiver.WAKE_CHANNEL, n.channelId)
        assertEquals(AlarmScheduler.WAKE_CONFIRM_MS, n.timeoutAfter)
        assertNotNull(n.fullScreenIntent)
        assertTrue(shadowOf(n.fullScreenIntent).savedIntent.getBooleanExtra(com.runes.sunrex.ui.RingActivity.EXTRA_CHECK, false))
        val ch = nm.getNotificationChannel(AlarmReceiver.WAKE_CHANNEL)
        assertEquals(AudioAttributes.USAGE_ALARM, ch.audioAttributes.usage)
        assertNotNull(ch.sound)
    }

    @Test
    fun aDeliveredBroadcastStartsTheRingFromItsOwnThread() {
        context.sendBroadcast(ring(AlarmReceiver.ACTION_RING, 37, now).setClass(context, AlarmReceiver::class.java))
        val deadline = System.currentTimeMillis() + 5_000
        var started: Intent? = null
        while (started == null && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            started = app.nextStartedService
            if (started == null) Thread.sleep(20)
        }
        assertEquals(37L, started?.getLongExtra(AlarmScheduler.EXTRA_ID, 0))
    }

    @Test
    fun anErrorInTheReceiverIsLoggedNotThrown() {
        val bad = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = context
            override fun startForegroundService(service: Intent) = throw IllegalStateException("x")
            override fun getSystemService(name: String): Any? = if (name ==
                Context.NOTIFICATION_SERVICE
            ) {
                throw IllegalStateException("no nm")
            } else {
                super.getSystemService(name)
            }
        }
        val before = count("alarm receiver error: java.lang.IllegalStateException: no nm")
        try {
            AlarmReceiver().onReceive(bad, ring(AlarmReceiver.ACTION_RING, 38, now))
        } catch (_: NullPointerException) {} // no broadcast to hold open outside a real delivery
        val deadline = System.currentTimeMillis() + 5_000
        while (count("no nm") == before && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(before + 1, count("alarm receiver error: java.lang.IllegalStateException: no nm"))
    }
}
