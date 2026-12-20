package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class ProbeResultTest {
    @Test fun serviceAddresses() {
        assertNotNull(ProbeResult.serviceURL("https://example.org/health"))
        for (bad in listOf("http://example.org","https://user:pw@example.org","https://example.org/?token=1","https:///","invalid"))
            assertNull(ProbeResult.serviceURL(bad))
    }
    @Test fun stepResultsKeepPhoneAndDisplayIndependent() {
        assertEquals("Home\nPhone · No step check\nDisplay · Worked",ProbeResult.reportLine("Home","Worked",null))
        assertEquals("Hotspot\nPhone · 6 of 6 verified\nDisplay · Failed",ProbeResult.reportLine("Hotspot","Failed","6 of 6 verified"))
    }

    @Test fun discoverySeparatesPartialAndEmptyResults() {
        val ready=listOf("Listening","Listening")
        assertEquals(SearchState.EMPTY, SearchState.finished(ready,0))
        assertEquals(SearchState.FOUND, SearchState.finished(ready,1))
        assertEquals(SearchState.LIMITED, SearchState.finished(listOf("Listening","Unavailable"),1))
        assertEquals(SearchState.BLOCKED, SearchState.finished(listOf("Blocked"),0))
        assertNotEquals(SearchState.EMPTY.title, SearchState.STOPPED.title)
    }

    @Test fun validatesReplies() {
        val marker = "smartframelab-wifi-ok\n"
        assertTrue(ProbeResult.accepts(200, marker.byteInputStream()))
        for (status in listOf(204,301,302,403,500))
            assertFalse(ProbeResult.accepts(status, marker.byteInputStream()))
        assertFalse(ProbeResult.accepts(200, "Sign in".byteInputStream()))
        assertFalse(ProbeResult.accepts(200, (marker+" ".repeat(64)).byteInputStream()))
    }

    @Test fun ignoresMissingReplies() {
        assertNull(ProbeResult.median(listOf(null,null)))
        assertEquals(26, ProbeResult.median(listOf(80,null,10,23,null,30)))
        assertEquals(23, ProbeResult.median(listOf(80,null,10,23)))
    }

    @Test fun handlesTransportErrorsAndCaptiveReplies() {
        assertEquals(Failure.TIMEOUT, ProbeResult.measure { throw java.net.SocketTimeoutException() }.failure)
        assertEquals(Failure.UNAVAILABLE, ProbeResult.measure { throw java.net.UnknownHostException() }.failure)
        for ((status, expected) in listOf(302 to Failure.UNEXPECTED, 200 to Failure.UNEXPECTED, 503 to Failure.SITE)) {
            var closed = false
            val result = ProbeResult.measure {
                object : java.net.HttpURLConnection(java.net.URL("https://example.invalid")) {
                    override fun connect() {}
                    override fun disconnect() { closed = true }
                    override fun usingProxy() = false
                    override fun getResponseCode(): Int {
                        assertFalse(instanceFollowRedirects)
                        assertEquals(3000, readTimeout)
                        return status
                    }
                    override fun getInputStream() = "Sign in".byteInputStream()
                }
            }
            assertEquals(expected, result.failure)
            assertTrue(closed)
        }
    }

    @Test fun reportsPartialRuns() {
        val missing = Attempt(null, Failure.TIMEOUT)
        val mixed = listOf(missing, Attempt(32), Attempt(71), Attempt(null, Failure.UNAVAILABLE), Attempt(45), missing)
        assertEquals("3 of 6 verified · 45 ms median · 2 timed out · 1 unreachable", ProbeResult.summary(mixed))
        assertFalse(ProbeResult.summary(listOf(missing)).contains("median"))
    }
}
