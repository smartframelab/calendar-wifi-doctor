package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class CheckHistoryTest {
    @Test fun keepFiveNewest() {
        val rows = (1..7).fold("") { rows, i -> appendCheck(rows, CheckStats(6, i)) }
        assertEquals("6:7\n6:6\n6:5\n6:4\n6:3", rows)
    }
    @Test fun invalidOrLegacy() {
        for (s in listOf("6", "7:1", "0:5", "5:-", "old summary")) assertNull(CheckStats.decode(s))
        assertEquals("0:-", appendCheck("old summary", CheckStats(0, null)))
    }
    @Test fun partialResponseAndRedaction() {
        val attempts = List(4) { Attempt(null, Failure.UNAVAILABLE, reason = "private.example") } + listOf(Attempt(4), Attempt(10))
        val row = CheckStats.from(attempts)
        assertEquals("2:7", row.encode())
        val pair = CheckPair(CheckStats(6, 18), row)
        assertEquals(-4, pair.replyDelta)
        assertEquals(-11, pair.medianDelta)
        assertFalse(pair.render { it }.contains("private.example"))
    }
    @Test fun missingIsNotZero() {
        val pair = CheckPair(CheckStats(0, null), CheckStats(6, 21))
        assertNull(pair.medianDelta)
        assertTrue(pair.render { it }.contains("— → 21 ms"))
    }
    @Test(expected = IllegalArgumentException::class) fun incompleteRun() {
        CheckStats.from(listOf(Attempt(1)))
    }
}
