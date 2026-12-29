package com.smartframelab.displayagent

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.*
import android.net.wifi.WifiManager
import android.os.*
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.smartframelab.wifidoctor.*
import java.util.Locale

internal typealias Details = List<Pair<String,String>>
internal data class PortalState(
    val device:DeviceInfo?, val network:Details, val system:Details,
    val sensors:Details, val bluetooth:Boolean?, val wifi:Boolean?, val summary:String
)

internal fun traffic(total:Long):String? = total.takeIf { it>=0 }?.let {
    "%.2f MiB".format(Locale.ROOT,it/1048576.0)
}

internal fun networkName(raw:String?):String? =
    raw?.removeSurrounding("\"")?.takeUnless { it.isBlank() || it=="<unknown ssid>" }

@Suppress("DEPRECATION","MissingPermission")
internal fun Context.portalState(lang:String,granted:Boolean,showName:Boolean):PortalState {
    val cm=getSystemService(ConnectivityManager::class.java)
    val wm=applicationContext.getSystemService(WifiManager::class.java)
    val active=cm.activeNetwork
    val caps=cm.getNetworkCapabilities(active)
    val wifi=runCatching { wm?.isWifiEnabled }.getOrNull()
    val bt=if(granted) runCatching { getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull() else null
    val network=if(caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true) active
        else cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true } ?: active
    val info=runCatching { deviceInfo(network) }.getOrNull()
    val link=network?.let { cm.getLinkProperties(it) }
    fun flag(value:Boolean)=if(value) "Yes|是|Sí|Ja|Evet".localized(lang) else "No|否|No|Nein|Hayır".localized(lang)
    fun kind(c:NetworkCapabilities?)=when {
        c==null -> "Offline|未连接|Sin conexión|Offline|Çevrimdışı".localized(lang)
        c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet|有线网络|Ethernet|Ethernet|Ethernet".localized(lang)
        c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile|移动网络|Móvil|Mobilfunk|Mobil".localized(lang)
        else -> "Other|其他|Otra|Andere|Diğer".localized(lang)
    }
    val summary=kind(caps)+when {
        caps==null -> ""
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ->
            " · "+"Sign in via Android Wi-Fi|请通过系统 Wi-Fi 通知认证|Accede por Wi-Fi|Über WLAN anmelden|Wi-Fi ile giriş yapın".localized(lang)
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ->
            " · "+"Internet validated|系统已验证联网|Internet validado|Internet bestätigt|İnternet doğrulandı".localized(lang)
        else -> " · "+"Internet unverified|系统尚未验证联网|Internet sin validar|Internet ungeprüft|İnternet doğrulanmadı".localized(lang)
    }
    fun rows(block:MutableList<Pair<String,String>>.()->Unit):Details=buildList(block)
    fun MutableList<Pair<String,String>>.read(key:String,get:()->Any?) {
        runCatching { get()?.toString()?.takeIf { it.isNotBlank() }?.let { add(key.localized(lang) to it) } }
    }
    val net=rows {
        read("Default route|默认网络|Red predeterminada|Standardnetz|Varsayılan ağ") { kind(caps) }
        read("Link details|下方连接详情|Detalles del enlace|Verbindungsdetails|Bağlantı bilgileri") { kind(cm.getNetworkCapabilities(network)) }
        if(showName && info?.transport=="W") read("SSID") {
            networkName(wm?.connectionInfo?.ssid) ?: "Hidden by Android|系统未提供，请检查定位开关|Oculto por Android|Von Android verborgen|Android gizledi".localized(lang)
        }
        read("5 GHz") { wm?.let { flag(it.is5GHzBandSupported) } }
        if(Build.VERSION.SDK_INT>=30) read("6 GHz") { wm?.let { flag(it.is6GHzBandSupported) } }
        if(Build.VERSION.SDK_INT>=29) read("WPA3 SAE") { wm?.let { flag(it.isWpa3SaeSupported) } }
        if(Build.VERSION.SDK_INT>=30) read("DHCP") { link?.dhcpServerAddress?.hostAddress }
        if(Build.VERSION.SDK_INT>=28) read("DNS · TLS") { link?.privateDnsServerName }
        read("Proxy|代理|Proxy|Proxy|Proxy") { link?.let { flag(it.httpProxy!=null) } }
        read("RX · all links since boot|开机以来所有接口接收|RX total desde inicio|RX gesamt seit Start|Açılıştan beri toplam RX") { traffic(TrafficStats.getTotalRxBytes()) }
        read("TX · all links since boot|开机以来所有接口发送|TX total desde inicio|TX gesamt seit Start|Açılıştan beri toplam TX") { traffic(TrafficStats.getTotalTxBytes()) }
    }
    val system=rows {
        val power=getSystemService(PowerManager::class.java)
        val audio=getSystemService(AudioManager::class.java)
        read("Board|主板|Placa|Platine|Anakart") { Build.BOARD }
        read("Hardware|硬件平台|Hardware|Hardware|Donanım") { Build.HARDWARE }
        read("Kernel|内核|Núcleo|Kernel|Çekirdek") { System.getProperty("os.version") }
        read("ABI") { Build.SUPPORTED_ABIS.joinToString() }
        read("Build ID|构建编号|Compilación ID|Build-ID|Derleme ID") { Build.ID }
        read("Power saver|省电模式|Ahorro de energía|Energiesparen|Güç tasarrufu") { flag(power.isPowerSaveMode) }
        if(Build.VERSION.SDK_INT>=29) read("Thermal status (0–6)|温控等级 (0–6)|Nivel térmico (0–6)|Thermostufe (0–6)|Isı durumu (0–6)") { power.currentThermalStatus }
        read("Brightness setting|亮度设置|Brillo|Helligkeit|Parlaklık") { Settings.System.getInt(contentResolver,Settings.System.SCREEN_BRIGHTNESS).toString()+" / 255" }
        read("Sleep timeout|休眠超时|Espera|Zeitlimit|Uyku süresi") { Settings.System.getInt(contentResolver,Settings.System.SCREEN_OFF_TIMEOUT).takeIf { it in 1 until Int.MAX_VALUE }?.let { "${it/1000} s" } }
        read("Automatic clock|自动校时|Hora automática|Automatische Zeit|Otomatik saat") { flag(Settings.Global.getInt(contentResolver,Settings.Global.AUTO_TIME)==1) }
        read("Media volume|媒体音量|Volumen|Medienlautstärke|Medya sesi") { "${audio.getStreamVolume(3)} / ${audio.getStreamMaxVolume(3)}" }
        read("Microphone muted|麦克风静音|Micrófono silenciado|Mikrofon stumm|Mikrofon sessiz") { flag(audio.isMicrophoneMute) }
        read("Audio inputs / outputs|音频输入 / 输出数量|Entradas / salidas|Eingänge / Ausgänge|Giriş / çıkış") { "${audio.getDevices(AudioManager.GET_DEVICES_INPUTS).size} / ${audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).size}" }
        read("USB host|USB 主机模式支持|Host USB|USB-Host|USB ana makine") { flag(packageManager.hasSystemFeature("android.hardware.usb.host")) }
    }
    val sensors=runCatching { getSystemService(SensorManager::class.java).getSensorList(Sensor.TYPE_ALL).map {
        it.name to "${it.vendor} · v${it.version} · ${it.power} mA"
    } }.getOrDefault(emptyList())
    return PortalState(info,net,system,sensors,bt,wifi,summary)
}

