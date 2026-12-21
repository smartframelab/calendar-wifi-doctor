package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class RadioTest {
    @Test fun commonAndSpecialChannels() {
        for ((frequency, expected) in mapOf(
            2412 to 1, 2462 to 11, 2472 to 13, 2484 to 14,
            5180 to 36, 5745 to 149, 5935 to 2, 5955 to 1, 7115 to 233
        )) assertEquals(expected, Radio(frequency, null).channel)
        assertEquals("2.4 GHz", Radio(2412, null).band)
        assertEquals("5 GHz", Radio(5180, null).band)
        assertEquals("6 GHz", Radio(5935, null).band)
    }

    @Test fun missingAndOffGrid() {
        for (frequency in listOf(-1, 0, 2423, 5181, 5957, 7125))
            assertNull(Radio(frequency, null).channel)
        assertEquals("", Radio.read(null).summary)
        assertEquals("5180 MHz · Ch 36 · -58 dBm", Radio(5180, -58).summary)
    }

    @Test fun historyKeepsGapsAndExpiresByTime() {
        val trace = listOf(Reading(0,-42)).appendReading(2000,null).appendReading(59999,-60)
        assertEquals(3, trace.size)
        assertEquals(Reading(2000,null), trace.appendReading(60000,-65).first())
        assertEquals(listOf(Reading(120000,-52)), trace.appendReading(120000,-52))
    }
}
