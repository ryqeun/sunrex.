package com.runes.sunrex.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A10: every maker shortcut opens its page when the phone has it, and App info when it has none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionsShortcutTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val pm = shadowOf(app.packageManager)

    @Before fun likeARealPhone() {
        shadowOf(app).checkActivities(true) // a page that isn't there throws, as on a phone
        val info = ComponentName("com.android.settings", "AppInfo")
        pm.addActivityIfNotPresent(info)
        val filter = IntentFilter(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        filter.addCategory("android.intent.category.DEFAULT")
        filter.addDataScheme("package")
        pm.addIntentFilterForActivity(info, filter)
    }

    @Test
    fun everyMakerPageOpensWhenThePhoneHasIt() = Permissions.AUTOSTART.forEach { (pkg, cls) ->
        val page = ComponentName(pkg, cls)
        pm.addActivityIfNotPresent(page)
        Permissions.openAutostartSetting(app)
        assertEquals(page, shadowOf(app).nextStartedActivity.component)
        pm.removeActivity(page)
    }

    @Test
    fun samsungOpensNeverSleepingApps() {
        val page = ComponentName("com.samsung.android.lool", "CheckableList")
        pm.addActivityIfNotPresent(page)
        pm.addIntentFilterForActivity(page, IntentFilter(Permissions.neverSleeping().action).apply { addCategory("android.intent.category.DEFAULT") })
        Permissions.openAutostartSetting(app)
        val opened = shadowOf(app).nextStartedActivity
        assertEquals("com.samsung.android.lool", opened.`package`)
        assertEquals(2, opened.getIntExtra("activity_type", -1))
    }

    @Test
    fun noKnownPageFallsBackToAppInfo() {
        Permissions.openAutostartSetting(app)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
        Permissions.openAppPermissions(app)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }
}
