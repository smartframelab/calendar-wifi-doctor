package com.smartframelab.wifidoctor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import java.net.Inet4Address
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

@Composable internal fun uiText(text:String)=text.localized(Languages.choice.takeUnless { it=="auto" }
    ?:LocalConfiguration.current.locales[0].language)

internal fun ipv4(s:String):Long? {
    val parts=s.split('.')
    if(parts.size!=4) return null
    return parts.fold(0L) { n,p ->
        val part=p.toIntOrNull() ?: return null
        if(part !in 0..255 || p!=part.toString()) return null
        n*256+part
    }
}

internal data class WifiSpace(val own:String,val prefix:Int,val gateway:String,val dns:Set<String>,val iface:String) {
    fun local(target:String):Boolean {
        val ip=ipv4(target) ?: return false
        val self=ipv4(own) ?: return false
        if(prefix !in 1..30 || ip==self || target==gateway) return false
        if(ip shr 24!=10L && ip shr 20!=0xac1L && ip shr 16!=0xc0a8L) return false
        val hosts=(1L shl (32-prefix))-1
        val start=self and hosts.inv()
        return ip>start && ip<start+hosts
    }
}

@Suppress("DEPRECATION")
internal fun ConnectivityManager.lan(network:Network?):Network? {
    val caps=getNetworkCapabilities(network ?: return null) ?: return null
    if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
    if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return network
    return allNetworks.singleOrNull { candidate ->
        val c=getNetworkCapabilities(candidate)
        c?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
}

internal fun Context.space(network:Network?):WifiSpace? {
    val manager=getSystemService(ConnectivityManager::class.java)
    val link=manager.getLinkProperties(manager.lan(network) ?: return null) ?: return null
    val address=link.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
    return WifiSpace(address.address.hostAddress ?: return null,address.prefixLength,
        link.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress.orEmpty(),
        link.dnsServers.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }.toSet(),
        link.interfaceName.orEmpty())
}

internal suspend fun echoDisplay(space:WifiSpace,ip:String):Pair<Boolean,String?> = withContext(Dispatchers.IO) {
    require(space.local(ip))
    // One ICMP echo on the selected Wi-Fi interface. No TCP fallback.
    val process=ProcessBuilder("/system/bin/ping","-I",space.own,"-c","1","-W","2",ip).start()
    try {
        check(process.waitFor(4,TimeUnit.SECONDS))
        when(process.exitValue()) {
            0 -> true to echoTime(process.inputStream.bufferedReader().readText())
            1 -> false to null
            else -> error("ICMP unavailable")
        }
    }
    finally { process.destroy() }
}

internal fun echoTime(output:String)=Regex("""time([=<])([0-9]{1,5}(?:[.,][0-9]{1,4})?)\s*ms""").find(output)?.let {
    (if(it.groupValues[1]=="<") "<" else "")+it.groupValues[2]+" ms"
}

