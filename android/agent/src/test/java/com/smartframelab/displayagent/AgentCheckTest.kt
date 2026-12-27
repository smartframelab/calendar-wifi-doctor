package com.smartframelab.displayagent

import com.smartframelab.wifidoctor.DisplayReceipt
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class AgentCheckTest {
    private val info=DeviceInfo("W",24,-60,"Asia/Shanghai",123456789)
    private fun client(responses:List<String>) = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val step = request.url.queryParameter("sample")!!.substringAfterLast('-').toInt()
        if(request.url.host!="smartframelab.com" || request.url.encodedPath!="/wifi-check.txt")
            throw IOException("Unexpected destination")
        val body=responses[step]
        if(body=="timeout") throw IOException("Unavailable")
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(if(body=="redirect") 302 else 200).message("Test")
            .body(body.toResponseBody()).build()
    }.build()

    @Test fun markerAndDataMinimization() = runBlocking {
        val answers=mutableListOf<Int>()
        val transfer=runChecks(client(listOf("Sign in", "smartframelab-wifi-ok\n","timeout")),{}){answers.add(it)}
        assertEquals(listOf(1,2,3),answers)
        val code=transfer.encode(info)
        val item=requireNotNull(DisplayReceipt.parse(code))
        assertEquals(1,item.verified)
        assertEquals(0,item.clock)
        assertFalse(code.contains(info.zone))
        assertFalse(code.contains(info.bytesFree.toString()))
        assertTrue(transfer.expiresAt-elapsedMillis() in 590000L..600000L)
    }

    @Test fun rejectsSignInRedirectAndOversize() = runBlocking {
        val transfer=runChecks(client(listOf("Login","redirect","smartframelab-wifi-ok"+" ".repeat(200))),{}){}
        val item=requireNotNull(DisplayReceipt.parse(transfer.encode(info)))
        assertEquals(0,item.verified)
        assertEquals(-1,item.median)
    }

    @Test fun routeChangeCancelsResult() = runBlocking {
        val connection=client(List(3){"smartframelab-wifi-ok"})
        var progress=0
        try {
            runChecks(connection,{if(progress==1)throw ChangedNetwork()}){progress=it}
            fail("Mixed routes")
        } catch(_:ChangedNetwork) { assertEquals(1,progress) }
        assertTrue(connection.dispatcher.executorService.isShutdown)
    }

    @Test fun cancellationReleasesClient() = runBlocking {
        val connection=client(List(3){"smartframelab-wifi-ok"})
        val started=CompletableDeferred<Unit>()
        val job=launch { runChecks(connection,{}) { started.complete(Unit);awaitCancellation() } }
        withTimeout(3000) { started.await() }
        job.cancelAndJoin()
        assertTrue(connection.dispatcher.executorService.isShutdown)
    }

    @Test fun liveMarkerWhenRequested() = runBlocking {
        if(System.getenv("SFL_LIVE_CHECK")=="1") {
            val connection=OkHttpClient.Builder().callTimeout(5,TimeUnit.SECONDS)
                .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
            val transfer=runChecks(connection,{}){}
            val item=requireNotNull(DisplayReceipt.parse(transfer.encode(info)))
            println("Host JVM · verified " + item.verified + "/3 · clock " + item.clock)
            assertEquals(3,item.verified)
        }
    }
}
