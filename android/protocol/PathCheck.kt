package com.smartframelab.wifidoctor

import android.net.Network
import kotlinx.coroutines.*
import okhttp3.*
import java.io.IOException
import java.net.*
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal val destinations = linkedMapOf(
    "SmartFrameLab" to "https://smartframelab.com/wifi-check.txt",
    "Apple" to "https://www.apple.com/",
    "Google" to "https://www.google.com/generate_204",
    "Amazon" to "https://www.amazon.com/",
    "Bing" to "https://www.bing.com/"
)

internal data class PathResult(val name:String, val stages:List<Long>, val status:Int?, val error:String?) {
    fun cell(i:Int) = when {
        i==3 && status!=null -> status.toString()
        i<stages.size -> stages[i].takeIf { it>=0 }?.toString() ?: "—"
        status!=null -> "—"
        i==stages.size -> "×"
        else -> "—"
    }
}

internal enum class Coverage(val label:String) {
    ALL("All five hosts replied|五个站点均有响应|Cinco sitios respondieron|Alle fünf Ziele antworten|Beş site yanıt verdi"),
    SOME("Partial access. Check the failed stages.|部分站点可达，请查看失败阶段。|Acceso parcial. Revisa los fallos.|Teilzugriff. Fehler prüfen.|Kısmi erişim. Hataları kontrol edin."),
    NONE("No HTTP replies. Check sign-in and retry.|没有 HTTP 响应，请检查联网登录后重试。|Sin respuesta HTTP. Comprueba el acceso.|Keine HTTP-Antwort. Anmeldung prüfen.|HTTP yanıtı yok. Oturumu kontrol edin.")
}
internal fun coverage(results:List<PathResult>) = when(results.count { it.status!=null }) {
    0 -> Coverage.NONE
    destinations.size -> Coverage.ALL
    else -> Coverage.SOME
}

// A fresh connection per host. Keep the system trust store and hostname checks.
internal fun failureLabel(e:IOException) = when {
    e is SocketTimeoutException -> "Timeout"
    e.message?.contains("reset",true)==true -> "Connection reset"
    e is UnknownHostException -> "DNS lookup failed"
    e is javax.net.ssl.SSLPeerUnverifiedException -> "Certificate mismatch"
    e is javax.net.ssl.SSLHandshakeException -> "TLS handshake failed"
    else -> e.javaClass.simpleName
}

private class Trace : EventListener() {
    private var start=System.nanoTime()
    private val times=mutableListOf<Long>()
    @Synchronized private fun record(index:Int) {
        if(times.size!=index) return
        val now=System.nanoTime()
        times.add((now-start)/1_000_000)
        start=now
    }
    override fun dnsStart(call:Call,domainName:String) { start=System.nanoTime() }
    override fun dnsEnd(call:Call,domainName:String,inetAddressList:List<InetAddress>) = record(0)
    @Synchronized override fun connectStart(call:Call,inetSocketAddress:InetSocketAddress,proxy:Proxy) {
        // A resolved endpoint can skip the DNS callback. Keep TCP and TLS in their own columns.
        if(times.isEmpty()) times.add(-1L)
        start=System.nanoTime()
    }
    override fun secureConnectStart(call:Call) = record(1)
    override fun secureConnectEnd(call:Call,handshake:Handshake?) = record(2)
    @Synchronized fun result(name:String,status:Int?,error:String?) = PathResult(name,times.toList(),status,error)
}

private suspend fun probe(route:Network,name:String,url:String):PathResult {
    val trace=Trace()
    val client=OkHttpClient.Builder().socketFactory(route.socketFactory)
        .dns(object:Dns { override fun lookup(hostname:String)=route.getAllByName(hostname).toList() })
        .eventListener(trace).retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false)
        .connectTimeout(4,TimeUnit.SECONDS).callTimeout(7,TimeUnit.SECONDS).build()
    val call=client.newCall(Request.Builder().url(url).head().header("Cache-Control","no-cache").build())
    return try {
        withTimeoutOrNull(8000) {
            suspendCancellableCoroutine<PathResult> { c ->
                c.invokeOnCancellation { call.cancel() }
                call.enqueue(object:Callback {
                    override fun onFailure(call:Call,e:IOException) {
                        c.resume(trace.result(name,null,failureLabel(e)))
                    }
                    override fun onResponse(call:Call,response:Response) {
                        response.use { c.resume(trace.result(name,it.code,null)) }
                    }
                })
            }
        } ?: trace.result(name,null,"Timeout")
    } finally {
        client.connectionPool.evictAll()
    }
}

internal suspend fun checkPaths(route:Network) = withContext(Dispatchers.IO) {
    destinations.map { (name,url) -> async {
        try { probe(route,name,url) }
        catch(e:CancellationException) { throw e }
        catch(e:Exception) { PathResult(name, emptyList(),null,e.javaClass.simpleName) }
    } }.awaitAll()
}
