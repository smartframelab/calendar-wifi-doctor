package com.smartframelab.wifidoctor

import androidx.compose.material3.*
import androidx.compose.runtime.*



internal class ReceiptHistory {
    private val used = mutableMapOf<String, Long>()
    fun accept(item:DisplayReceipt, now: Long = System.currentTimeMillis()/1000):Boolean {
        used.entries.removeAll { now >= it.value+600 }
        if (!item.fresh(now) || used.containsKey(item.nonce)) return false
        used[item.nonce] = item.timestamp
        return true
    }
}

internal fun DisplayReceipt.description(showRadio:Boolean=false) = buildList {
    add(if(source=="A") tr("Imported result · Android display") else tr("Imported result · browser"))
    add(tr("Verified replies")+" · $verified/3")
    if(median>=0) add(tr("Median response")+" · $median ms")
    if (showRadio && transport!="U") add(listOfNotNull(when(transport) {
        "W" -> "Wi-Fi"
        "E" -> "Ethernet"
        else -> tr("Other connection")
    }, when(band) {
        24 -> "2.4 GHz"
        5,6 -> "$band GHz"
        else -> null
    }, if(strength>0) "-$strength dBm" else null).joinToString(" · "))
    add(when(clock) {
        1 -> tr("Clock within two minutes of server time.")
        2 -> tr("Time differs by over two minutes. Check automatic time.")
        else -> tr("Clock check unavailable.")
    })
    if (verified==0) add(tr("Try another site on the display before changing Wi-Fi."))
}.joinToString("\n")

internal fun placementSummary(spots:Map<Int, Spot>):String? {
    val first = spots[0] ?: return null
    val second = spots[1] ?: return null
    val delta = second.difference(first)
    return listOfNotNull(tr("Compare locations") + " · " + tr("Phone signal"),
        tr("Beside the router")+" · "+first.median+" dBm",
        tr("At the display")+" · "+second.median+" dBm",
        when {
            delta==null -> tr("The route, access point or channel changed. Repeat both measurements.")
            first.ap==null -> tr("Access point unknown. The phone may have switched mesh nodes.")
            else -> "Δ $delta dB"
        }).joinToString("\n")
}

@Composable
internal fun ResetButton(d:Doctor) {
    var confirm by remember { mutableStateOf(false) }
    TextButton({confirm=true}) { Text(tr("Clear diagnosis")) }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},
        title={Text(tr("Clear diagnosis"))},
        text={ Text("Clear results and forget the paired display? Saved phone history stays on this phone.|清除诊断结果并忘记已配对的设备？手机历史记录会保留。|¿Borrar resultados y olvidar la pantalla? Se conserva el historial del móvil.|Ergebnisse löschen und Display vergessen? Der Telefonverlauf bleibt erhalten.|Sonuçlar silinip ekran unutulsun mu? Telefon geçmişi korunur.".localized(reportLanguage())) },
        confirmButton={ TextButton({d.resetDiagnosis();confirm=false}) { Text(tr("Clear diagnosis")) } },
        dismissButton={ TextButton({confirm=false}) { Text(tr("Cancel")) } })
}
