package com.runes.sunrex.alarm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissionProgressTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun progressBelongsToOneRingOnly() {
        val ring = MissionProgress.key(3, 1_000)
        assertEquals(0, MissionProgress.load(context, ring))
        MissionProgress.save(context, ring, 2)
        assertEquals(2, MissionProgress.load(context, ring))
        assertEquals("another ring starts from zero", 0, MissionProgress.load(context, MissionProgress.key(3, 2_000)))
    }
}
