package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class JourneyTest {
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
