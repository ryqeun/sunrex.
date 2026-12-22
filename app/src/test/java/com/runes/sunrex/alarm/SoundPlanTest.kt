package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

class SoundPlanTest {
    private val beeps = "builtin:beeps"

    @Test fun phoneRingtoneFallsBackToBuiltIn() =
        assertEquals(listOf("content://media/internal/audio/media/7", beeps), Sounds.plan("content://media/internal/audio/media/7", true))

    @Test fun phoneRingtoneSkippedWhileLocked() = // media storage isn't available before the first unlock
        assertEquals(listOf(beeps), Sounds.plan("content://media/internal/audio/media/7", false))

    @Test fun builtInSoundsWorkWhileLocked() = assertEquals(listOf("builtin:siren", beeps), Sounds.plan("builtin:siren", false))

    @Test fun blankOrNullMeansBeeps() {
        assertEquals(listOf(beeps), Sounds.plan(null, true))
        assertEquals(listOf(beeps), Sounds.plan("", true))
        assertEquals(listOf(beeps), Sounds.plan(beeps, false))
    }
}

/** D1-3: every built-in sound is a real, distinct, readable file with a name: a missing one would ring silent. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk = [34])
class BuiltInSoundsTest {
    private val c: android.content.Context = androidx.test.core.app.ApplicationProvider.getApplicationContext()

    @Test fun threeDistinctReadableSoundsWithNames() {
        assertEquals(listOf("builtin:beeps", "builtin:siren", "builtin:chimes"), Sounds.BUILT_IN.map { it.id })
        assertEquals(3, Sounds.BUILT_IN.map { it.res }.toSet().size)
        assertEquals(3, Sounds.BUILT_IN.map { c.getString(it.nameRes) }.filter { it.isNotBlank() }.toSet().size)
        Sounds.BUILT_IN.forEach { s ->
            val bytes = c.resources.openRawResource(s.res).use { it.readBytes().size }
            org.junit.Assert.assertTrue("${s.id}: $bytes bytes", bytes > 1_000)
        }
        assertEquals(Sounds.BUILT_IN.first(), Sounds.DEFAULT)
    }
}