@Composable internal fun DetailRows(rows:Details) {
    SelectionContainer {
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            rows.forEach { (key,value) ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(key,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value,Modifier.weight(1.3f),textAlign=androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

@Composable internal fun PortalControls(state:PortalState?,lang:String,granted:Boolean) {
    val ctx=LocalContext.current
    var blocked by remember { mutableStateOf(false) }
    fun open(vararg actions:String) {
        blocked=!actions.any { action -> runCatching { ctx.startActivity(Intent(action)) }.isSuccess }
    }
    fun status(on:Boolean?)=when(on) {
        true -> " · "+"On|已开启|Activo|Ein|Açık".localized(lang)
        false -> " · "+"Off|已关闭|Inactivo|Aus|Kapalı".localized(lang)
        null -> ""
    }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            if(Build.VERSION.SDK_INT>=29) open(Settings.Panel.ACTION_WIFI,Settings.ACTION_WIFI_SETTINGS)
            else open(Settings.ACTION_WIFI_SETTINGS)
        }) { Text("Wi-Fi"+status(state?.wifi)) }
        OutlinedButton({ open(Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text("Bluetooth"+status(state?.bluetooth)) }
        if(granted && state?.bluetooth==false) {
            FilledTonalButton({ open(BluetoothAdapter.ACTION_REQUEST_ENABLE,Settings.ACTION_BLUETOOTH_SETTINGS) }) {
                Text("Enable Bluetooth|开启蓝牙|Activar Bluetooth|Bluetooth aktivieren|Bluetooth aç".localized(lang))
            }
        }
        TextButton({ open(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }) { Text("Location|定位|Ubicación|Standort|Konum".localized(lang)) }
        TextButton({ open(Settings.ACTION_DISPLAY_SETTINGS) }) { Text("Display|显示|Pantalla|Anzeige|Ekran".localized(lang)) }
    }
    if(blocked) Text("Unavailable on this device|设备未开放此入口|No disponible|Nicht verfügbar|Kullanılamıyor".localized(lang),color=MaterialTheme.colorScheme.error)
}

@Composable internal fun PortalDetails(state:PortalState,lang:String) {
    val info=state.device
    val facts=info?.snapshot?.facts.orEmpty()
    val local=info?.snapshot?.local.orEmpty()
    val netKeys=setOf("Interface","IP","Gateway","DNS","Private DNS","RSSI")
    val net=local.filter { it.first.substringBefore('|') in netKeys }
    @Composable fun section(title:String,rows:Details) {
        Text(title.localized(lang),style=MaterialTheme.typography.titleMedium)
        DetailRows(rows)
    }
    val band=when(info?.band) { 24 -> "2.4 GHz"; 5,6 -> "${info.band} GHz"; else -> null }
    section("Network|网络详情|Red|Netzwerk|Ağ",state.network+
        listOfNotNull(band?.let { "Band|频段|Banda|Band|Bant".localized(lang) to it })+
        net.map { it.first.localized(lang) to it.second.localized(lang) }+
        facts.filterKeys { it in Fact.Frequency..Fact.Security }.reportRows(lang))
    section("System|系统详情|Sistema|System|Sistem",
        facts.filterKeys { it<Fact.Frequency || it==Fact.Supply }.reportRows(lang)+
        local.filter { it.first.substringBefore('|') in setOf("Build","Time zone","Uptime") }
            .map { it.first.localized(lang) to it.second }+state.system)
    HardwarePanel(facts,lang)
    if(state.sensors.isNotEmpty()) section("Sensor drivers|传感器驱动|Sensores|Sensoren|Sensörler",state.sensors)
}
