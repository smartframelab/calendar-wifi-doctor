package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class CalendarLogicTest {
    private fun CalendarSession.checked(): CalendarSession = points.fold(start(1_000L)) { session, point ->
        session.record(point, TrialState.MATCH, 4_999L)
    }

    @Test fun openingEditorDoesNotMeanSaved() {
        val draft = CalendarSession(editorOpened = true)
        assertNull(draft.current)
        assertNull(draft.report())
        assertFalse(draft.canAdvance)
        assertEquals(draft, draft.record(TrialPoint.SOURCE, TrialState.MATCH, 1))
        assertEquals(draft, draft.advance())
    }

    @Test fun oneWayNeverPromptsForWriteBack() {
        val moved = CalendarSession().checked().advance()
        assertEquals(TrialAction.MOVE, moved.action)
        assertEquals(TrialAction.REMOVE, moved.checked().advance().action)
    }

    @Test fun twoWayChecksOnlyTheEditedOccurrence() {
        val moved = CalendarSession(twoWay = true).checked().advance().checked()
        val wrong = moved.record(TrialPoint.NEXT, TrialState.MISMATCH, 8_000L)
        assertFalse(wrong.canAdvance)
        assertTrue(wrong.guidance()!!.contains("series"))
        val back = moved.advance()
        assertEquals(TrialAction.WRITE_BACK, back.action)
        val blocked = back.checked().record(TrialPoint.SOURCE, TrialState.ERROR, 8_000L)
        assertTrue(blocked.guidance()!!.contains("permission"))
        assertEquals(TrialAction.REMOVE, blocked.cleanup().action)
        assertEquals(TrialAction.REMOVE, back.checked().advance().action)
    }

    @Test fun laterObservationDoesNotAssumeTimeout() {
        val start = CalendarSession().start(3_000L)
        val pending = start.record(TrialPoint.SCREEN, TrialState.WAITING, 6_200L)
        assertTrue(pending.guidance()!!.contains("delay"))
        assertEquals(3L, pending.current!!.readings[TrialPoint.SCREEN]!!.seconds)
        val result = pending.record(TrialPoint.SCREEN, TrialState.MATCH, 19_000L)
        assertEquals(16L, result.current!!.readings[TrialPoint.SCREEN]!!.seconds)
        assertEquals(result, result.record(TrialPoint.SCREEN, TrialState.MATCH, 28_000L))
        assertNull(result.guidance())
        assertFalse(result.canAdvance)
    }

    @Test fun companionOptionalAndNoSeriesForSingleEvent() {
        val ready = CalendarSession(recurring = false).checked()
            .record(TrialPoint.APP, TrialState.SKIPPED, 7_000L)
        assertTrue(ready.canAdvance)
        assertFalse(TrialPoint.NEXT in ready.advance().points)
        assertEquals(ready, ready.record(TrialPoint.SCREEN, TrialState.SKIPPED, 7_000L))
    }

    @Test fun reportExcludesEventCodeAndDate() {
        val session = CalendarSession().checked().cleanup().checked()
        val report = session.report()!!
        assertFalse(report.contains(session.code))
        assertFalse(report.contains(session.day.toString()))
        assertTrue(report.contains("3 s"))
        assertTrue(report.contains("Delete test event"))
        assertNull(session.next)
    }
}
