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

    fun install(c: Context) {
        val app = c.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            record(app, thread, e)
            previous?.uncaughtException(thread, e)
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
