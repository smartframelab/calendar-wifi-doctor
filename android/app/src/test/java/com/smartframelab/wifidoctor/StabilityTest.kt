package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class StabilityTest {
    private val path = StabilityPath(1, 4, 0, 2412)
    private val samples = List(STABILITY_REQUESTS) { 20 }
    private val history = List(2 * STABILITY_REQUESTS) { path }
    private fun change(to: StabilityPath) = history.mapIndexed { i, item -> if (i >= 8) to else item }

    @Test fun noLossInConstantRun() {
        val stats = stabilityStats(samples, history)!!
        assertEquals(0, stats.unverified)
        assertEquals(0, stats.medianChange)
        assertEquals(ApObservation.UNCHANGED, stats.accessPoint)
        assertFalse(stats.channelChanged)
    }

    @Test fun sameChannelRoaming() {
        val stats = stabilityStats(samples, change(path.copy(ap = 1)))!!
        assertEquals(ApObservation.SAME_CHANNEL_SWITCH, stats.accessPoint)
        assertFalse(stats.channelChanged)
    }

    @Test fun newChannelDoesNotProveRoaming() {
        val stats = stabilityStats(samples, change(path.copy(ap = null, mhz = 5180)))!!
        assertEquals(ApObservation.UNKNOWN, stats.accessPoint)
        assertTrue(stats.channelChanged)
        assertEquals(ApObservation.SWITCH, stabilityStats(samples, change(path.copy(ap = 1, mhz = 5180)))?.accessPoint)
    }

    @Test fun omitGapsWhenCalculatingTimingChange() {
        val stats = stabilityStats(listOf(5, 8, null, 300, 333, null, null, null, 5, 8, null, 55), history)!!
        assertEquals(5, stats.unverified)
        assertEquals(3, stats.longestGap)
        assertEquals(3, stats.medianChange)
    }

    @Test fun noAdjacentRepliesMeansNoTimingChangeAvailable() {
        val stats = stabilityStats(samples.mapIndexed { i, n -> n.takeIf { i % 2 == 0 } }, history)!!
        assertEquals(6, stats.unverified)
        assertNull(stats.medianChange)
        assertEquals(1, stats.longestGap)
    }

    @Test fun discardIncompleteOrMixedRuns() {
        assertNull(stabilityStats(samples.drop(1), history))
        assertNull(stabilityStats(samples, history.drop(1)))
        assertNull(stabilityStats(samples, change(path.copy(route = 5))))
        assertNull(stabilityStats(samples, change(path.copy(epoch = 2))))
    }
}
