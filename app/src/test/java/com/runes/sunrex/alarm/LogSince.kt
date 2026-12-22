package com.runes.sunrex.alarm

import android.content.Context
import java.util.UUID

/**
 * D1-3 (CORE-43): [EventLog] is process-wide. It keeps the first test's log file for the whole JVM, and pitest re-runs
 * a test many times in one JVM, so "the log contains X" can pass on a line an earlier test (or an earlier run of this
 * test, on another mutant) wrote. A test may judge only the lines written after its own mark.
 *
 * The mark is a unique line written synchronously (queued main-thread lines are flushed first). Reading fails loudly
 * if the mark has rotated out of the shown tail, so a check can never read the whole log by accident.
 */
class LogSince(private val c: Context) {
    private val mark = "test mark ${UUID.randomUUID()}"

    init {
        EventLog.read(c) // flush lines still queued from the main thread, so they land before the mark
        EventLog.addNow(c, mark)
    }

    fun lines(): List<String> {
        val all = EventLog.read(c).lines()
        val i = all.indexOfLast { it.endsWith(mark) }
        check(i >= 0) { "test mark rotated out of the event log tail: too many lines to judge" }
        return all.drop(i + 1)
    }

    fun count(text: String) = lines().count { text in it }

    fun has(text: String) = count(text) > 0

    /** Waits up to ~2 s for at least [n] new lines with [text] (main-thread lines are written in the background). */
    fun waitFor(text: String, n: Int = 1) = (1..100).any { count(text) >= n || false.also { Thread.sleep(20) } }

    /** Waits like [waitFor], then requires exactly [n]: a line logged twice is a bug too. */
    fun exactly(text: String, n: Int = 1) = waitFor(text, n) && count(text) == n
}

/**
 * Points [EventLog] at this test's own files dir (it otherwise keeps the first test's file for the whole JVM). For a
 * test that damages the log file on purpose: without this it damaged a file the log no longer wrote to.
 */
fun freshEventLogFile() {
    EventLog::class.java.getDeclaredField("log").apply { isAccessible = true }.set(null, null)
}
