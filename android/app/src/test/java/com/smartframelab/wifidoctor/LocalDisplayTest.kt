package com.smartframelab.wifidoctor

import org.junit.Test
import org.junit.Assert.*

class LocalDisplayTest {
    private val lan=WifiSpace("192.168.22.130",25,"192.168.22.129",setOf("192.168.22.129"),"wlan0")
    @Test fun onlySinglePrivateHostOnExactSubnet() {
        assertTrue(lan.local("192.168.22.250"))
        for(ip in listOf("192.168.22.128","192.168.22.127","192.168.22.130","192.168.22.255","192.168.22.129",
            "192.168.22.1","8.8.8.8","localhost","224.0.0.1","192.168.22.254/24","192.168.22.0123","1.1.1.1 2"))
            assertFalse(ip,lan.local(ip))
        assertFalse(lan.copy(own="8.8.8.1").local("8.8.8.8"))
    }
    @Test fun evidenceDoesNotExportAddresses() {
        val fields=readDisplayFields(listOf("IP: 192.168.22.140","网关: 192.168.22.129","DNS: 1.1.1.1"))
        val report=ScreenEvidence(fields,lan,false).observations("en")
        assertEquals(4,report.size)
        assertTrue(report.none{it.contains("192.") || it.contains("1.1.")})
        assertTrue(report.last().contains("No echo"))
    }
}

class UsbKitTest {
    @Test fun requireExactPackageAndPinnedSigner() {
        val name="com.smartframelab.displayagent"
        assertTrue(officialAgent(name,listOf(agentSigner)))
        assertFalse(officialAgent(name,listOf("other")))
        assertFalse(officialAgent("another",listOf(agentSigner)))
        assertFalse(officialAgent(name,listOf(agentSigner,"other")))
        assertEquals("ADB",interfaceName(255,66,1))
        assertEquals("USB storage",interfaceName(8,6,80))
    }
}

class DeliveryTest {
    @Test fun measuredTimeOnly() {
        assertEquals("4.13 ms",echoTime("ttl=64 time=4.13 ms"))
        assertEquals("<1 ms",echoTime("time<1 ms"))
        assertNull(echoTime("timeout"))
    }
    @Test fun receiptIndependentFromEcho() {
        val evidence=ScreenEvidence(DisplayFields(ip="192.168.0.3"),null,false,null,true)
        val lines=evidence.observations("en")
        assertTrue(lines.any { it.contains("confirmed a new delivery") })
        assertTrue(lines.any { it.contains("No echo") })
        assertTrue(lines.none { it.contains("192.168") })
    }
}
