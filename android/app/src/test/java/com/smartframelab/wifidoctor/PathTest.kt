package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class PathTest {
    @Test fun missingTimingIsNotDnsFailureOnSuccessfulHttp() {
        val noCallbacks=PathResult("host",emptyList(),204,null)
        assertEquals(listOf("—","—","—","204"),(0..3).map(noCallbacks::cell))
        val noDns=PathResult("host",listOf(-1L,18L,60L),200,null)
        assertEquals(listOf("—","18","60","200"),(0..3).map(noDns::cell))
    }

    @Test fun exceptionsNeverExposePrivateAddresses() {
        assertEquals("Connection reset",failureLabel(java.net.SocketException("Connection reset by peer")))
        assertEquals("DNS lookup failed",failureLabel(java.net.UnknownHostException("private")))
    }
    @Test fun failedTlsDoesNotImplyOffline() {
        val failed=PathResult("SmartFrameLab",listOf(20,40),null,"SSLException")
        assertEquals(listOf("20","40","×","—"),(0..3).map(failed::cell))
        val reply=PathResult("Apple",listOf(0,120,220),403,null)
        assertEquals("403",reply.cell(3))
        assertEquals(Coverage.SOME,coverage(listOf(failed,reply)))
        assertEquals(Coverage.NONE,coverage(listOf(failed)))
        assertEquals(Coverage.ALL,coverage(destinations.keys.map { reply.copy(name=it) }))
    }
    @Test fun fixedHttpsDestinationsAndStageOrder() {
        assertEquals(5,destinations.size)
        assertTrue(destinations.values.all { it.startsWith("https://") && '?' !in it })
        for(i in 0..3) assertEquals("×",PathResult("host",List(i){5L},null,"error").cell(i))
    }
}
