package com.smartframelab.wifidoctor

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FileRequestTest {
    @Test fun scopedListingAndCategories() {
        val id="739673b4-1918-4beb-a45d-d3e31e462145"
        val items=listOf("image","video","folder","file").map { SharedItem(id,"家人 2026 $it",42,it) }
        val listing="SFL-FILES\n"+items.joinToString("\n"){it.row()}+"\nSFL-END"
        assertEquals(items.toSet(),fileList(listing).toSet())
        assertEquals("folder",fileList(listing).first().kind)
        assertTrue(runCatching { fileList("SFL-FILES") }.isFailure)
        assertTrue(runCatching { FileRequest.ListDir("../") }.isFailure)
        assertTrue(runCatching { fileName(fileToken("../secret")) }.isFailure)
    }

    @Test fun uploadNeverInstallsOrInterpolatesAName() {
        val tmp=File.createTempFile("test",".apk")
        try {
            tmp.writeText("fixture")
            val put=FileRequest.Put("root","family; 生日.apk",tmp)
            assertFalse(put.command.contains("family"))
            assertFalse(put.command.contains("install"))
            assertTrue(put.command.contains("head -c 7"))
            assertEquals("cmd package install -r -S 7",FileRequest.Install(tmp).command)
        } finally { tmp.delete() }
    }
}
