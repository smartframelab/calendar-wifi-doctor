package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class ProbeResultTest {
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
}
