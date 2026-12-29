package com.smartframelab.displayagent

import org.junit.Assert.*
import org.junit.Test

class PortalResourcesTest {
    @Test fun percentagesUseAvailableBytes() {
        val value=requireNotNull(Usage.of(32L shl 30,24L shl 30))
        assertEquals(8L shl 30,value.used)
        assertEquals(.25,value.fraction,0.0)
        assertEquals(0.0,Usage.of(5,5)!!.fraction,0.0)
        assertEquals(1.0,Usage.of(5,0)!!.fraction,0.0)
        assertNull(Usage.of(0,0))
        assertNull(Usage.of(12,13))
        assertNull(Usage.of(12,-1))
    }
    @Test fun onlyThreeLoadAverages() {
        assertEquals(listOf(0.28,0.67,0.57),loadValues("0.28 0.67 0.57 1/1122 1081"))
        listOf("", "0.01 0.02", "NaN 1 0","1 2 -1","Permission denied").forEach { assertNull(loadValues(it)) }
    }
}
