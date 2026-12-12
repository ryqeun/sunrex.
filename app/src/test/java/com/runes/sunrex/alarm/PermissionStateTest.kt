package com.runes.sunrex.alarm

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.alarm.PermissionState.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSettings

/** PERMS-3: each reader reports the phone's real state; nothing is cached. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionStateTest {
    private val c: Context = ApplicationProvider.getApplicationContext()

    private fun read(item: Item, brand: String = "google") = PermissionState.realReaders { brand }.getValue(item)(c)

    @After
    fun reset() {
        PermissionState.readers = PermissionState.realReaders()
    }

    @Test
    fun notificationsFollowPermissionAndSwitch() {
        shadowOf(c as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(Status.MISSING, read(Item.NOTIFICATIONS))
        shadowOf(c as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(Status.ALLOWED, read(Item.NOTIFICATIONS))
        shadowOf(c.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        assertEquals(Status.MISSING, read(Item.NOTIFICATIONS))
    }

    @Test
    fun dndTotalSilenceOrAlarmsOffIsMissing() { // L6
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        assertEquals(Status.ALLOWED, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        assertEquals(Status.MISSING, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        assertEquals(Status.ALLOWED, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        nm.notificationPolicy = NotificationManager.Policy(NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS, 0, 0)
        assertEquals(Status.ALLOWED, read(Item.DND))
        nm.notificationPolicy = NotificationManager.Policy(NotificationManager.Policy.PRIORITY_CATEGORY_CALLS, 0, 0)
        assertEquals(Status.MISSING, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Test
    fun armingUnderTotalSilenceIsLoggedEachTime() { // L6
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        val s = AlarmScheduler(c)
        s.schedule(com.runes.sunrex.data.Alarm(id = 41, hour = 7, minute = 0))
        s.schedule(com.runes.sunrex.data.Alarm(id = 42, hour = 8, minute = 0))
        val log = EventLog.read(c)
        assertTrue(log, log.contains("WARNING: #41 armed while Do Not Disturb blocks alarms"))
        assertTrue(log, log.contains("WARNING: #42 armed while Do Not Disturb blocks alarms"))
        assertTrue(log, log.contains("permissions (arming #41): missing: ") && log.contains("Do Not Disturb lets alarms through"))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        s.schedule(com.runes.sunrex.data.Alarm(id = 43, hour = 9, minute = 0))
        assertTrue(!EventLog.read(c).contains("#43 armed while Do Not Disturb"))
    }

    @Test
    fun overlay() {
        ShadowSettings.setCanDrawOverlays(false)
        assertEquals(Status.MISSING, read(Item.OVERLAY))
        ShadowSettings.setCanDrawOverlays(true)
        assertEquals(Status.ALLOWED, read(Item.OVERLAY))
    }

    @Test
    fun battery() {
        val pm = shadowOf(c.getSystemService(PowerManager::class.java))
        pm.setIgnoringBatteryOptimizations(c.packageName, false)
        assertEquals(Status.MISSING, read(Item.BATTERY))
        pm.setIgnoringBatteryOptimizations(c.packageName, true)
        assertEquals(Status.ALLOWED, read(Item.BATTERY))
    }

    @Test
    fun exactAlarms() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertEquals(Status.MISSING, read(Item.EXACT))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertEquals(Status.ALLOWED, read(Item.EXACT))
    }

    @Test
    @Config(sdk = [30])
    fun exactAndFullScreenNotNeededOnOldAndroid() {
        assertEquals(Status.NOT_NEEDED, read(Item.EXACT))
        assertEquals(Status.NOT_NEEDED, read(Item.FULL_SCREEN))
    }

    @Test
    fun fullScreenIsReadOnAndroid14() {
        // Robolectric has no switch for it: only check it is read (not "not needed") and never throws.
        assertTrue(PermissionState.read(c)[Item.FULL_SCREEN] != Status.NOT_NEEDED)
    }

    @Test
    fun backgroundRestricted() {
        val am = shadowOf(c.getSystemService(ActivityManager::class.java))
        am.setBackgroundRestricted(true)
        assertEquals(Status.MISSING, read(Item.BACKGROUND))
        am.setBackgroundRestricted(false)
        assertEquals(Status.ALLOWED, read(Item.BACKGROUND))
    }

    @Test
    fun makerSwitchesOnlyOnReadableBrands() {
        assertEquals(Status.NOT_NEEDED, read(Item.MAKER_LOCK, "samsung"))
        assertEquals(Status.NOT_NEEDED, read(Item.MAKER_POPUPS, "google"))
        // Vivo without its permission provider (here): can't tell, so not counted as missing.
        assertEquals(Status.UNKNOWN, read(Item.MAKER_LOCK, "vivo"))
        // Xiaomi's switches are read through app ops, which answer here too: read, not "not needed".
        assertTrue(read(Item.MAKER_POPUPS, "xiaomi") != Status.NOT_NEEDED)
    }

    @Test
    fun brandGuideIsTheUsersWord() {
        assertEquals(Status.NOT_NEEDED, read(Item.BRAND_GUIDE, "google"))
        assertEquals(Status.MISSING, read(Item.BRAND_GUIDE, "vivo"))
        PermissionState.markBrandGuideDone(c)
        assertEquals(Status.ALLOWED, read(Item.BRAND_GUIDE, "vivo"))
    }

    /** A3: the recent-apps lock is asked on brands that force-stop on a swipe; asked again after a force-stop. */
    @Test
    fun recentsLockIsAskedAgainAfterAForceStop() {
        assertEquals(Status.NOT_NEEDED, read(Item.RECENTS_LOCK, "google"))
        assertEquals(Status.NOT_NEEDED, read(Item.RECENTS_LOCK, "samsung"))
        assertEquals(Status.MISSING, read(Item.RECENTS_LOCK, "vivo"))
        val t = System.currentTimeMillis()
        PermissionState.confirmRecentsLock(c, t)
        assertEquals(Status.ALLOWED, read(Item.RECENTS_LOCK, "vivo"))
        assertEquals(Status.ALLOWED, read(Item.RECENTS_LOCK, "xiaomi"))
        DeviceStorage.prefs(c, "scheduler").edit().putLong("killed_at", t + 1).commit() // a force-stop seen later
        assertEquals(Status.MISSING, read(Item.RECENTS_LOCK, "vivo"))
        PermissionState.confirmRecentsLock(c, t + 2)
        assertEquals(Status.ALLOWED, read(Item.RECENTS_LOCK, "vivo"))
    }

    @Test
    fun screenCheckAndForceStop() {
        assertEquals(Status.ALLOWED, read(Item.SCREEN))
        DeviceStorage.prefs(c, "screen_check").edit().putBoolean("blocked", true).commit()
        assertEquals(Status.MISSING, read(Item.SCREEN))
        assertEquals(Status.ALLOWED, read(Item.NOT_KILLED))
        DeviceStorage.prefs(c, "scheduler").edit().putBoolean("killed", true).commit()
        assertEquals(Status.MISSING, read(Item.NOT_KILLED))
        AlarmScheduler(c).clearKilled()
        assertEquals(Status.ALLOWED, read(Item.NOT_KILLED))
    }

    @Test
    fun aThrowingReaderIsUnknownNotACrash() {
        PermissionState.readers = PermissionState.realReaders() + (Item.OVERLAY to { _: Context -> error("boom") })
        assertEquals(Status.UNKNOWN, PermissionState.read(c)[Item.OVERLAY])
    }

    @Test
    fun oneLogLinePerItemAndSummary() {
        PermissionState.readers = Item.entries.associateWith { { _: Context -> Status.ALLOWED } }
        val s = PermissionState.read(c)
        assertEquals(Item.entries.size, s.lines().size)
        assertEquals("notifications: allowed", s.lines().first())
        assertEquals("all allowed", s.summary())
        PermissionState.readers = PermissionState.readers + (Item.OVERLAY to { _: Context -> Status.MISSING })
        assertEquals("missing: display over other apps", PermissionState.read(c).summary())
    }

    @Test
    fun logsOnlyWhenStateChanges() {
        PermissionState.readers = Item.entries.associateWith { { _: Context -> Status.ALLOWED } }
        PermissionState.logIfChanged(c, "test")
        PermissionState.logIfChanged(c, "test")
        PermissionState.readers = PermissionState.readers + (Item.BATTERY to { _: Context -> Status.MISSING })
        PermissionState.logIfChanged(c, "test")
        var lines = emptyList<String>()
        repeat(50) {
            // EventLog writes on its own thread when called from the main thread
            lines = EventLog.read(c).lines().filter { it.contains("permissions (test)") }
            if (lines.size >= 2) return@repeat
            Thread.sleep(20)
        }
        assertEquals(listOf("all allowed", "missing: battery optimisation off"), lines.map { it.substringAfter("permissions (test): ") })
    }

    @Test
    fun copiedLogHasOneLinePerItem() {
        assertEquals(Item.entries.size, EventLog.read(c).lines().count { it.startsWith("Allowed? ") })
    }

    @Test
    @Config(sdk = [28])
    fun dndPriorityWithoutAlarmsIsMissingFromAndroid9() { // L6: the first release that reads the policy
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        nm.notificationPolicy = NotificationManager.Policy(NotificationManager.Policy.PRIORITY_CATEGORY_CALLS, 0, 0)
        assertEquals(Status.MISSING, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Test
    @Config(sdk = [27])
    fun dndPriorityAlwaysLetsAlarmsThroughBeforeAndroid9() {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertEquals(Status.ALLOWED, read(Item.DND))
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Test
    @Config(sdk = [31])
    fun exactAlarmsAreReadFromAndroid12() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertEquals(Status.MISSING, read(Item.EXACT))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    /** A force-stop seen at the very same moment as the confirmation still asks again (the lock didn't hold). */
    @Test
    fun recentsLockConfirmedAtTheForceStopMomentIsAskedAgain() {
        val t = System.currentTimeMillis()
        PermissionState.confirmRecentsLock(c, t)
        DeviceStorage.prefs(c, "scheduler").edit().putLong("killed_at", t).commit()
        assertEquals(Status.MISSING, read(Item.RECENTS_LOCK, "vivo"))
    }

    @Test
    fun recentsLockNeverConfirmedIsMissingWhateverTheKillTime() {
        DeviceStorage.prefs(c, "scheduler").edit().putLong("killed_at", -1).commit()
        assertEquals(false, PermissionState.recentsLocked(c))
    }

    @Test
    fun defaultReadersUseThePhonesMaker() {
        org.robolectric.shadows.ShadowBuild.setManufacturer("VIVO")
        assertEquals(Item.entries.toSet(), PermissionState.readers.keys)
        assertEquals(Status.MISSING, PermissionState.realReaders().getValue(Item.RECENTS_LOCK)(c))
        assertEquals(Status.MISSING, PermissionState.realReaders().getValue(Item.BRAND_GUIDE)(c))
    }

    @Test
    fun brandLists() {
        assertTrue(PermissionState.GUIDED_BRANDS.containsAll(listOf("vivo", "xiaomi", "samsung", "oppo", "honor")))
        assertTrue("samsung" !in PermissionState.RECENTS_LOCK_BRANDS)
        assertEquals(PermissionState.GUIDED_BRANDS - "samsung", PermissionState.RECENTS_LOCK_BRANDS)
    }

    @Test
    fun onlyReadOnlyItemsHaveNoSetupPage() {
        assertEquals(
            listOf(Item.BACKGROUND, Item.SCREEN, Item.NOT_KILLED, Item.DND),
            Item.entries.filter { !it.step }
        )
        PermissionState.readers = Item.entries.associateWith { { _: Context -> Status.ALLOWED } }
        assertEquals(Item.entries.toSet(), PermissionState.read(c).status.keys)
    }
}
