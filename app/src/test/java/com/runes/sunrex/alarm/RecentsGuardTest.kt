package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.runes.sunrex.MainActivity
import com.runes.sunrex.data.AppDatabase
import com.runes.sunrex.ui.RingActivity
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAppTask
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** A3: while a ring is active the main screen's task is hidden from recent apps; it is listed again afterwards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecentsGuardTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        AppDatabase.reset()
        RingState.ringing.value = false
        ShadowMediaPlayer.setMediaInfoProvider { _: DataSource -> ShadowMediaPlayer.MediaInfo(1000, 0) }
    }

    @After fun tearDown() {
        RingState.ringing.value = false
        AppDatabase.reset()
    }

    private fun task(cls: Class<*>, excluded: Boolean = false): ActivityManager.AppTask = ShadowAppTask.newInstance().also { t ->
        val flags = if (excluded) Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS else 0
        Shadow.extract<ShadowAppTask>(t).setTaskInfo(
            ActivityManager.RecentTaskInfo().apply { baseIntent = Intent().setComponent(ComponentName(context, cls)).addFlags(flags) }
        )
    }
    private fun excluded(t: ActivityManager.AppTask) = Shadow.extract<ShadowAppTask>(t).isExcludedFromRecents

    @Test
    fun ringHidesTheMainTaskAndShowsItAfter() {
        val main = task(MainActivity::class.java)
        val ring = task(RingActivity::class.java, excluded = true)
        ring.setExcludeFromRecents(true) // as the manifest's excludeFromRecents leaves it
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(main, ring))
        val c = Robolectric.buildService(
            RingService::class.java,
            Intent(context, RingService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ID, 1L).putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, 60_000L)
        ).create().startCommand(0, 1)
        assertTrue(RingState.ringing.value)
        assertTrue(excluded(main))
        // As Android does: the task now carries the flag.
        main.taskInfo!!.baseIntent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        RingState.dismissing = true
        c.withIntent(Intent(context, RingService::class.java).setAction(RingService.ACTION_STOP)).startCommand(0, 2).destroy()
        RingState.dismissing = false
        assertFalse(excluded(main))
        assertTrue(excluded(ring)) // the ring screen's own task is never put back in recent apps
    }

    @Test
    fun nothingToDoAndNoCrashWithoutTasks() {
        RecentsGuard.hide(context)
        RecentsGuard.show(context)
    }
}
