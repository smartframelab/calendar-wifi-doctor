package com.smartframelab.wifidoctor

import kotlin.math.abs

internal const val STABILITY_REQUESTS = 12

// No SSID, BSSID or address belongs in a reading or in a report.
internal data class StabilityPath(val epoch: Int, val route: Int, val ap: Int?, val mhz: Int) {
    fun sameRun(other: StabilityPath) = epoch == other.epoch && route == other.route
}

internal enum class ApObservation { SAME_CHANNEL_SWITCH, SWITCH, UNKNOWN, UNCHANGED }

internal data class StabilityStats(
    val unverified: Int,
    val longestGap: Int,
    val medianChange: Int?,
    val accessPoint: ApObservation,
    val channelChanged: Boolean
)

// Adjacent changes omit a pair if either reply was missing. These are HTTPS timings,
// including server time, rather than jitter or packet loss at the Wi-Fi interface.
internal fun stabilityStats(times: List<Int?>, path: List<StabilityPath>): StabilityStats? {
    if (times.size != STABILITY_REQUESTS || path.size != times.size * 2 ||
        path.any { !path.first().sameRun(it) }) return null
    var longest = 0
    var consecutive = 0
    for (time in times) {
        consecutive = if (time == null) consecutive + 1 else 0
        longest = maxOf(longest, consecutive)
    }
    val changes = times.zipWithNext { a, b -> if (a == null || b == null) null else abs(a - b) }
    val pairs = path.zipWithNext()
    val switched = pairs.filter { (a, b) -> a.ap != null && b.ap != null && a.ap != b.ap }
    val observation = when {
        switched.any { (a, b) -> a.mhz > 0 && a.mhz == b.mhz } -> ApObservation.SAME_CHANNEL_SWITCH
        switched.isNotEmpty() -> ApObservation.SWITCH
        path.any { it.ap == null } -> ApObservation.UNKNOWN
        else -> ApObservation.UNCHANGED
    }
    return StabilityStats(times.count { it == null }, longest, ProbeResult.median(changes),
        observation, path.map { it.mhz }.filter { it > 0 }.distinct().size > 1)
}
