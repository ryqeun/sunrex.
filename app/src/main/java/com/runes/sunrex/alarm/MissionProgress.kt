package com.runes.sunrex.alarm

import android.content.Context

/**
 * Sums already solved for the ring that is going on, kept on disk so they survive the app being killed
 * mid-mission (saved UI state alone can't: the ring screen may come back as a brand-new screen).
 */
object MissionProgress {
    private fun prefs(c: Context) = DeviceStorage.prefs(c, "mission") // readable before first unlock

    /** One ring = one alarm id at one due time. */
    fun key(id: Long, dueAt: Long) = "$id:$dueAt"

    fun load(c: Context, key: String): Int = prefs(c).takeIf { it.getString("key", null) == key }?.getInt("solved", 0) ?: 0

    /** What [key] gives in a fresh process before its ring service is back: no ring at all. */
    private val NO_RING = key(0, 0)

    /**
     * After the app is killed mid-ring, Android can bring the ring screen back seconds before the ring itself (weekly
     * e2e 50701399028). That screen belongs to no ring yet, and saving its zero wiped the sums already solved.
     */
    fun save(c: Context, key: String, solved: Int) {
        if (key != NO_RING) prefs(c).edit().putString("key", key).putInt("solved", solved).apply()
    }
}
