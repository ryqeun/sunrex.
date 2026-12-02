package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundPlanTest {
    private val beeps = "builtin:beeps"

    @Test fun phoneRingtoneFallsBackToBuiltIn() =
        assertEquals(listOf("content://media/internal/audio/media/7", beeps), Sounds.plan("content://media/internal/audio/media/7", true))

    @Test fun phoneRingtoneSkippedWhileLocked() = // media storage isn't available before the first unlock
        assertEquals(listOf(beeps), Sounds.plan("content://media/internal/audio/media/7", false))

    @Test fun builtInSoundsWorkWhileLocked() =
        assertEquals(listOf("builtin:siren", beeps), Sounds.plan("builtin:siren", false))

    @Test fun blankOrNullMeansBeeps() {
        assertEquals(listOf(beeps), Sounds.plan(null, true))
        assertEquals(listOf(beeps), Sounds.plan("", true))
        assertEquals(listOf(beeps), Sounds.plan(beeps, false))
    }
}
