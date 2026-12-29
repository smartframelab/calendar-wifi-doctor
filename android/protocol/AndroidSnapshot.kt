package com.smartframelab.wifidoctor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.net.*
import android.net.wifi.*
import android.os.*
import android.view.Display
import java.util.Locale
import java.util.TimeZone

internal data class AndroidSnapshot(
    val facts:Map<Fact,String> = emptyMap(),
    val local:List<Pair<String,String>> = emptyList()
)

@Suppress("DEPRECATION")
internal fun Context.deviceSnapshot(route: Network?): AndroidSnapshot {
    val manager = getSystemService(ConnectivityManager::class.java)
    val caps = manager.getNetworkCapabilities(route)
    val link = route?.let(manager::getLinkProperties)
    val wifi = if(caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true)
        runCatching { (if(Build.VERSION.SDK_INT>=31) caps.transportInfo as? WifiInfo else null)
            ?: applicationContext.getSystemService(WifiManager::class.java).connectionInfo }.getOrNull() else null
    val facts = linkedMapOf<Fact,String>()
    fun item(key:Fact, value:Any?) {
        val s=value?.toString()?.trim()?.take(48) ?: return
        if (s.isNotBlank() && !s.equals("unknown",true)) facts[key]=s
    }
    fun size(n:Long) = String.format(Locale.ROOT,"%.1f",n/1073741824.0)
    item(Fact.Maker,Build.MANUFACTURER)
    item(Fact.Brand,Build.BRAND)
    item(Fact.Model,Build.MODEL)
    item(Fact.Device,Build.DEVICE)
    item(Fact.OS,"${Build.VERSION.RELEASE} / ${Build.VERSION.SDK_INT}")
    item(Fact.Patch,Build.VERSION.SECURITY_PATCH)
    item(Fact.App,runCatching { packageManager.getPackageInfo(packageName,0).versionName }.getOrNull())
    item(Fact.Chip,if(Build.VERSION.SDK_INT>=31 && Build.SOC_MODEL!=Build.UNKNOWN) Build.SOC_MODEL else Build.HARDWARE)
    item(Fact.CPU,"${Runtime.getRuntime().availableProcessors()} / ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
    getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.let {
        item(Fact.Screen,"${it.physicalWidth}×${it.physicalHeight} / ${it.refreshRate.toInt()} Hz")
    }
    item(Fact.Density,"${resources.displayMetrics.densityDpi} dpi")
    val memory=ActivityManager.MemoryInfo()
    getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
    if(memory.totalMem>0) item(Fact.Memory,"${size(memory.availMem)} / ${size(memory.totalMem)} GiB")
    if(filesDir.totalSpace>0) item(Fact.Disk,"${size(filesDir.usableSpace)} / ${size(filesDir.totalSpace)} GiB")
    runCatching { registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()?.let { battery ->
        val present = battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT,true)
        val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)
        val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE,0)
        item(Fact.Power,batteryReading(present,level,scale))
        val source = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1)
        item(Fact.Supply,when(source) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            BatteryManager.BATTERY_PLUGGED_DOCK -> "Dock"
            0 -> if(present) "Battery" else null
            else -> null
        })
    }
    wifi?.let { w ->
        val f=w.frequency
        if(f>0) item(Fact.Frequency,"$f MHz")
        item(Fact.Channel,when(f) {
            2484 -> 14
            in 2412..2472 -> (f-2407)/5
            in 5005..5895 -> (f-5000)/5
            5935 -> 2
            in 5955..7115 -> (f-5950)/5
            else -> null
        })
        if(Build.VERSION.SDK_INT>=30) item(Fact.Standard,mapOf(1 to "802.11a/b/g",4 to "802.11n",5 to "802.11ac",6 to "802.11ax",7 to "802.11ad",8 to "802.11be")[w.wifiStandard])
        if(Build.VERSION.SDK_INT>=31) item(Fact.Security,mapOf(0 to "Open",1 to "WEP",2 to "WPA/WPA2 PSK",3 to "EAP",4 to "WPA3 SAE",5 to "WPA3 Enterprise 192",6 to "OWE",7 to "WAPI PSK",8 to "WAPI CERT",9 to "WPA3 Enterprise")[w.currentSecurityType])
        fun rate(key:Fact,n:Int){ if(n>0)item(key,"$n Mbps") }
        rate(Fact.Rate,w.linkSpeed)
        if(Build.VERSION.SDK_INT>=29){rate(Fact.Tx,w.txLinkSpeedMbps);rate(Fact.Rx,w.rxLinkSpeedMbps)}
    }
    link?.mtu?.takeIf{it>0}?.let {item(Fact.MTU,it)}
    caps?.let {
        item(Fact.Validated,if(it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 1 else 0)
        item(Fact.Metered,if(it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) 0 else 1)
        item(Fact.Portal,if(it.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) 1 else 0)
    }
    val local = buildList {
        add("Build|系统版本号|Compilación|Build|Derleme" to Build.DISPLAY)
        add("Time zone|时区|Zona horaria|Zeitzone|Saat dilimi" to TimeZone.getDefault().id)
        add("Uptime|运行时长|Tiempo activo|Laufzeit|Çalışma süresi" to android.text.format.DateUtils.formatElapsedTime(SystemClock.elapsedRealtime()/1000))
        add("Network|网络|Red|Netzwerk|Ağ" to when {
            caps==null -> "—"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            wifi!=null -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular|移动网络|Datos móviles|Mobilfunk|Mobil"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "—"
        })
        wifi?.rssi?.takeIf { it in -126..-1 }?.let {add("RSSI" to "$it dBm")}
        link?.interfaceName?.let {add("Interface|接口|Interfaz|Schnittstelle|Arayüz" to it)}
        link?.linkAddresses?.forEach { add("IP" to it.toString()) }
        link?.routes?.filter { it.isDefaultRoute }?.mapNotNull { it.gateway?.hostAddress }?.distinct()?.forEach {add("Gateway|网关|Puerta de enlace|Gateway|Ağ geçidi" to it)}
        link?.dnsServers?.forEach { add("DNS" to it.hostAddress.orEmpty()) }
        if(link!=null && Build.VERSION.SDK_INT>=28) add("Private DNS|私人 DNS|DNS privado|Privates DNS|Özel DNS" to if(link.isPrivateDnsActive) "On|开|Sí|An|Açık" else "Off|关|No|Aus|Kapalı")
    }
    val hardware = hardware()
    return AndroidSnapshot(hardware.facts + facts,local + hardware.local)
}
