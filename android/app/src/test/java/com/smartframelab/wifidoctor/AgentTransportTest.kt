package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class AgentTransportTest {
    private class Wire(vararg packets:Packet):AgentWire {
        val sent=mutableListOf<ByteArray>()
        val pending=packets.flatMap { listOf(it.header(),it.body).filter { bytes -> bytes.isNotEmpty() } }.iterator()
        override fun read(size:Int)=pending.next().also { require(it.size==size) }
        override fun write(bytes:ByteArray) { sent.add(bytes) }
    }
    @Test fun readOnlyQueryAcknowledgesDataAndClose() {
        val wire=Wire(Packet("CNXN",0x1000000,4096),Packet("OKAY",7,1),
            Packet("WRTE",7,1,"123".toByteArray()),Packet("CLSE",7,1))
        assertEquals("123",AgentTransport(wire).query(DisplayQuery.Clock) {})
        assertTrue(wire.sent.any { String(it).startsWith("exec:date +%s") })
        assertFalse(wire.sent.any { String(it).contains("install") })
    }
    @Test fun explicitAuthorizationAndInstallerAck() {
        val token=Packet("AUTH",1,0,ByteArray(20))
        val wire=Wire(token,token,Packet("CNXN",0x1000000,4096),Packet("OKAY",7,1),
            Packet("OKAY",7,1),Packet("OKAY",7,1),Packet("WRTE",7,1,"Success\n".toByteArray()),Packet("CLSE",7,1))
        val progress=mutableListOf<Int>()
        assertTrue(AgentTransport(wire).install(ByteArray(4112).inputStream(),4112) { progress.add(it) })
        assertEquals(-1,progress.first())
        assertEquals(100,progress.last())
        assertTrue(wire.sent.any { String(it)=="exec:cmd package install -r -S 4112\u0000" })
    }
    @Test fun rejectionIsNotSuccess() {
        val wire=Wire(Packet("CNXN",0x1000000,4096),Packet("OKAY",7,1),Packet("OKAY",7,1),
            Packet("WRTE",7,1,"Failure".toByteArray()),Packet("CLSE",7,1))
        assertFalse(AgentTransport(wire).install(byteArrayOf(1).inputStream(),1) {})
    }
}
