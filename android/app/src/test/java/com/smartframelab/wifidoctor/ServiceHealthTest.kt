package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class ServiceHealthTest {
    @Test fun fixedPublicPages() {
        for ((_, page) in publicStatusPages) assertNotNull(ProbeResult.serviceURL(page))
    }

    @Test fun distinguishStatusPageFromService() {
        val result = statusObservation("HTTP 404 · private_header\nTLS · 41 ms")
        assertTrue(result.contains("does not establish"))
        assertFalse(result.contains("private_header"))
        assertTrue(statusObservation("HTTP 302 · text/html").contains("Redirect"))
        assertTrue(statusObservation("HTTP 200 · text/html").contains("Status page reached"))
        assertFalse(statusObservation("Timeout at private.example").contains("private"))
    }

    @Test fun manualCheckNeedsBothResults() {
        assertNull(compareService(DeliveryMark.NONE, DeliveryMark.SEEN))
        assertTrue(compareService(DeliveryMark.SEEN, DeliveryMark.PENDING)!!.contains("display connection"))
        assertTrue(compareService(DeliveryMark.ERROR, DeliveryMark.SEEN)!!.contains("app account"))
        assertTrue(compareService(DeliveryMark.PENDING, DeliveryMark.PENDING)!!.contains("source account"))
    }
}
