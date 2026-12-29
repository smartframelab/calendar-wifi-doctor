package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class JourneyTest {
    @Test fun connectedToolRoutes() {
        for(i in 0..6) {
            assertNull(toolRoute(i,false,false))
            assertEquals("Wireless:$i",toolRoute(i,true,true))
            assertEquals("USB:$i",toolRoute(i,false,true))
            assertEquals(i,toolIndex(toolRoute(i,true,false)!!))
        }
        assertEquals(0,toolIndex("USB:update"))
        assertEquals(0,toolIndex("Wireless:42"))
    }
    @Test fun networkOnlyFlow() {
        assertEquals(Next.ADDRESS,nextStep(false,0,0,false))
        assertEquals(Next.REPORT,nextStep(false,0,0,true))
        assertEquals(Next.HOTSPOT,nextStep(true,0,0,false))
        assertEquals(Next.HOTSPOT,nextStep(false,2,0,false))
        assertEquals(Next.REPORT,nextStep(true,2,1,false))
    }
    @Test fun navigationHasOneHome() {
        val home=listOf(Page.CHECK)
        val path=home.visit(Page.TOOLS).visit(Page.HOTSPOT).visit(Page.DEVICES)
        assertEquals(Page.HOTSPOT,path.dropLast(1).last())
        assertEquals(home,path.visit(Page.CHECK))
        assertEquals(home+Page.TOOLS,path.visit(Page.TOOLS))
    }
}
