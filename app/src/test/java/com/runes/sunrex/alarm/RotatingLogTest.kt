package com.runes.sunrex.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RotatingLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun neverGrowsPastTwoFiles() {
        val f = tmp.newFile("events.log")
        val log = RotatingLog(f, maxBytes = 1_000)
        repeat(5_000) { log.append("line $it with some padding text") }
        val total = tmp.root.listFiles()!!.sumOf { it.length() }
        assertTrue("total $total bytes", total < 2_100)
        assertEquals(2, tmp.root.listFiles()!!.size)
    }

    @Test
    fun tailKeepsOrderAcrossRotation() {
        val log = RotatingLog(tmp.newFile("events.log"), maxBytes = 200)
        repeat(30) { log.append("e$it") }
        val tail = log.tail(5)
        assertEquals(listOf("e25", "e26", "e27", "e28", "e29"), tail)
    }

    @Test
    fun emptyLogHasNoLines() = assertEquals(emptyList<String>(), RotatingLog(tmp.root.resolve("none.log")).tail(10))
}
