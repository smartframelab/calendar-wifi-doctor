package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class PlacementTest {
    private fun read(vararg levels: Int?) = Spot.measure(1, levels.map { Radio(2412, it) })

    @Test fun robustMedian() {
        assertEquals(-52.5, read(-100,-52,-53,-50,-54,-51)!!.median, 0.0)
        assertEquals(-51.0, read(-49,-51,null,-52,-50,-60)!!.median, 0.0)
        assertEquals(4, read(-51,null,-52,-50,-60,-127)!!.count)
        assertNull(read(null,null,-52,0,-60,-50))
        assertNull(read(-50,-50,-50,-50))
    }

    @Test fun rejectsChannelSwitch() {
        assertNull(Spot.measure(1, List(6) { Radio(if (it == 3) 5180 else 2412, -55) }))
        assertNull(Spot.measure(1, List(6) { Radio(0, -55) }))
    }

    @Test fun comparesOnlyLikeForLike() {
        val baseline = Spot(1, 2412, -45.0, 6)
        val shelf = baseline.copy(median = -65.0)
        assertEquals(-20.0, shelf.difference(baseline)!!, 0.0)
        assertEquals(20.0, baseline.difference(shelf)!!, 0.0)
        assertEquals(0.0, baseline.difference(baseline)!!, 0.0)
        assertNull(shelf.copy(route = 2).difference(baseline))
        assertNull(shelf.copy(mhz = 2462).difference(baseline))
    }
}
