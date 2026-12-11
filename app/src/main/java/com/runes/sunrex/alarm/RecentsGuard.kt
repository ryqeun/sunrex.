package com.runes.sunrex.alarm

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import com.runes.sunrex.MainActivity

/**
 * A3: while a ring is active no Sunrex task is listed in recent apps. The ring screen never is (manifest); the main
 * screen's task is hidden here for the length of the ring, because on some phones (Vivo) removing a task from recent
 * apps force-stops the whole app. Shown again when the ring ends, or on the next app start if the process died.
 * Android 10+ may trim the hidden task once it is behind Home (e2e run 48750868473); the next app start then opens
 * a fresh main screen, listed as usual.
 */
object RecentsGuard {
    fun hide(c: Context) = set(c, true)

    fun show(c: Context) = set(c, false)

    private fun set(c: Context, hidden: Boolean) {
        try {
            val main = c.getSystemService(ActivityManager::class.java).appTasks
                .filter { it.taskInfo?.baseIntent?.component?.className == MainActivity::class.java.name }
                .filter { ((it.taskInfo?.baseIntent?.flags ?: 0) and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS != 0) != hidden }
            main.forEach { it.setExcludeFromRecents(hidden) }
            if (main.isNotEmpty()) EventLog.add(c, "main screen ${if (hidden) "hidden from" else "back in"} recent apps (${main.size})")
        } catch (e: Exception) {
            EventLog.add(c, "recent apps: could not ${if (hidden) "hide" else "show"} the main screen: $e")
        }
    }
}
