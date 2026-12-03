package com.runes.sunrex.alarm

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * G1: per-day reliability counters for real alarms (positive ids; test, snooze and wake-check rings don't count),
 * last [DAYS] days, device-protected. The one-line score heads Copy log, so testers' logs prove the launch gate.
 */
object RingStats {
    const val DAYS = 30
    const val ON_TIME_MS = 5_000L

    enum class Kind { DUE, ON_TIME, LATE, MISSED, SHOWN, BLOCKED }

    private fun prefs(c: Context) = DeviceStorage.prefs(c, "ring_stats")

    private fun day(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

    @Synchronized
    fun add(c: Context, at: Long, vararg kinds: Kind) {
        try {
            val p = prefs(c)
            val d = day(if (at > 0) at else System.currentTimeMillis())
            val oldest = LocalDate.now().minusDays(DAYS.toLong() - 1)
            if (d.isBefore(oldest)) return
            val key = d.toString()
            val counts = parse(p.getString(key, null))
            kinds.forEach { counts[it.ordinal]++ }
            val e = p.edit().putString(key, counts.joinToString(","))
            p.all.keys.filter { runCatching { LocalDate.parse(it) }.getOrNull()?.isBefore(oldest) ?: true }.forEach { e.remove(it) }
            e.apply()
        } catch (_: Exception) {} // counters must never get in the way of a ring
    }

    /** A real alarm started ringing [lateMs] after its time. */
    fun rang(c: Context, id: Long, at: Long, lateMs: Long) {
        if (id > 0) add(c, at, Kind.DUE, if (lateMs <= ON_TIME_MS) Kind.ON_TIME else Kind.LATE)
    }

    fun missed(c: Context, id: Long, at: Long) {
        if (id > 0) add(c, at, Kind.DUE, Kind.MISSED)
    }

    fun screen(c: Context, id: Long, at: Long, shown: Boolean) {
        if (id > 0) add(c, at, if (shown) Kind.SHOWN else Kind.BLOCKED)
    }

    /** Sums over the kept days. */
    fun totals(c: Context): IntArray = IntArray(Kind.entries.size).also { t ->
        prefs(c).all.values.forEach { v -> parse(v as? String).forEachIndexed { i, n -> t[i] += n } }
    }

    /** "30 days: 29/29 on time, screen 29/29" (+ late / missed / hidden when any). */
    fun summary(c: Context): String {
        val t = totals(c)
        fun n(k: Kind) = t[k.ordinal]
        val extra = listOfNotNull(
            n(Kind.LATE).takeIf { it > 0 }?.let { "$it late" },
            n(Kind.MISSED).takeIf { it > 0 }?.let { "$it missed" }
        ).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" }
        val screens = n(Kind.SHOWN) + n(Kind.BLOCKED)
        return "$DAYS days: ${n(Kind.ON_TIME)}/${n(Kind.DUE)} on time$extra, screen ${n(Kind.SHOWN)}/$screens"
    }

    private fun parse(s: String?): IntArray {
        val a = IntArray(Kind.entries.size)
        s?.split(",")?.forEachIndexed { i, v -> if (i < a.size) a[i] = v.toIntOrNull() ?: 0 }
        return a
    }
}