internal data class ScreenEvidence(val fields:DisplayFields,val space:WifiSpace?,val reply:Boolean?=null,val latency:String?=null,val delivered:Boolean?=null) {
    fun observations(lang:String)=buildList {
        fun line(labels:String) = add(labels.localized(lang))
        if(fields.ip.isNotBlank() && space!=null) {
            when {
                fields.ip==space.own -> line("This is the phone address.|这是手机自身地址。|Es la IP del teléfono.|Adresse des Telefons.|Bu telefonun adresi.")
                fields.ip==space.gateway -> line("This is the gateway.|这是网关地址。|Es la puerta de enlace.|Adresse des Gateways.|Bu ağ geçidi.")
                space.local(fields.ip) -> line("Same private subnet|同一私有网段|Misma subred privada|Gleiches privates Subnetz|Aynı özel alt ağ")
                else -> line("Outside the usable local range|不在可检查的本地地址范围|Fuera del rango local|Außerhalb des lokalen Bereichs|Yerel aralık dışında")
            }
        }
        if(space!=null && fields.gateway.isNotEmpty() && space.gateway.isNotEmpty())
            line(if(fields.gateway==space.gateway) "Gateway matches|网关一致|Puerta de enlace igual|Gleiches Gateway|Aynı ağ geçidi"
                else "Different gateway|网关不同|Puerta distinta|Anderes Gateway|Farklı ağ geçidi")
        if(space!=null && fields.dns.isNotEmpty() && space.dns.isNotEmpty())
            line(if(fields.dns in space.dns) "DNS matches|DNS 一致|DNS igual|DNS gleich|DNS aynı"
                else "Different DNS can be normal|DNS 不同也可能正常|DNS distinto puede ser normal|Abweichendes DNS ist möglich|Farklı DNS normal olabilir")
        if(reply==true && latency!=null) add("Ping · $latency")
        if(delivered!=null) line(if(delivered) "You confirmed a new delivery.|你确认已收到新内容。|Confirmaste la entrega.|Empfang von dir bestätigt.|Teslimatı doğruladınız."
            else "Delivery pending. Check sync and account access too.|尚未收到，也请检查同步及账号权限。|Pendiente. Revisa la sincronización.|Ausstehend. Synchronisierung prüfen.|Bekliyor. Eşitlemeyi kontrol edin.")
        if(reply!=null) line(if(reply) "IP replied. Identity unconfirmed.|该地址有响应，设备身份仍需核对。|IP responde. Identidad sin confirmar.|IP antwortet. Identität offen.|IP yanıtladı. Kimlik belirsiz."
            else "No echo. The display may block ping.|未收到回应，设备可能禁用 ping。|Sin respuesta. Puede bloquear ping.|Keine Antwort. Ping eventuell blockiert.|Yanıt yok. Ping engellenebilir.")
    }
}

internal fun Doctor.compatibility():String = buildList {
    val profile=model?.optString("band")
    model?.let { add(it.getString("name")+" · "+it.bands()) }
    if(profile==null || profile=="unknown") add(tr("Model bands unknown"))
    else if(band=="6 GHz" || (profile in setOf("single","listed24") && band=="5 GHz"))
        add(tr("Check that the router offers 2.4 GHz under this name. Scan again near the display."))
    when(linkRadio.security) {
        "WPA3 Personal" -> add("Check WPA3 support.|请核对日历是否支持 WPA3。|Comprueba WPA3.|WPA3 prüfen.|WPA3 desteğini kontrol edin.".localized(Languages.choice.takeUnless { it=="auto" } ?: java.util.Locale.getDefault().language))
        "Enterprise","WPA3 Enterprise" -> add(tr("Check whether the display supports enterprise sign-in."))
        "Open","WEP" -> add(tr("Choose a protected home network before sending personal photos."))
    }
    add(tr("An address alone cannot confirm internet access. Send a new photo or event and check the display."))
}.joinToString("\n")

@Composable internal fun EvidencePanel(d:Doctor) {
    Panel {
        Heading(uiText("Measured on phone|手机实测|Medido en el teléfono|Telefonmessung|Telefon ölçümü"))
        TextLine(listOfNotNull(d.band,d.radio,d.linkRadio.security?.let(::tr),d.summary).filter { it.isNotBlank() }.joinToString(" · "))
        Heading(uiText("Display information|日历信息|Datos de pantalla|Displaydaten|Ekran bilgileri"))
        val item=d.evidence
        d.receipt?.let { r ->
            TextLine(r.description(true))
            val screenBand=when(r.band) { 24 -> "2.4 GHz"; 5,6 -> "${r.band} GHz"; else -> "" }
            if(d.band.isNotEmpty() && screenBand.isNotEmpty())
                TextLine(tr("Phone")+" · "+d.band+" / "+tr("Display")+" · "+screenBand)
        }
        if(item!=null) TextLine(uiText("Confirmed settings|已核对设置|Datos confirmados|Bestätigte Daten|Doğrulanan ayarlar")+" · "+
            listOf("IPv4",tr("Gateway"),"DNS").zip(item.fields.values()).filter { it.second.isNotEmpty() }.joinToString(" · ") { it.first })
        else if(d.receipt==null) TextLine(tr("Display untested"))
        item?.observations(reportLanguage())?.forEach { TextLine(it) }
        Heading(uiText("Interpretation|分析建议|Interpretación|Einschätzung|Yorum"))
        TextLine(d.compatibility())
    }
}
@Composable private fun TextLine(value:String) = androidx.compose.material3.Text(value)
