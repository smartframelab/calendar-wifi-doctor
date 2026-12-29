package com.smartframelab.wifidoctor

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Test

class DisplayReceiptTest {
    private val stamp = 1798375877L
    private val code = "SFL1:W:$stamp:3:55:1:U:0:0:E808D471"

    @Test fun ageAndReplayCheckedAtConfirmation() {
        val item=requireNotNull(DisplayReceipt.parse(code,stamp))
        assertNull(DisplayReceipt.parse(code,stamp-61))
        assertNull(DisplayReceipt.parse(code,stamp+600))
        assertFalse(ReceiptHistory().accept(item,stamp+601))
        val history=ReceiptHistory()
        assertTrue(history.accept(item,stamp+599))
        assertFalse(history.accept(item,stamp+599))
        assertFalse(item.description().contains(item.nonce))
        assertFalse(item.description().contains(stamp.toString()))
    }
    @Test fun rejectsBadInput() {
        for (malformed in listOf("https://example.org",code+"\nSecret",code.repeat(20),
            code.replace("3:55","4:55"),code.replace("3:55","0:55"),code.replace(":U:",":E:"),
            code.replace(":W:",":A:").replace("U:0:0","W:24:127"),code.replace("3:55","0:-1"),
            code.replace("U:0:0","U:5:0"),code.replace("3:55","3:-1"),code.replace("E808","zzzz"))) {
            assertNull(malformed,DisplayReceipt.parse(malformed,stamp))
        }
    }
    @Test fun agentToPhone() {
        val payload=DisplayReceipt.createAgent(listOf(2,15),stamp,"W",24,-70)
        val matrix=QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE,300,300)
        val raster=IntArray(90000){if(matrix[it%300,it/300]) 0xff000000.toInt() else -1}
        val parsed=requireNotNull(DisplayReceipt.parse(decodeReceipt(raster,300,300),stamp))
        assertEquals(2,parsed.verified)
        assertEquals(9,parsed.median)
        assertEquals(70,parsed.strength)
        assertEquals(24,parsed.band)
        assertFalse(parsed.description().contains(payload))
        val blank=requireNotNull(DisplayReceipt.parse(DisplayReceipt.createAgent(emptyList(),null,"E",24,-90)))
        assertEquals(-1,blank.median)
        assertEquals(0,blank.strength)
        assertEquals(0,blank.band)
        assertEquals(0,blank.clock)
    }
    @Test fun excludesChangedAccessPoint() {
        val a=Spot(0,2412,-63.0,6,ap=1)
        assertNull(a.difference(a.copy(ap=2)))
        assertNull(a.difference(a.copy(ap=null)))
        assertEquals(0.0,a.difference(a)!!,0.0)
    }
    @Test fun displayBrowserFixture() {
        val png = System.getenv("SFL_TEST_WEB_QR") ?: return
        val file=File(png)
        val image=ImageIO.read(file)
        val w=image.width
        val h=image.height
        val decoded=decodeReceipt(image.getRGB(0,0,w,h,null,0,w),w,h)
        val raw=File(file.parentFile,file.nameWithoutExtension+".txt").readText().trim()
        assertEquals(raw,decoded)
        val result=requireNotNull(DisplayReceipt.parse(decoded,raw.split(':')[2].toLong()))
        assertEquals("W",result.source)
        assertEquals(3,result.verified)
    }
}

class DetailedReceiptTest {
    @Test fun cameraAndMicInventoryDistinguishesDeclarations() {
        assertEquals("declared",mediaState(false,true))
        assertEquals("unreadable",mediaState(null,true))
        assertEquals("missing",mediaState(false,false))
        assertEquals("detected",mediaState(true,false))
        val base=DisplayReceipt.createAgent(emptyList(),null,"W",24,-33)
        val facts=mapOf(Fact.Mic to "detected", Fact.Cameras to "declared", Fact.Front to "missing", Fact.Rear to "unreadable")
        val code=requireNotNull(DetailCode.encode(base,facts))
        assertTrue(code.startsWith("SFL4:"))
        assertEquals(facts,requireNotNull(DisplayReceipt.parse(code)).details)
        assertNull(DisplayReceipt.parse(code.replace("SFL4","SFL3")))
        assertTrue(requireNotNull(DisplayReceipt.parse(base)).details.isEmpty())
    }

    @Test fun unavailableAndMissingAreDifferent() {
        assertEquals(12, Fact.entries.count { it in Fact.Light..Fact.Humidity })
        assertEquals(0,hardwareStatus("0.00 lx"))
        assertEquals(1,hardwareStatus("missing"))
        for(state in listOf("no-data","declared","unreadable")) assertEquals(2,hardwareStatus(state))
    }

    @Test fun sensorResultsKeepUnitsAndLegacyCodesStayReadable() {
        val base=DisplayReceipt.createAgent(listOf(12),null,"W",24,-32)
        val values=mapOf(Fact.Light to "0.00 lx",Fact.Gravity to "missing",Fact.Proximity to "declared",
            Fact.Acceleration to "0.12, -1.00, 9.70 m/s²",Fact.Bluetooth to "off")
        val code=requireNotNull(DetailCode.encode(base,values))
        assertTrue(code.startsWith("SFL3:"))
        assertEquals(values,requireNotNull(DisplayReceipt.parse(code)).details)
        assertNull(DisplayReceipt.parse(code.replace("SFL3","SFL2")))
        assertEquals("已关闭",values.reportRows("zh").last().second)
        assertEquals("0.00 lx",values.reportRows("en").first().second)
    }

    @Test fun acDisplayWithoutBatteryDoesNotReportEmptyBattery() {
        assertEquals("none", batteryReading(false,0,100))
        assertEquals("无电池",mapOf(Fact.Power to "none").reportRows("zh").single().second)
        assertEquals("0%",batteryReading(true,0,100))
        assertEquals("50%",batteryReading(true,10,20))
        assertNull(batteryReading(true,-1,0))
    }

    @Test fun detailsStayLocalAndUseSameReplayProtection() {
        val base=DisplayReceipt.createAgent(listOf(31,44),null,"W",24,-28)
        val snapshot=mapOf(Fact.Model to "10K1",Fact.Screen to "1280×800 / 60 Hz",Fact.Samples to "31 / - / 44")
        val code=requireNotNull(DetailCode.encode(base,snapshot))
        val matrix=QRCodeWriter().encode(code, BarcodeFormat.QR_CODE,540,540)
        val raster=IntArray(540*540){if(matrix[it%540,it/540]) 0xff000000.toInt() else -1}
        val item=requireNotNull(DisplayReceipt.parse(decodeReceipt(raster,540,540)))
        assertEquals(snapshot,item.details)
        assertFalse(item.description().contains("10K1"))
        val history=ReceiptHistory()
        assertTrue(history.accept(item))
        assertFalse(history.accept(requireNotNull(DisplayReceipt.parse(base))))
        assertNull(DisplayReceipt.parse(code+"!"))
        assertNull(DisplayReceipt.parse(code.replace("SFL2:A","SFL2:W")))
        assertNull(DisplayReceipt.parse(code+"A".repeat(769)))
        assertNull(DisplayReceipt.parse(code,item.timestamp+600))
        assertNull(DisplayReceipt.parse(code.substringBeforeLast(':')+":AA"))
        assertTrue(requireNotNull(DisplayReceipt.parse(base)).details.isEmpty())
    }
}
