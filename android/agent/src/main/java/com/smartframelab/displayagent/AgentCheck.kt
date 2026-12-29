package com.smartframelab.displayagent

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.smartframelab.wifidoctor.*
import java.io.IOException
import java.net.InetAddress
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal data class DeviceInfo(
    val transport: String,
    val band: Int,
    val dbm: Int?,
    val zone: String,
    val bytesFree: Long?,
    val snapshot: AndroidSnapshot = AndroidSnapshot()
)

@Suppress("DEPRECATION")
internal fun Context.deviceInfo(network: Network?): DeviceInfo {
    val caps = network?.let { getSystemService(ConnectivityManager::class.java)?.getNetworkCapabilities(it) }
    val transport = when {
        caps == null -> "U"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "O"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "W"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "E"
        else -> "O"
    }
    val info = if (transport == "W") runCatching {
        if (Build.VERSION.SDK_INT >= 31) caps?.transportInfo as? WifiInfo
        else applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo
    }.getOrNull() else null
    val band = when (info?.frequency ?: 0) {
        in 2400..2500 -> 24
        in 4900..5924 -> 5
        in 5925..7125 -> 6
        else -> 0
    }
    return DeviceInfo(transport, band, info?.rssi?.takeIf { it in -126..-1 },
        TimeZone.getDefault().id, runCatching { filesDir.usableSpace }.getOrNull(), deviceSnapshot(network))
}

internal fun elapsedMillis() = System.nanoTime()/1_000_000L

internal class ChangedNetwork : Exception()

internal class Receipt(
    val device: DeviceInfo,
    val times: List<Int?>,
    val code: String,
    val bitmap: Bitmap?,
    val expiresAt: Long,
    val extended: Pair<String,Bitmap>? = null
)

internal class Sample(val ms: Int, val date: Long?)

internal suspend fun OkHttpClient.sample(index: Int): Sample? = suspendCancellableCoroutine { result ->
    val request = Request.Builder()
        .url("https://smartframelab.com/wifi-check.txt?sample=" + System.currentTimeMillis() + "-" + index)
        .header("Cache-Control", "no-store")
        .build()
    val call = newCall(request)
    result.invokeOnCancellation { call.cancel() }
    val start = elapsedMillis()
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = result.resume(null)

        override fun onResponse(call: Call, response: Response) {
            val sample = try {
                response.use {
                    val source = it.body?.source()
                    if (it.code != 200 || source == null || source.request(64) ||
                        source.readUtf8().trim() != "smartframelab-wifi-ok") null
                    else Sample((elapsedMillis() - start).toInt(), it.headers.getDate("Date")?.time?.div(1000))
                }
            } catch (_: IOException) { null }
            result.resume(sample)
        }
    })
}

private fun qr(code: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 540, 540)
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix[i % matrix.width, i / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}.getOrNull()

internal suspend fun checkDisplay(
    context: Context,
    manager: ConnectivityManager,
    network: Network,
    onProgress: (Int) -> Unit
): Receipt = withContext(Dispatchers.IO) {
    // Network-scoped DNS and sockets keep the three replies on one Android route.
    val client = OkHttpClient.Builder()
        .socketFactory(network.socketFactory)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = network.getAllByName(hostname).toList()
        })
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()
    suspend fun verifyRoute() {
        currentCoroutineContext().ensureActive()
        if (manager.activeNetwork != network) throw ChangedNetwork()
    }
    val transfer = runChecks(client, ::verifyRoute) { step ->
        withContext(Dispatchers.Main.immediate) { onProgress(step) }
    }
    val device = context.deviceInfo(network)
    val readings = context.readSensors()
    verifyRoute()
    val info = device.copy(snapshot = device.snapshot.copy(facts = device.snapshot.facts + readings))
    val code = transfer.encode(info)
    val details = info.snapshot.facts + (Fact.Samples to transfer.times.joinToString(" / ") { it?.toString() ?: "-" })
    val extended = DetailCode.encode(code,details)?.let { payload -> qr(payload)?.let { payload to it } }
    val result = Receipt(info, transfer.times, code, qr(code), transfer.expiresAt, extended)
    verifyRoute()
    result
}

internal data class Transfer(val times: List<Int?>, val date: Long?, val expiresAt: Long) {
    fun encode(info: DeviceInfo) = DisplayReceipt.createAgent(
        times.filterNotNull(), date, info.transport, info.band, info.dbm
    )
}

// Always close sockets off the UI thread, including when a check is cancelled.
internal suspend fun runChecks(
    client: OkHttpClient,
    verifyRoute: suspend () -> Unit,
    onProgress: suspend (Int) -> Unit
): Transfer = withContext(Dispatchers.IO) {
    val times = mutableListOf<Int?>()
    var date: Long? = null
    var datedReplyAt: Long? = null
    try {
        repeat(3) { index ->
            verifyRoute()
            val sample = withTimeoutOrNull(5_000L) { client.sample(index) }
            verifyRoute()
            times.add(sample?.ms)
            sample?.date?.let {
                date = it
                datedReplyAt = elapsedMillis()
            }
            onProgress(index + 1)
        }
    } finally {
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }
    verifyRoute()
    Transfer(times.toList(),date,(datedReplyAt ?: elapsedMillis())+TimeUnit.MINUTES.toMillis(10))
}
