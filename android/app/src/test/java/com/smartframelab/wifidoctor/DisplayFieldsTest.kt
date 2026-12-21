package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class DisplayFieldsTest {
    @Test fun languages() {
        for ((ip, gw) in listOf("IP address" to "Gateway", "IP地址" to "默认网关",
            "Dirección IP" to "Puerta de enlace", "IP-Adresse" to "Standardgateway", "IP Adresi" to "Ağ Geçidi")) {
            assertEquals(DisplayFields("192.168.1.8", "192.168.1.1", "1.1.1.1"),
                readDisplayFields(listOf("$ip：192.168.1.8", "$gw: 192.168.1.1", "DNS 1.1.1.1")))
        }
    }
    @Test fun omitAmbiguousAndUnrelated() {
        assertEquals(DisplayFields(), readDisplayFields(listOf("IP 1.2.3.4", "IP 1.2.3.5",
            "password: 1.2.3.4", "SSID: 1.2.3.4", "DNS: 256.1.1.1", "Gateway: 10.1.1.1 password")))
    }
    @Test fun rejectInvalid() {
        for (ip in listOf("", "1.2.3", "0.00.0.0", "999.1.2.3", "10.1.1.-1")) assertFalse(DisplayFields(ip).valid())
    }
    @Test fun diagnosis() {
        assertTrue(DisplayFields("169.254.42.8").advice().contains("DHCP"))
        assertTrue(DisplayFields("192.168.1.1","192.168.1.1").advice().contains("same"))
        assertTrue(DisplayFields("192.168.1.2").advice().contains("cannot confirm"))
    }
}
