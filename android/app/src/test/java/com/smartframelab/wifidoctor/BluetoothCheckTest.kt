package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class BluetoothCheckTest {
    @Test fun shortAndFullIdentifiers() {
        assertEquals("0x180F", serviceId(UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")))
        assertEquals("0x1234180A", serviceId(UUID.fromString("1234180a-0000-1000-8000-00805f9b34fb")))
        val custom = UUID.fromString("0000180f-1234-1000-8000-00805f9b34fb")
        assertEquals(custom.toString(), serviceId(custom))
    }

    @Test fun distinguishesNoSignalFromMissingServices() {
        val set = ServiceSet()
        assertFalse(set.heard)
        assertTrue(set.record(emptyList()).isEmpty())
        assertTrue(set.heard)
    }

    @Test fun duplicateAdvertisementsCountOnce() {
        val set = ServiceSet()
        val uuid = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")
        set.record(listOf(uuid, uuid))
        assertEquals(listOf("0x180A"), set.record(listOf(uuid)))
        assertEquals(64, set.record(List(80) { UUID(0, it.toLong()) }).size)
    }
}
