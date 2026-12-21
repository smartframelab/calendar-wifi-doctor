package com.smartframelab.wifidoctor

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.io.IOException

internal enum class Failure(val label: String) {
    TIMEOUT("timed out"), UNEXPECTED("unexpected"), SITE("HTTP errors"), UNAVAILABLE("unreachable")
}

internal data class Attempt(val ms: Int?, val failure: Failure? = null, val code: Int? = null, val elapsed:Int?=ms, val reason:String?=null) {
    init { require((ms == null) != (failure == null)) }
}

internal object ProbeResult {
    const val count = 6
    fun reportLine(stage:String, delivery:String, phone:String?):String =
        stage+"\n" + tr("Phone") + " · "+(phone ?: tr("No step check"))+"\n" + tr("Display") + " · "+delivery


    fun serviceURL(input:String) = runCatching {
        val uri=java.net.URI(input.trim())
        require(uri.scheme.equals("https",true) && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.fragment==null && uri.query==null)
        uri.toURL()
    }.getOrNull()

    fun transportError(error:Exception) = when(error) {
        is java.net.UnknownHostException -> tr("DNS failed")
        is javax.net.ssl.SSLException -> tr("TLS failed")
        is SocketTimeoutException -> tr("Timed out")
        is java.net.ConnectException -> tr("Connection refused")
        else -> tr("Connection failed")
    }

    fun measure(open: () -> HttpURLConnection): Attempt {
        val start = System.nanoTime()
        fun elapsed()=((System.nanoTime()-start)/1_000_000).toInt()
        try {
            val connection = open()
            try {
                connection.connectTimeout = 3000
                connection.readTimeout = 3000
                connection.useCaches = false
                connection.instanceFollowRedirects = false
                val code = connection.responseCode
                if (code >= 400) return Attempt(null, Failure.SITE, code,elapsed())
                if (code != 200 || !connection.inputStream.use { accepts(code, it) })
                    return Attempt(null, Failure.UNEXPECTED, code,elapsed())
                return Attempt(((System.nanoTime() - start) / 1_000_000).toInt(), code=code)
            } finally { connection.disconnect() }
        } catch (_: SocketTimeoutException) {
            return Attempt(null, Failure.TIMEOUT,elapsed=elapsed())
        } catch (e: IOException) {
            return Attempt(null, Failure.UNAVAILABLE,elapsed=elapsed(),reason=transportError(e))
        } catch (_: SecurityException) {
            return Attempt(null, Failure.UNAVAILABLE)
        }
    }

    fun summary(attempts: List<Attempt>): String = buildList {
        val times = attempts.mapNotNull { it.ms }
        add(if (Languages.english) "${times.size} of ${attempts.size} verified" else tr("Verified replies") + " · " + times.size + "/" + attempts.size)
        median(times)?.let { add(if (Languages.english) "$it ms median" else tr("Median response") + " · $it ms") }
        for (failure in Failure.entries) {
            val total = attempts.count { it.failure == failure }
            val label = if (total == 1 && failure == Failure.SITE) tr("HTTP error") else tr(failure.label)
            if (total > 0) add("$total $label")
        }
    }.joinToString(" · ")

    fun guidance(attempts: List<Attempt>): String = when {
        attempts.isEmpty() -> tr("Check how quickly this phone reaches SmartFrameLab over Wi-Fi.")
        attempts.any { it.failure == Failure.UNEXPECTED } -> tr("Open a browser to check for a Wi-Fi sign-in page, then retry.")
        attempts.any { it.failure == Failure.SITE } -> tr("The check returned an HTTP error. Try again later.")
        attempts.all { it.failure == Failure.TIMEOUT } -> tr("The check timed out. Try another website on this phone.")
        attempts.none { it.ms != null } -> tr("Try another website. SmartFrameLab may be unreachable.")
        attempts.any { it.failure != null } -> tr("Only verified replies count toward the median. Retry in the same spot.")
        else -> tr("All six requests reached SmartFrameLab from this phone.")
    }

    fun accepts(status: Int, stream: InputStream): Boolean {
        if (status != 200) return false
        val bytes = ByteArray(64)
        var size = 0
        while (size < bytes.size) {
            val count = stream.read(bytes, size, bytes.size - size)
            if (count <= 0) break
            size += count
        }
        return size in 1..63 && String(bytes, 0, size).trim() == "smartframelab-wifi-ok"
    }

    fun median(samples: List<Int?>): Int? {
        val sorted = samples.filterNotNull().sorted()
        if (sorted.isEmpty()) return null
        return (sorted[(sorted.size-1)/2] + sorted[sorted.size/2])/2
    }
}
