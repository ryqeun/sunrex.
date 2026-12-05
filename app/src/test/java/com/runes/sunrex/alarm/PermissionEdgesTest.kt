package com.runes.sunrex.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.alarm.PermissionState.Item
import com.runes.sunrex.alarm.PermissionState.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowBuild

/**
 * D1-3 (CORE-43): each reader on the first Android version where its check exists (a check that started one version
 * late would call a missing permission fine there), and [PermissionState.read] using the readers it is given.
 */
@RunWith(RobolectricTestRunner::class)
class PermissionEdgesTest {
    private val c: Context = ApplicationProvider.getApplicationContext()

    private fun read(item: Item) = PermissionState.realReaders { "google" }.getValue(item)(c)

    @After fun reset() {
        PermissionState.readers = PermissionState.realReaders()
        ShadowAlarmManager.reset()
    }

    @Test
    @Config(sdk = [33])
    fun notificationPermissionIsReadFromAndroid13() {
        shadowOf(c as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(Status.MISSING, read(Item.NOTIFICATIONS))
    }

    @Test
    @Config(sdk = [31])
    fun exactAlarmGrantIsReadFromAndroid12() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertEquals(Status.MISSING, read(Item.EXACT))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertEquals(Status.ALLOWED, read(Item.EXACT))
        assertEquals(true, c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
    }

    @Test
    @Config(sdk = [28])
    fun backgroundRestrictionIsReadFromAndroid9() {
        assertEquals(Status.ALLOWED, read(Item.BACKGROUND))
    }

    @Test
    @Config(sdk = [34])
    fun defaultBrandIsThePhonesMaker() {
        ShadowBuild.setManufacturer("Vivo")
        assertEquals("guide not done yet on a Vivo", Status.MISSING, PermissionState.realReaders().getValue(Item.BRAND_GUIDE)(c))
        ShadowBuild.setManufacturer("Google")
        assertEquals(Status.NOT_NEEDED, PermissionState.realReaders().getValue(Item.BRAND_GUIDE)(c))
    }

    @Test
    @Config(sdk = [34])
    fun readUsesTheReadersItIsGiven() {
        PermissionState.readers = Item.entries.associateWith { { _: Context -> Status.ALLOWED } }
        assertEquals(Item.entries.associateWith { Status.ALLOWED }, PermissionState.read(c).status)
    }
}
