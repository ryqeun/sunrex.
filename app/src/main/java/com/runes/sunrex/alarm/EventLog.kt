package com.runes.sunrex.alarm

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-device log so the owner can copy what happened from Settings (no PC, no adb). */
object EventLog {
    private const val MAX_LINES = 150
    private fun file(c: Context) = File(c.filesDir, "events.log")

    @Synchronized
    fun add(c: Context, msg: String) {
        val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val f = file(c)
        val lines = (if (f.exists()) f.readLines() else emptyList()) + "$stamp $msg"
        f.writeText(lines.takeLast(MAX_LINES).joinToString("\n"))
    }

    fun read(c: Context): String =
        "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
            file(c).let { if (it.exists()) it.readText() else "(empty)" }
}
