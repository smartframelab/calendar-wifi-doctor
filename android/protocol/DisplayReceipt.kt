package com.smartframelab.wifidoctor

import java.util.UUID
import kotlin.math.abs

/** Short, untrusted observations. No device identifiers, account tokens or executable fields. */
internal class DisplayReceipt private constructor(
    val source: String, val timestamp: Long, val verified: Int, val median: Int,
    val clock: Int, val transport: String, val band: Int, val strength: Int, val nonce: String,
    val details: Map<Fact,String>
) {
    fun fresh(now: Long = System.currentTimeMillis() / 1000) = now - timestamp in -60L..599L

    companion object {
        private val format = Regex("SFL1:([WA]):([1-9][0-9]{9}):([0-3]):(-1|0|[1-9][0-9]{0,4}):([012]):([WEOU]):(0|24|5|6):(0|[1-9][0-9]{0,2}):([A-F0-9]{8})")
        fun parse(text: String, now: Long = System.currentTimeMillis() / 1000): DisplayReceipt? {
            if (text.length > DetailCode.MAX) return null
            val raw = text.trim()
            val version = (2..4).firstOrNull { raw.startsWith("SFL$it:A:") } ?: 1
            val extended = version > 1
            val details = if (extended) DetailCode.decode(raw.substringAfterLast(':'),version) ?: return null else emptyMap()
            val base = if (extended) "SFL1"+raw.substringBeforeLast(':').drop(4) else raw
            val p = format.matchEntire(base)?.groupValues ?: return null
            val r = DisplayReceipt(p[1],p[2].toLong(),p[3].toInt(),p[4].toInt(),p[5].toInt(),p[6],p[7].toInt(),p[8].toInt(),p[9],details)
            if (!r.fresh(now) || (r.verified == 0) != (r.median == -1) || r.strength > 126) return null
            if (r.verified == 0 && r.clock != 0 || r.source == "W" && r.transport != "U") return null
            if (r.transport != "W" && (r.strength != 0 || r.band != 0)) return null
            return r
        }

        fun createAgent(times:List<Int>, serverSeconds:Long?, transport:String, band:Int, dbm:Int?):String {
            require(times.size <= 3 && times.all { it in 0..99999 })
            val sorted = times.sorted()
            val n = sorted.size
            val median = if(n == 0) -1 else (sorted[(n-1)/2] + sorted[n/2] + 1)/2
            val now = System.currentTimeMillis()/1000
            val date = serverSeconds?.takeIf { n>0 && it in 1000000000L..9999999999L }
            val clock = if (date == null) 0 else if (abs(now-date)>120) 2 else 1
            val link = transport.takeIf { it in listOf("W","E","O") } ?: "U"
            val signal = dbm?.takeIf { link=="W" && it in -126..-1 }?.let { -it } ?: 0
            val wifiBand = band.takeIf { link=="W" && it in listOf(24,5,6) } ?: 0
            return listOf("SFL1","A",date ?: now,n,median,clock,link,wifiBand,signal,
                UUID.randomUUID().toString().take(8).uppercase()).joinToString(":")
        }
    }
}
