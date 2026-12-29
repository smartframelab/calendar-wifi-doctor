package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class WirelessTest {
    private val wifi=WifiSpace("192.168.1.4",24,"192.168.1.1",emptySet(),"wlan0")
    @Test fun onlyExplicitLocalPeer() {
        val ip="192.168.1.20"
        assertTrue(wirelessEndpoint(wifi,ip,"32567"))
        for(host in listOf(wifi.own,wifi.gateway,"192.168.1.255","192.168.2.20","8.8.8.8","localhost","192.168.1.02"))
            assertFalse(wirelessEndpoint(wifi,host,"32567"))
        for(port in listOf("5555","65536","443","32567","-1","+32568"))
            assertFalse(wirelessEndpoint(wifi,ip,port,32567))
        assertFalse(wirelessEndpoint(null,ip,"32567"))
    }

    @Test fun onlyOfficialPackage() {
        assertNull(agentCode(""))
        assertEquals(17L,agentCode("package:com.smartframelab.displayagent versionCode:17\n"))
        assertTrue(runCatching { agentCode("package:com.smartframelab.displayagent.fake versionCode:18") }.isFailure)
    }

    @Test fun noDowngrade() {
        val info=WirelessInfo("10K1","11",17,18,"0.10.0-dev")
        assertTrue(info.canInstall)
        assertFalse(info.copy(installed=18).canInstall)
        assertFalse(info.copy(installed=19).canInstall)
        assertFalse(info.copy(bundled=null).canInstall)
    }
}

class WirelessReadTest {
    @Test fun shortReplyFollowedByRemoteClose() {
        var first=true
        assertEquals("10K1",readWirelessReply({true}) { buffer ->
            if(!first) throw java.io.IOException("Stream closed.")
            first=false
            "10K1\n".toByteArray().copyInto(buffer)
            5
        })
    }

    @Test fun incompleteOrDisconnectedReplyIsNotSuccess() {
        assertTrue(runCatching { readWirelessReply({false}) { throw java.io.IOException("Stream closed.") } }.isFailure)
        assertTrue(runCatching { readWirelessReply({true}) { throw java.io.IOException("Stream closed.") } }.isFailure)
        assertTrue(runCatching { readWirelessReply({true}) { 4097 } }.isFailure)
        assertTrue(runCatching { parseAgentReply("package:com.smartframelab.displayagent versionCode:1") }.isFailure)
        assertNull(parseAgentReply("SFL_DONE"))
        assertEquals(17L,parseAgentReply("package:com.smartframelab.displayagent versionCode:17\nSFL_DONE"))
    }
}
