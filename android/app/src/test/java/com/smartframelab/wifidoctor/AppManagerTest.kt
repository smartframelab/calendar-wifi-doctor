package com.smartframelab.wifidoctor

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AppManagerTest {
    private val app=InstalledApp(10,"com.example.reader · #12",false)
    private val line="package:com.example.reader versionCode:12\n"
    private val dir="package:/data/app/~~aB-1==/com.example.reader-xyz==/"
    @Test fun parseFiles() {
        assertEquals(2,parseApks(dir+"base.apk\n"+dir+"split_config.arm64.apk\nSFL_DONE").size)
        for(raw in listOf(dir+"base.apk",dir+"../base.apk\nSFL_DONE",dir+"base.apk;id\nSFL_DONE",
            dir+"split_config.apk\nSFL_DONE",dir+"base.apk\n"+dir+"base.apk\nSFL_DONE")) {
            assertTrue(runCatching { parseApks(raw) }.isFailure)
        }
    }
    @Test fun validateIdentifiers() {
        for(id in listOf("com.example;id","com.example\nfoo","android","com.smartframelab.displayagent","../com.example"))
            assertTrue(runCatching { PackageChange(0,id,AppChange.Uninstall) }.isFailure)
        assertTrue(runCatching { packageRows(line) }.isFailure)
        assertEquals(listOf(app.row),packageRows(line+"SFL_DONE"))
    }
    private class Fake: suspend (FileRequest)->String {
        var home="com.example.home/.Home"
        var keyboard="com.example.keys/.Keys"
        var user=10
        var installed=true
        var disabled=false
        var change=""
        var reject=false
        override suspend fun invoke(req:FileRequest):String=when(req) {
            is Profile -> user.toString()
            is Launcher -> home
            is Keyboard -> keyboard
            is PackageList -> (if(installed && (" -d " !in req.command || disabled))
                "package:com.example.reader versionCode:12\n" else "")+"SFL_DONE"
            is PackageChange -> {
                change=req.command
                if(reject) "Error" else if("uninstall" in change) {
                    installed=false
                    "Success"
                } else {
                    disabled="disable-user" in change
                    "Package com.example.reader new state: "+if(disabled) "disabled-user" else "enabled"
                }
            }
            else -> error("Unexpected request")
        }
    }
    @Test fun roundTrip()=runBlocking {
        val f=Fake()
        f.changeApp(app,AppChange.Disable)
        assertTrue(f.disabled)
        f.changeApp(app,AppChange.Enable)
        assertFalse(f.disabled)
        f.changeApp(app,AppChange.Uninstall)
        assertEquals("cmd package uninstall --user 10 com.example.reader",f.change)
        assertFalse(f.installed)
    }
    @Test fun protections()=runBlocking {
        for(f in listOf(Fake().apply { home=app.id+"/.Home" },Fake().apply { keyboard=app.id+"/.Keys" },
            Fake().apply { user=0 },Fake().apply { installed=false },Fake().apply { home="unknown" })) {
            assertTrue(runCatching { f.changeApp(app,AppChange.Uninstall) }.isFailure)
            assertEquals("",f.change)
        }
        val denied=Fake().apply { reject=true }
        assertTrue(runCatching { denied.changeApp(app,AppChange.Disable) }.isFailure)
    }
}
