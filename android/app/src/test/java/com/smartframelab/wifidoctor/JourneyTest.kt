package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class JourneyTest {
    @Test fun addressDoesNotProveDelivery() {
        assertEquals(Next.ADDRESS,nextStep(false,false,0,0,false,null))
        assertEquals(Next.DELIVERY,nextStep(false,false,0,0,true,null))
        assertEquals(Next.HOTSPOT,nextStep(false,false,0,0,true,false))
        assertEquals(Next.REPORT,nextStep(false,false,0,0,true,true))
    }
    @Test fun hotspotAndActivationSkipAddress() {
        assertEquals(Next.HOTSPOT,nextStep(true,false,0,0,false,null))
        assertEquals(Next.HOTSPOT,nextStep(false,true,0,0,false,null))
        assertEquals(Next.REPORT,nextStep(true,false,2,1,false,null))
    }
    @Test fun navigationHasOneHome() {
        val home=listOf(Page.CHECK)
        val path=home.visit(Page.TOOLS).visit(Page.HOTSPOT).visit(Page.DEVICES)
        assertEquals(Page.HOTSPOT,path.dropLast(1).last())
        assertEquals(home,path.visit(Page.CHECK))
        assertEquals(home+Page.TOOLS,path.visit(Page.TOOLS))
    }
}
