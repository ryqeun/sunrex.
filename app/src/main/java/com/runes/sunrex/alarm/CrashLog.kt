package com.runes.sunrex.alarm

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records an uncaught crash in the event log (synchronously, the process is about to die) and remembers it so
 * Copy log can say "Sunrex crashed last time". Then the previous handler runs, so Android still sees the crash.
 */
object CrashLog {
    private const val MAX_TRACE_LINES = 25

    /** Ends the process at once, as Android's own handler does after its crash dialog. */
    private val die: () -> Unit = {
        android.os.Process.killProcess(android.os.Process.myPid())
        kotlin.system.exitProcess(10)
    }

    /**
     * CORE-33: while an alarm rings, the crash does NOT go to Android's handler. On Android 8 (and phones that show
     * crash dialogs) that handler waits for the "Sunrex has stopped" dialog with the process frozen: no mission, no
     * ring guard, nothing until someone taps it (e2e `faults`, run 47432019937). A second crash within a minute would
     * also make Android refuse to restart Sunrex in the background at all. Instead: the unsolved ring is re-armed to
     * resume in ~1.5 s through the ring guard's alarm, then the process ends itself like a kill (also without a
     * saved ring: Android restarts the ring service). Mission progress is kept. Other crashes go to Android as usual.
     */
    fun install(c: Context, kill: () -> Unit = die) {
        val app = c.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            record(app, thread, e)
            if (RingState.ringing.value) {
                ringCrash(app)
                kill()
            } else {
                previous?.uncaughtException(thread, e)
            }
        }
    }

    /** Re-arms the unsolved ring to resume (logged synchronously: the process ends right after). */
    private fun ringCrash(c: Context) {
        try {
            if (!UnsolvedRing.resume(c, "a crash mid-ring", evenIfRinging = true) { EventLog.addNow(c, it) }) {
                EventLog.addNow(c, "crash mid-ring: no unsolved ring saved, Android restarts the ring service")
            }
        } catch (_: Throwable) {
            // Ending the process still lets Android restart the ring service (START_REDELIVER_INTENT).
        }
    }

    fun record(c: Context, thread: Thread, e: Throwable) {
        try {
            val trace = e.stackTraceToString().lineSequence().take(MAX_TRACE_LINES).joinToString("\n    ")
            EventLog.addNow(c, "CRASH on thread ${thread.name}: $trace")
            val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            // commit(): the process dies right after this.
            DeviceStorage.prefs(c, "crash").edit().putString("last", "$time, $e").commit()
        } catch (_: Throwable) {
            // Never let crash logging hide the real crash.
        }
    }

    /** "Sunrex crashed last time: <when>, <exception>", or null if it never crashed. */
    fun last(c: Context): String? = DeviceStorage.prefs(c, "crash").getString("last", null)
}
