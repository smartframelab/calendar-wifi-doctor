package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class ReportShareTest {
    @Test fun readings() {
        val facts=mapOf(Fact.Model to "10K1",Fact.Device to "private-code",Fact.Frequency to "5220 MHz",Fact.Bluetooth to "off")
        val text=shareFacts(facts,"zh")
        assertTrue("10K1" in text && "5220 MHz" in text && "已关闭" in text)
        assertFalse("private-code" in text)
    }
    @Test fun shareSafeFields() {
        val text=attemptLines(listOf(Attempt(21,code=200,reason="private url")))
        assertTrue("21 ms" in text && "HTTP 200" in text)
        assertFalse("private" in text)
    }
    @Test fun separateTools() {
        assertTrue(directTool("Wireless:4") && directTool("USB:2"))
        assertFalse(directTool("Wireless") || directTool("USB:update"))
    }
}
