package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class IcsAnalysisTest {
    private fun event(body: String) = "BEGIN:VEVENT\r\n$body\r\nEND:VEVENT\r\n"
    private fun calendar(body: String) = "\uFEFFBEGIN:VCALENDAR\r\nVERSION:2.0\r\n$body" + "END:VCALENDAR\r\n"
    private fun inspect(body: String) = IcsAnalysis.inspect(calendar(body).byteInputStream())

    @Test fun allDayEndIsExclusiveAndSingleDayMayOmitEnd() {
        val body = "DTSTART;VALUE=DATE:20260101"
        val report = inspect(event("UID:a\n$body") + event("UID:b\n$body\nDTEND;VALUE=DATE:20260102") +
            event("UID:c\n$body\nDTEND;VALUE=DATE:20260101") + event("UID:d\n$body\nDTEND:20260102T000000Z"))
        assertEquals(4, report.allDay)
        assertEquals(listOf(3, 4), report.findings[IcsFinding.BAD_END])
    }

    @Test fun legitimateExceptionsDoNotCollideWithMaster() {
        val single = event("UID:shared\nRECURRENCE-ID:20260510T120000Z\nDTSTART:20260510T130000Z")
        val report = inspect(event("UID:shared\nDTSTART:20260503T120000Z\nRRULE:FREQ=WEEKLY;COUNT=4") +
            single + event("UID:shared\nRECURRENCE-ID:20260517T120000Z\nSTATUS:CANCELLED") + single)
        assertEquals(3, report.exceptions)
        assertEquals(1, report.cancelled)
        assertEquals(mapOf(IcsFinding.DUPLICATE to listOf(4)), report.findings)
    }

    @Test fun unfoldedPrivateDataIsNotReturnedAndNestedAlarmIgnored() {
        val body = "UID:private-\r\n 123\nSUMMARY;LANGUAGE=en:private title\nDTSTART:20260814T180000\n" +
            "ATTENDEE;CN=\"private:host\":mailto:nobody@example.org\nBEGIN:VALARM\nDURATION:PT5M\nEND:VALARM"
        val report = inspect(event(body) + event("UID:private-123\nDTSTART:20261016T160000Z"))
        assertEquals(1, report.floating)
        assertEquals(listOf(2), report.findings[IcsFinding.DUPLICATE])
        assertFalse(report.toString().contains("private"))
        assertFalse(report.toString().contains("@"))
    }

    @Test fun builtInCustomUnknownAndDstZones() {
        val report = inspect(event("UID:a\nDTSTART;TZID=Europe/Berlin:20260329T023000") +
            event("UID:b\nDTSTART;TZID=MadeUp:20261220T160000") +
            event("UID:c\nDTSTART;TZID=\"Custom\":20261220T160000") +
            "BEGIN:VTIMEZONE\nTZID:Custom\nEND:VTIMEZONE\n")
        assertEquals(listOf(1), report.findings[IcsFinding.CLOCK_CHANGE])
        assertEquals(listOf(2), report.findings[IcsFinding.UNKNOWN_ZONE])
    }

    @Test fun malformedRecordsAreCountedOncePerEvent() {
        val report = inspect(event("DTSTART:20260230T120000Z\nRRULE:FREQ=DAILY;COUNT=2;UNTIL=20270302T120000Z") +
            event("UID:a\nDTSTART:20260101T120000Z\nRRULE:FREQ=MONTHLY;INTERVAL=0") +
            event("UID:b\nDTSTART:20260101T120000Z\nDTEND:20260101T110000Z"))
        assertEquals(3, report.flagged)
        assertEquals(listOf(1, 2), report.findings[IcsFinding.BAD_RULE])
        assertEquals(listOf(1), report.findings[IcsFinding.BAD_TIME])
        assertEquals(listOf(1), report.findings[IcsFinding.MISSING_ID])
    }

    @Test fun cancellationMethodAndNoEvents() {
        assertEquals(1, inspect("METHOD:CANCEL\n" + event("UID:cancel")).cancelled)
        assertEquals(0, inspect("BEGIN:VTODO\nUID:todo\nEND:VTODO\n").events)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsBadNesting() {
        inspect("BEGIN:VEVENT\nEND:VTODO\n")
    }

    @Test(expected = IcsLimit::class) fun rejectsOversizedInput() {
        IcsAnalysis.inspect(ByteArray(IcsAnalysis.maxBytes + 1).inputStream())
    }

    @Test(expected = IcsLimit::class) fun rejectsUnboundedFolding() {
        inspect(event("UID:" + "abcdefg\n ".repeat(3000)))
    }
}
