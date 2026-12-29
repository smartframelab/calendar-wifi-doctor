package com.smartframelab.displayagent

import org.junit.Assert.*
import org.junit.Test

class PortalSystemTest {
    @Test fun ssid() {
        assertNull(networkName(null))
        assertNull(networkName("<unknown ssid>"))
        assertNull(networkName("\"\""))
        assertEquals("家 | Wi-Fi",networkName("\"家 | Wi-Fi\""))
    }
    @Test fun counters() {
        assertNull(traffic(-1))
        assertEquals("0.00 MiB",traffic(0))
        assertEquals("4096.00 MiB",traffic(4294967296L))
    }
}
