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
