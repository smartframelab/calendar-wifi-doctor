package com.smartframelab.wifidoctor

import java.io.InputStream

internal object ProbeResult {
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
