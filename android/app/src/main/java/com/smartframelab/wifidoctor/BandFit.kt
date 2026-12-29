package com.smartframelab.wifidoctor

internal data class BandFit(val title: String, val advice: String)

internal fun bandFit(profile: String, points: List<Observation>, now: Long): BandFit {
    val fresh = points.filter { it.recent(now) }
    if (fresh.isEmpty()) return BandFit(tr("Refresh needed"), tr("Check again beside the display."))
    val supported = when (profile) {
        "single", "listed24" -> setOf("2.4 GHz")
        "dual" -> setOf("2.4 GHz", "5 GHz")
        else -> return BandFit(tr("Model bands unknown"), tr("Check the exact model or hardware revision before changing router settings."))
    }
    val candidates = fresh.filter { it.radio.band in supported }
    if (candidates.isEmpty()) return when (profile) {
        "single" -> BandFit(tr("2.4 GHz missing from this scan"), tr("Check that the router offers 2.4 GHz under this name. Scan again near the display."))
        "listed24" -> BandFit(tr("No confirmed match"), tr("Only 2.4 GHz is documented. Check the exact variant before relying on another band."))
        else -> BandFit(tr("No documented band seen"), tr("Look for 2.4 or 5 GHz under this name and check again."))
    }
    val bands = candidates.map { it.radio.band }.distinct().sorted().joinToString(" + ")
    val advice = when {
        candidates.all { it.radio.security == "WPA3 Personal" } ->
            tr("Only WPA3 Personal appeared on matching bands. Check the display’s WPA3 support.")
        candidates.all { it.radio.security == "Enterprise" } ->
            tr("Check whether the display supports enterprise sign-in.")
        candidates.all { it.radio.security in setOf("Open", "WEP") } ->
            tr("Choose a protected home network before sending personal photos.")
        else -> "Try connecting the display here.|在这里尝试连接设备。|Conecta la pantalla aquí.|Display hier verbinden.|Ekranı burada bağlayın.".localized(Languages.choice.takeUnless { it=="auto" } ?: java.util.Locale.getDefault().language)
    }
    return BandFit(tr("Band match") + " · $bands", advice)
}
