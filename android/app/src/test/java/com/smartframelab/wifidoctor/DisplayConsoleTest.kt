package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test

class DisplayConsoleTest {
    @Test fun customInputSelectsOnlyDiagnosticOperations() {
        assertEquals(DisplayQuery.Model,typedCheck("adb shell getprop ro.product.model")?.query)
        assertEquals(DisplayQuery.Size,typedCheck("wm size")?.query)
        assertEquals(DisplayQuery.Wifi,typedCheck("cmd wifi status")?.query)
        assertEquals(TypedCheck(DisplayQuery.UserApps,"com.example"),typedCheck("pm list packages -3 com.example"))
        for(cmd in listOf("","wm size reset","getprop","date; uptime","date\nuptime",DisplayQuery.OpenPortal.command))
            assertNull(typedCheck(cmd))
    }
    @Test fun displayFactsAreSeparateFromPhone() {
        val sample=parseSnapshot("""
            __SFL_System
            ro.product.model=10K1
            ro.product.cpu.abi=arm64-v8a
            4
            __SFL_Memory
            MemTotal: 2097152 kB
            MemAvailable: 1048576 kB
            __SFL_Screen
            Physical size: 1280x800
            Physical density: 160
            __SFL_Features
            feature:android.hardware.sensor.proximity
            __SFL_Sensors
            android.sensor.light
            __SFL_Wifi
            Wifi is connected to
            RSSI: -48
            Frequency: 2412
            __SFL_Internet
            Capabilities: INTERNET&VALIDATED
            __SFL_DONE
        """.trimIndent())
        assertEquals("10K1",sample.facts[Fact.Model])
        assertEquals("1280x800",sample.facts[Fact.Screen])
        assertEquals("1.00 / 2.00 GiB",sample.facts[Fact.Memory])
        assertEquals("1",sample.facts[Fact.Channel])
        assertEquals("declared",sample.facts[Fact.Proximity])
        assertEquals("detected",sample.facts[Fact.Light])
        assertEquals("unreadable",sample.facts[Fact.Gravity])
        assertEquals(true,sample.health.validated)
        assertFalse(DisplayQuery.Overview.script.contains("list packages"))
        assertTrue(runCatching { parseSnapshot("partial") }.isFailure)
    }

    @Test fun packagesRequireAValidReply() {
        assertEquals(listOf("a.b · #2","z.b · #5"),installedPackages("package:z.b versionCode:5\npackage:a.b versionCode:2"))
        assertTrue(runCatching { installedPackages("Permission denied") }.isFailure)
        assertTrue(installedPackages("").isEmpty())
    }

    @Test fun largeResponsesRemainBounded() {
        var calls=0
        val reply=readWirelessReply({true},8192) { if(calls++<2) it.size else 0 }
        assertEquals(8192,reply.length)
        assertTrue(runCatching { readWirelessReply({true},8192) { it.size } }.isFailure)
    }
}
