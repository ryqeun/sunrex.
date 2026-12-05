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
    private val log = LogSince(c) // only this test's lines (EventLog is process-wide)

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
            lines = log.lines().filter { it.contains("permissions (test)") }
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
    fun onlyFixableItemsGetASetupPage() { // D1-3: the setup flow can't fix restricted mode, a missed screen or a force-stop
        assertEquals(setOf(Item.BACKGROUND, Item.SCREEN, Item.NOT_KILLED), Item.entries.filter { !it.step }.toSet())
    }

    @Test
    fun readUsesTheRealReadersAndCoversEveryItem() { // D1-3
        ShadowSettings.setCanDrawOverlays(true)
        val s = PermissionState.read(c)
        assertEquals(Item.entries.toSet(), s.status.keys)
        assertEquals(Status.ALLOWED, s[Item.OVERLAY])
        ShadowSettings.setCanDrawOverlays(false)
        assertEquals(Status.MISSING, PermissionState.read(c)[Item.OVERLAY])
    }

    @Test
    fun everyBrandWithReadableSwitchesHasGuideSteps() { // D1-3: a readable brand without steps would hide its fix
        assertTrue(PermissionState.GUIDED_BRANDS.containsAll(OemPermissions.READABLE_BRANDS))
        PermissionState.GUIDED_BRANDS.forEach { assertEquals(it, Status.MISSING, read(Item.BRAND_GUIDE, it)) }
    }
}
