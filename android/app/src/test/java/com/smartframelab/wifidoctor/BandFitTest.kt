package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class BandFitTest {
    private fun point(mhz: Int, age: Long = 0, security: String = "WPA2 Personal") =
        Observation("Home", Radio(mhz, -56, security = security), 100000 - age)
    private fun fit(profile: String, vararg rows: Observation) = bandFit(profile, rows.toList(), 100000)

    @Test fun sameNameIncludesBothBands() {
        val rows = arrayOf(point(5180), point(2412), point(2462))
        assertEquals("Band match · 2.4 GHz + 5 GHz", fit("dual", *rows).title)
        assertEquals("Band match · 2.4 GHz", fit("single", *rows).title)
        assertEquals("Band match · 2.4 GHz", fit("listed24", *rows).title)
        assertEquals("Model bands unknown", fit("unknown", *rows).title)
    }

    @Test fun partialEvidenceIsNotSingleBand() {
        val five = point(5180)
        assertEquals("No confirmed match", fit("listed24", five).title)
        assertTrue(fit("single", five).title.contains("missing"))
        assertEquals("Band match · 5 GHz", fit("dual", five).title)
        assertEquals("No documented band seen", fit("dual", point(5955)).title)
    }

    @Test fun expiredDataCannotQualify() {
        assertEquals("Refresh needed", fit("single", point(2412, 60000)).title)
        assertEquals("Refresh needed", fit("dual").title)
        assertEquals("Band match · 5 GHz", fit("dual", point(2412, 60000), point(5180)).title)
    }

    @Test fun securityGuidanceUsesMatchingRadiosOnly() {
        val modern = point(2412, security = "WPA3 Personal")
        assertTrue(fit("single", modern, point(5180)).advice.contains("WPA3"))
        assertFalse(fit("dual", modern, point(5180)).advice.contains("WPA3"))
        assertTrue(fit("single", point(2412, security = "Enterprise")).advice.contains("enterprise"))
        assertTrue(fit("single", point(2412, security = "Open")).advice.contains("protected"))
    }
}
