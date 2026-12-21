package com.smartframelab.wifidoctor

import android.net.Network
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*

internal enum class Phase { DNS, TCP, TLS, HTTP }

internal class PhaseClock(private val now: () -> Long = System::nanoTime) {
    var proxy = false
    private val origin = now()
    private var since = origin
    private var active: Phase? = null
    private val results = mutableMapOf<Phase, String>()

    private fun duration(from: Long): String {
        val ms = (now() - from) / 1_000_000
        return if (ms == 0L) "<1 ms" else "$ms ms"
    }

    fun begin(phase: Phase) {
        active = phase
        since = now()
    }

    fun end(phase: Phase) {
        if (active == phase) {
            results[phase] = duration(since)
            active = null
        }
    }

    fun report(status: String, failed: Boolean = false): String {
        val problem = active.takeIf { failed }
        return buildString {
            appendLine(if (Languages.english) "$status · ${duration(origin)} total" else "$status · " + tr("Total") + " " + duration(origin))
            for (phase in Phase.entries) {
                val value = when (phase) {
                    problem -> tr("Failed after") + " " + duration(since)
                    else -> results[phase] ?: if (problem != null && phase > problem) tr("Skipped") else tr("Not measured")
                }
                appendLine("$phase · $value")
            }
            if (proxy) appendLine(tr("Proxy route · TCP includes the proxy connection."))
            append(when (problem) {
                Phase.DNS -> tr("Check the hostname and the phone’s DNS settings.")
                Phase.TCP -> tr("Check whether the service accepts connections on this network.")
                Phase.TLS -> tr("Check the phone’s clock and the site’s certificate.")
                Phase.HTTP -> tr("The secure connection opened. No complete response headers arrived.")
                null -> if (failed) tr("Check the address and retry.") else tr("HTTP measures the wait through response headers.")
            })
        }
    }
}

private class TraceEvents(val clock: PhaseClock) : EventListener() {
    override fun dnsStart(call: Call, domainName: String) = clock.begin(Phase.DNS)
    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) = clock.end(Phase.DNS)
    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        clock.proxy = proxy.type() != Proxy.Type.DIRECT
        clock.begin(Phase.TCP)
    }
    override fun secureConnectStart(call: Call) {
        clock.end(Phase.TCP)
        clock.begin(Phase.TLS)
    }
    override fun secureConnectEnd(call: Call, handshake: Handshake?) = clock.end(Phase.TLS)
    override fun requestHeadersStart(call: Call) = clock.begin(Phase.HTTP)
    override fun responseHeadersEnd(call: Call, response: Response) = clock.end(Phase.HTTP)
}

internal suspend fun traceService(route: Network, url: URL): String {
    val request = Request.Builder().url(url).build()
    val clock = PhaseClock()
    // A separate pool keeps setup phases visible and prevents reuse across Wi-Fi paths.
    val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .socketFactory(route.socketFactory)
        .dns(object : Dns {
            override fun lookup(hostname: String) = route.getAllByName(hostname).toList()
        })
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false)
        .eventListener(TraceEvents(clock)).build()
    return suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resume(clock.report(if (call.isCanceled()) tr("Interrupted or timed out") else ProbeResult.transportError(e), true))
            }
            override fun onResponse(call: Call, response: Response) {
                val summary = response.use {
                    val type = it.header("Content-Type")?.substringBefore(';') ?: tr("No content type")
                    clock.report("HTTP ${it.code} · $type")
                }
                continuation.resume(summary)
            }
        })
    }
}
