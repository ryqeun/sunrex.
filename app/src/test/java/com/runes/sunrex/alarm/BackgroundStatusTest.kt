package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** B6: the "restricted" battery state is detected (banner) and the bucket is in the status line (every ring, Copy log). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundStatusTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun restrictedBucketIsDetected() {
        assertFalse(EventLog.restricted(context))
        shadowOf(context.getSystemService(UsageStatsManager::class.java)).setAppStandbyBucket(context.packageName, UsageStatsManager.STANDBY_BUCKET_RESTRICTED)
        assertTrue(EventLog.restricted(context))
        assertTrue(EventLog.status(context), EventLog.status(context).contains("standby bucket: RESTRICTED"))
    }

    @Test
    fun backgroundRestrictionIsDetected() {
        shadowOf(context.getSystemService(ActivityManager::class.java)).setBackgroundRestricted(true)
        assertTrue(EventLog.restricted(context))
    }
}
