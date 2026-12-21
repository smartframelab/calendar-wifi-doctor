package com.smartframelab.wifidoctor

internal data class BandFit(val title: String, val advice: String)

internal fun bandFit(profile: String, points: List<Observation>, now: Long): BandFit {
    val fresh = points.filter { it.recent(now) }
    if (fresh.isEmpty()) return BandFit("Refresh needed", "Check again beside the display.")
    val supported = when (profile) {
        "single", "listed24" -> setOf("2.4 GHz")
        "dual" -> setOf("2.4 GHz", "5 GHz")
        else -> return BandFit("Model bands unknown", "Check the exact model or hardware revision before changing router settings.")
    }
    val candidates = fresh.filter { it.radio.band in supported }
    if (candidates.isEmpty()) return when (profile) {
        "single" -> BandFit("2.4 GHz missing from this scan", "Check that the router offers 2.4 GHz under this name. Scan again near the display.")
        "listed24" -> BandFit("No confirmed match", "Only 2.4 GHz is documented. Check the exact variant before relying on another band.")
        else -> BandFit("No documented band seen", "Look for 2.4 or 5 GHz under this name and check again.")
    }
    val bands = candidates.map { it.radio.band }.distinct().sorted().joinToString(" + ")
    val advice = when {
        candidates.all { it.radio.security == "WPA3 Personal" } ->
            "Only WPA3 Personal appeared on matching bands. Check the display’s WPA3 support."
        candidates.all { it.radio.security == "Enterprise" } ->
            "Check whether the display supports enterprise sign-in."
        candidates.all { it.radio.security in setOf("Open", "WEP") } ->
            "Choose a protected home network before sending personal photos."
        else -> "Try setup here, then send a new photo or event to confirm delivery."
    }
    return BandFit("Band match · $bands", advice)
}
