package com.runes.sunrex.alarm

import java.io.File

/** Append-only text log that rotates to one older file at [maxBytes], so it can never grow past ~2x that. */
class RotatingLog(private val file: File, private val maxBytes: Long = DEFAULT_MAX_BYTES) {
    companion object {
        const val DEFAULT_MAX_BYTES = 64L * 1024
    }

    private val old get() = File(file.parentFile, file.nameWithoutExtension + ".1." + file.extension)

    @Synchronized
    fun append(line: String) {
        if (file.length() >= maxBytes) {
            old.delete()
            file.renameTo(old)
        }
        file.appendText(line + "\n")
    }

    /** The last [maxLines] lines, oldest first, across the rotated and current file. */
    @Synchronized
    fun tail(maxLines: Int): List<String> = listOf(old, file).filter { it.exists() }.flatMap { it.readLines() }.filter { it.isNotEmpty() }.takeLast(maxLines)
}
