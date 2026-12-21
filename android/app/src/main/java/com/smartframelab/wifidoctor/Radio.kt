package com.smartframelab.wifidoctor

import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.os.Build

internal data class Radio(
    val mhz: Int,
    val dbm: Int?,
    val standard: String? = null,
    val security: String? = null,
    val tx: Int? = null,
    val rx: Int? = null
) {
    val channel: Int? get() = when {
        mhz == 2484 -> 14
        mhz == 5935 -> 2
        mhz in 2412..2472 && (mhz - 2407) % 5 == 0 -> (mhz - 2407) / 5
        mhz in 5160..5885 && mhz % 5 == 0 -> (mhz - 5000) / 5
        mhz in 5955..7115 && mhz % 5 == 0 -> (mhz - 5950) / 5
        else -> null
    }
    val band: String get() = when (mhz) {
        in 2400..2500 -> "2.4 GHz"
        in 4900..5895 -> "5 GHz"
        in 5925..7125 -> "6 GHz"
        else -> ""
    }
    val summary get() = listOfNotNull(
        mhz.takeIf { it > 0 }?.let { "$it MHz" },
        channel?.let { "Ch $it" }, dbm?.let { "$it dBm" }
    ).joinToString(" · ")

    companion object {
        fun read(info: WifiInfo?): Radio {
            if (info == null) return Radio(0, null)
            val standard = if (Build.VERSION.SDK_INT >= 30) when (info.wifiStandard) {
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5"
                ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6"
                ScanResult.WIFI_STANDARD_11AD -> "WiGig"
                ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
                else -> if (Build.VERSION.SDK_INT >= 33 && info.wifiStandard == ScanResult.WIFI_STANDARD_11BE) "Wi-Fi 7" else null
            } else null
            val security = if (Build.VERSION.SDK_INT >= 31) when (info.currentSecurityType) {
                WifiInfo.SECURITY_TYPE_OPEN -> "Open"
                WifiInfo.SECURITY_TYPE_OWE -> "Enhanced Open"
                WifiInfo.SECURITY_TYPE_WEP -> "WEP"
                WifiInfo.SECURITY_TYPE_PSK -> "WPA/WPA2 Personal"
                WifiInfo.SECURITY_TYPE_SAE -> "WPA3 Personal"
                WifiInfo.SECURITY_TYPE_EAP -> "Enterprise"
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA3 Enterprise"
                else -> null
            } else null
            return Radio(info.frequency, info.rssi.takeIf { it in -126..-1 }, standard, security,
                if (Build.VERSION.SDK_INT >= 29) info.txLinkSpeedMbps.takeIf { it > 0 } else null,
                if (Build.VERSION.SDK_INT >= 29) info.rxLinkSpeedMbps.takeIf { it > 0 } else null)
        }
    }
}

internal data class Reading(val time: Long, val dbm: Int?)
internal fun List<Reading>.appendReading(now: Long, dbm: Int?): List<Reading> =
    dropWhile { now - it.time >= 60_000 } + Reading(now, dbm)
