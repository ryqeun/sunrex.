package com.runes.sunrex.alarm

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager

/**
 * S1: did the ring screen really appear? Some phones (Vivo, Xiaomi, Oppo) silently drop it while the sound plays.
 * Every ring (test or real) is judged [TIMEOUT_MS] after it starts; a miss raises the "phone hid the alarm screen"
 * banner until a later ring shows the screen. Kept in device-protected storage (rings before first unlock count).
 */
object ScreenCheck {
    const val TIMEOUT_MS = 15_000L

    private fun prefs(c: Context) = DeviceStorage.prefs(c, "screen_check")

    /** Serial of the ring whose screen was seen with the display on (set by the ring screen). */
    @Volatile var shownFor = -1

    @Volatile var shownAfterMs = 0L

    /** The ring [serial] had its screen up before it was judged: what a test alarm reports. */
    fun shownInTime(serial: Int) = shownFor == serial && shownAfterMs < TIMEOUT_MS

    /** "+1234ms": time since the current ring started, for the route log lines. */
    fun sinceRing() = "+${System.currentTimeMillis() - RingState.ringStartedAt}ms"

    /** Android 14+ "turn screen on" app op (only possible with TURN_SCREEN_ON in the manifest). */
    fun turnScreenOnAllowed(c: Context) = try {
        c.getSystemService(android.app.AppOpsManager::class.java)
            .unsafeCheckOpNoThrow("android:turn_screen_on", android.os.Process.myUid(), c.packageName) == android.app.AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }

    /** "screen off, locked" right now. */
    fun state(c: Context): String {
        val on = c.getSystemService(PowerManager::class.java).isInteractive
        val locked = c.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        return "screen ${if (on) "on" else "off"}, ${if (locked) "locked" else "unlocked"}"
    }

    /** The ring screen is resumed or focused: counts only with the display on (a screen behind a dark display isn't seen). */
    fun seen(c: Context, serial: Int, startedAt: Long) {
        if (shownFor == serial || !c.getSystemService(PowerManager::class.java).isInteractive) return
        shownFor = serial
        shownAfterMs = System.currentTimeMillis() - startedAt
    }

    /**
     * Called by the ring service [TIMEOUT_MS] after a ring started. [before]: screen state when it started.
     * [at]: the alarm time for the G1 counters, 0 for a restarted ring (already counted).
     */
    fun judge(c: Context, serial: Int, before: String, id: Long, at: Long) {
        val what = if (id == AlarmScheduler.TEST_ID) "test alarm" else "alarm"
        val result = if (shownFor == serial) {
            "OK: ring screen shown ${shownAfterMs}ms after the $what started ($before)"
        } else {
            "ring screen blocked by phone: not shown ${TIMEOUT_MS / 1000}s after the $what started ($before; now ${state(c)})"
        }
        EventLog.add(c, "screen check: $result")
        prefs(c).edit().putString("last", "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())}: $result")
            .putBoolean("blocked", shownFor != serial).apply()
        if (at > 0) RingStats.screen(c, id, at, shownFor == serial)
    }

    /** True if the last judged ring had no visible screen: the banner stays until a ring shows it. */
    fun blocked(c: Context) = prefs(c).getBoolean("blocked", false)

    fun last(c: Context): String? = prefs(c).getString("last", null)
}
