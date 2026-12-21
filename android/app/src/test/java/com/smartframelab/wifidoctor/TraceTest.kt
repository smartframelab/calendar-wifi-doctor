package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class TraceTest {
    @Test fun fullRequest() {
        var now = 0L
        val clock = PhaseClock { now }
        for (phase in Phase.entries) {
            clock.begin(phase)
            now += 2_000_000
            clock.end(phase)
        }
        val text = clock.report("HTTP 404")
        assertTrue(text.contains("HTTP 404 · 8 ms total"))
        for (phase in Phase.entries) assertTrue(text.contains("$phase · 2 ms"))
        assertFalse(text.contains("Failed"))
    }

    @Test fun failureAtEachStage() {
        for (failed in Phase.entries) {
            val clock = PhaseClock { 0L }
            for (phase in Phase.entries) {
                clock.begin(phase)
                if (phase == failed) break
                clock.end(phase)
            }
            val text = clock.report("Error", true)
            assertTrue(text.contains("$failed · Failed after <1 ms"))
            for (phase in Phase.entries.drop(failed.ordinal + 1)) assertTrue(text.contains("$phase · Skipped"))
        }
    }

    @Test fun missingDnsOnProxy() {
        val clock = PhaseClock { 0L }
        clock.proxy = true
        clock.begin(Phase.TCP)
        val text = clock.report("Error", true)
        assertTrue(text.contains("DNS · Not measured"))
        assertTrue(text.contains("Proxy route"))
        assertFalse(text.contains("DNS · 0 ms"))
    }
}
