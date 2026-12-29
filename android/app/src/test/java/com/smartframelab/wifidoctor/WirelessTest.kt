package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class WirelessTest {
    @Test fun reloadAuthorizedClient() {
        val original=okhttp3.tls.HeldCertificate.Builder().rsa2048().commonName("test").build()
        val restored=okhttp3.tls.HeldCertificate.decode(original.certificatePem()+original.privateKeyPkcs8Pem())
        assertEquals(original.certificate,restored.certificate)
        assertArrayEquals(original.keyPair.private.encoded,restored.keyPair.private.encoded)
    }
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

class DisplayHealthTest {
    private val sample="Wifi is connected to\nSupplicant state: COMPLETED\nRSSI: -35\nLink speed: 78\nFrequency: 2412"
    @Test fun separateWifiAndInternet() {
        val h=displayHealth(sample,"Capabilities: INTERNET&VALIDATED&TRUSTED","1001","1",1000)
        assertEquals(DisplayHealth(true,-35,2412,78,true,1L,true),h)
        assertEquals(false,displayHealth(sample,"Capabilities: INTERNET&NOT_VALIDATED","0","0",1000).validated)
        assertNull(displayHealth(sample,"unknown","","",0).validated)
        assertNull(displayHealth(sample,"Capabilities: INTERNET\nCapabilities: INTERNET&VALIDATED","","",0).validated)
    }
    @Test fun unsupportedFieldsStayUnknown() {
        val h=displayHealth("Wifi is not connected\nRSSI: -127\nLink speed: -1","Capabilities: INTERNET&VALIDATED","Error","null",0)
        assertEquals(DisplayHealth(false,null,null,null,null,null,null),h)
    }
    @Test fun clockAndSignalWarnings() {
        val h=displayHealth(sample.replace("-35","-83"),"","123","0",1000)
        assertTrue(h.lines("zh").any { "信号偏弱" in it })
        assertTrue(h.lines("zh").any { "校准" in it })
    }
    @Test fun explicitRepairOnlyForSameVersion() {
        val agent=WirelessInfo("10K1","11",20,20,"0.10.2-dev")
        assertTrue(agent.current)
        assertFalse(agent.canInstall)
        assertFalse(agent.copy(installed=21).current)
        assertFalse(agent.copy(installed=null,bundled=null).current)
    }
}

class ReconnectTest {
    private val space=WifiSpace("192.168.1.3",24,"192.168.1.1",emptySet(),"wlan0")
    @Test fun automaticOnlyForTheRememberedTargetAndRoute() {
        fun allow(enabled:Boolean=true,route:String="wifi",ip:String="192.168.1.4",port:Int=36002,selected:String="")=
            resumeAllowed(enabled,"wifi",route,space,ip,port,selected)
        assertTrue(allow())
        assertFalse(allow(enabled=false))
        assertFalse(allow(route="different"))
        assertFalse(allow(ip=space.gateway))
        assertFalse(allow(port=5555))
        assertFalse(allow(selected="192.168.1.10"))
        assertFalse(resumeAllowed(true,"","",space,"192.168.1.4",32000,""))
    }
    @Test fun preferConnectedOverMerelyAttached() {
        assertTrue(usbFirst(false,true))
        assertFalse(usbFirst(true,true))
        assertFalse(usbFirst(false,false))
    }
}
