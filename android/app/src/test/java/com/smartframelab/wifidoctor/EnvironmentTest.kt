package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class EnvironmentTest {
    private fun point(name: String, frequency: Int, seen: Long = 90000, level: Int = -65) =
        Observation(name, Radio(frequency, level), seen)

    @Test fun groupsOnlyExactNamesAndKeepsAllBands() {
        val rows = listOf(point("Home", 2412), point("Home", 5180), point("home", 5955, level = -20),
            point("", 2412), point("<unknown ssid>", 2437))
        val groups = rows.networks("Home", 100000)
        assertEquals(listOf("Home", "home"), groups.map { it.key })
        assertEquals(listOf("2.4 GHz", "5 GHz"), groups.first().value.map { it.radio.band })
    }

    @Test fun staleAndMissingReadingsCannotConfirmBands() {
        assertFalse(point("old", 2412, 40000).recent(100000))
        assertTrue(point("new", 2412, 40001).recent(100000))
        assertNull(point("missing", 2412, 0).age(100000))
        assertNull(point("future", 2412, 100001).age(100000))
        assertEquals("new", listOf(point("old", 2412, 1, -10), point("new", 5180)).networks("",100000).first().key)
    }

    @Test fun handlesMixedSecurityAndUnknownCapabilities() {
        assertEquals("WPA2/WPA3 Personal", securityLabel("[RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals("WPA3 Personal", securityLabel("[RSN-SAE-CCMP][ESS]"))
        assertEquals("WPA2 Personal", securityLabel("[WPA2-PSK-CCMP][ESS]"))
        assertEquals("Enhanced Open", securityLabel("[RSN-OWE-CCMP][ESS]"))
        assertEquals("Enterprise", securityLabel("[RSN-EAP-CCMP][ESS]"))
        assertEquals("Open", securityLabel("[ESS]"))
        assertEquals("Unknown security", securityLabel("[UNRECOGNIZED][ESS]"))
    }

    @Test fun bandCountsExpireWithoutAnotherScan() {
        val rows = listOf(point("A",2412), point("A",5180), point("B",2462), point("C",5955,1))
        assertEquals(mapOf("2.4 GHz" to 2, "5 GHz" to 1), rows.bandCounts(100000))
        assertTrue(rows.bandCounts(150000).isEmpty())
    }
}
