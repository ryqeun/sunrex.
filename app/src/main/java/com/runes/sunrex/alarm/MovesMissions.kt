package com.runes.sunrex.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Counts real shakes: a hard jolt well above gravity, at most one every [GAP_MS], so tilting or tapping never counts. */
class ShakeCounter {
    private var last = -GAP_MS

    fun feed(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        val jolt = abs(sqrt(x * x + y * y + z * z) - GRAVITY)
        if (jolt < JOLT || atMs - last < GAP_MS) return false
        last = atMs
        return true
    }

    companion object {
        const val GRAVITY = 9.81f
        const val JOLT = 11f // m/s²: a clear shake of the wrist; walking stays under 6
        const val GAP_MS = 220L
    }
}

/** Can this phone feel shaking at all? */
fun canShake(c: Context): Boolean = c.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

/** Memory: which tiles of the board light up. */
object MemoryMission {
    const val SIDE = 3
    const val SHOW_MS = 1_800L
    private val TILES = listOf(3, 4, 5)

    fun deal(level: Int, random: Random = Random.Default): Set<Int> = (0 until SIDE * SIDE).shuffled(random).take(TILES[level.coerceIn(TILES.indices)]).toSet()
}
