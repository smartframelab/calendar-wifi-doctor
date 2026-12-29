package com.smartframelab.wifidoctor

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*

import android.net.Network
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal const val lanTitle="LAN services|局域网服务|Servicios locales|LAN-Dienste|Yerel hizmetler"
internal enum class SearchState(val title:String) {
    READY("Find a display on Wi-Fi"), SEARCHING("Listening for displays"),
    STOPPED("Search stopped"), CHANGED("Connection changed"),
    LIMITED("Search incomplete"), BLOCKED("Network access blocked"),
    EMPTY("No services found"), FOUND("Search complete");

    companion object {
        fun finished(status:Collection<String>, count:Int) = when {
            "Blocked" in status -> BLOCKED
            status.isEmpty() || status.any { it!="Listening" } -> LIMITED
            count>0 -> FOUND
            else -> EMPTY
        }
    }
}

// Resolve one selected advertisement. Never open advertised URLs.
internal class Nearby(private val context: Context) {
    private val manager=context.getSystemService(NsdManager::class.java)
    private val main=Handler(Looper.getMainLooper())
    private val listeners=mutableListOf<NsdManager.DiscoveryListener>()
    private val types=mapOf("HTTP" to "_http._tcp","HTTPS" to "_https._tcp","Cast" to "_googlecast._tcp","Device" to "_device-info._tcp","Android TV" to "_androidtvremote2._tcp")
    private val records=mutableMapOf<Pair<String,String>,NsdServiceInfo>()
    val addresses=mutableStateMapOf<Pair<String,String>,String>()
    var pending by mutableStateOf<Pair<String,String>?>(null)
        private set
    private var requestId=0
    @Suppress("DEPRECATION")
    fun resolve(label:String,name:String) {
        val key=label to name
        val record=records[key] ?: return
        if(pending!=null) return
        pending=key
        val id=++requestId
        fun finish(ip:String?) {
            main.post {
                if(id==requestId && pending==key && records[key]===record) {
                    pending=null
                    addresses[key]=ip ?: "—"
                }
            }
        }
        try {
            manager.resolveService(record,object:NsdManager.ResolveListener {
                override fun onResolveFailed(info:NsdServiceInfo,error:Int)=finish(null)
                override fun onServiceResolved(info:NsdServiceInfo) {
                    val addr=if(Build.VERSION.SDK_INT>=34) info.hostAddresses.firstOrNull { it is java.net.Inet4Address } else info.host
                    finish(addr?.takeIf { it.isSiteLocalAddress }?.hostAddress)
                }
            })
            main.postDelayed({ if(id==requestId && pending==key) finish(null) },8000)
        } catch(_:RuntimeException) { finish(null) }
    }
    private var ssdp: kotlinx.coroutines.Job? = null
    private var generation=0
    val labels get()=types.keys+"SSDP"
    val services=mutableStateMapOf<String,Set<String>>()
    val status=mutableStateMapOf<String,String>()
    val count get()=services.values.sumOf { it.size }
    var state by mutableStateOf(SearchState.READY)
        private set
    var seconds by mutableIntStateOf(0)
        private set
    val running get()=state==SearchState.SEARCHING
    private val tick=object:Runnable {
        override fun run() {
            if(!running) return
            seconds--
            if(seconds<=0) finish() else main.postDelayed(this,1000L)
        }
    }
    private fun finish() = stop(SearchState.finished(status.values,count))
    fun clear(changed:Boolean=false) {
        stop(if(changed && state!=SearchState.READY) SearchState.CHANGED else SearchState.READY)
        pending=null
        addresses.clear()
        records.clear()
        services.clear()
        status.clear()
        seconds=0
    }
    fun stop(reason:SearchState=SearchState.STOPPED) {
        generation++
        ssdp?.cancel()
        main.removeCallbacks(tick)
        state=reason
        listeners.forEach { listener -> runCatching { manager.stopServiceDiscovery(listener) } }
        listeners.clear()
        status.keys.toList().forEach { if(status[it] in listOf("Listening","Starting")) status[it]="Stopped" }
    }
    private fun checkFailure() {
        if(running && listeners.isEmpty() && ssdp?.isActive!=true) finish()
    }
    fun start(network:Network) {
        clear()
        state=SearchState.SEARCHING
        seconds=15
        val current=generation
        status["SSDP"]="Starting"
        ssdp=discoverRootDevices(network) { state,address ->
            main.post {
                if(current==generation && running) {
                    status["SSDP"]=state
                    if(address!=null) services["SSDP"]=services["SSDP"].orEmpty()+address
                }
            }
        }
        for((label,type) in types) {
            status[label]="Starting"
            val listener=object:NsdManager.DiscoveryListener {
                private fun update(block:()->Unit) {
                    main.post { if(this in listeners) block() }
                }
                override fun onDiscoveryStarted(type:String) = update { status[label]="Listening" }
                override fun onDiscoveryStopped(type:String) = update {
                    status[label]="Unavailable"
                    listeners.remove(this)
                    checkFailure()
                }
                override fun onStopDiscoveryFailed(type:String,error:Int) {}
                override fun onStartDiscoveryFailed(type:String,error:Int) = update {
                    listeners.remove(this)
                    status[label]="Unavailable"
                    checkFailure()
                }
                override fun onServiceFound(info:NsdServiceInfo) = update {
                    if(services[label].orEmpty().size<64) {
                        records.putIfAbsent(label to info.serviceName,info)
                        services[label]=services[label].orEmpty()+info.serviceName
                    }
                }
                override fun onServiceLost(info:NsdServiceInfo) = update {
                    val key=label to info.serviceName
                    records.remove(key)
                    addresses.remove(key)
                    if(pending==key) pending=null
                    services[label]=services[label].orEmpty()-info.serviceName
                }
            }
            listeners.add(listener)
            try {
                if(Build.VERSION.SDK_INT>=33) {
                    manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,network,context.mainExecutor,listener)
                } else {
                    manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener)
                }
            } catch(e:RuntimeException) {
                listeners.remove(listener)
                status[label]=if(e is SecurityException) "Blocked" else "Unavailable"
            }
        }
        checkFailure()
        if(running) main.postDelayed(tick,1000L)
    }
}

@Composable internal fun NearbyLink(d:Doctor, trigger: (@Composable (() -> Unit) -> Unit)? = null) {
    var visible by remember { mutableStateOf(false) }
    if(trigger==null) TextButton({visible=true}) { Text(uiText(lanTitle)) }
    else trigger {visible=true}
    var target by remember { mutableStateOf<String?>(null) }
    target?.let { DisplayReader(d,it) { target=null } }
    if(!visible) return
    val nearby=d.nearby
    val context=LocalContext.current
    DisposableEffect(nearby) { onDispose { nearby.clear() } }
    Dialog(onDismissRequest={visible=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=24.dp).widthIn(max=560.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text(uiText(lanTitle),Modifier.weight(1f).semantics { heading() },style=MaterialTheme.typography.titleLarge)
                    TextButton({visible=false}) { Text(tr("Done")) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=18.dp),
                    verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    val ready=d.connected && !d.portal && context.space(d.activeWifi())!=null
                    Text(d.status,color=MaterialTheme.colorScheme.primary)
                    Text(tr(nearby.state.title),Modifier.semantics { liveRegion=LiveRegionMode.Polite },style=MaterialTheme.typography.headlineMedium)
                    Text(when {
                        d.portal -> tr("Sign in to Wi-Fi before searching.")
                        !ready -> tr("Connect to the same Wi-Fi as your display.")
                        else -> uiText("15 s · DNS-SD + SSDP · Services can overlap.|15 秒 · DNS-SD 和 SSDP，同一设备可有多条服务。|15 s · Los servicios pueden coincidir.|15 s · Mehrere Dienste pro Gerät möglich.|15 sn · Hizmetler çakışabilir.")
                    })
                    if(nearby.running) {
                        LinearProgressIndicator(progress={1f-nearby.seconds/15f},modifier=Modifier.fillMaxWidth())
                        Text(tr("Seconds left") + " · " + nearby.seconds)
                    }
                    Button({ if(nearby.running) nearby.stop() else d.startDiscovery() },
                        Modifier.fillMaxWidth().heightIn(min=52.dp),enabled=ready || nearby.running) {
                        Text(when(nearby.state){
                            SearchState.READY -> tr("Start search")
                            SearchState.SEARCHING -> tr("Stop search")
                            else -> tr("Search again")
                        })
                    }
                    OutlinedButton({visible=false;target=""},Modifier.fillMaxWidth()) {
                        Text(uiText("Enter IP or read a photo|输入 IP 或识别设置照片|Introducir IP o leer foto|IP eingeben oder Foto lesen|IP gir veya fotoğrafı oku"))
                    }
                    if(!ready) TextButton({ context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }){ Text(tr("Open Wi-Fi settings")) }
                    if(nearby.state==SearchState.BLOCKED || nearby.state==SearchState.LIMITED) {
                        TextButton({context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+context.packageName)))}) { Text(tr("Check app permissions")) }
                    }
                    Text(tr("Services") + " · ${nearby.count}",style=MaterialTheme.typography.titleMedium)
                    nearby.labels.forEach { label ->
                        Text(label+" · "+tr(nearby.status[label] ?: "Ready"))
                        nearby.services[label].orEmpty().sorted().forEach { name ->
                            val key=label to name
                            val ip=if(label=="SSDP") name else nearby.addresses[key]
                            val local=ip!=null && context.space(d.activeWifi())?.local(ip)==true
                            TextButton({
                                if(local) { target=ip; visible=false }
                                else nearby.resolve(label,name)
                            },enabled=local || (label!="SSDP" && nearby.pending==null)) {
                                Text(name.take(90)+when {
                                    local -> (if(label=="SSDP") "" else " · $ip")+" →"
                                    nearby.pending==key -> " …"
                                    ip!=null -> " · —"
                                    else -> " · IPv4?"
                                })
                            }
                        }
                    }
                    Text(d.model?.getString("name") ?: tr("Check your display"),style=MaterialTheme.typography.titleMedium)
                    Text(if(nearby.count>0) "Check the IP on your display to confirm its identity.|请核对设备上显示的 IP 地址。|Comprueba la IP de la pantalla.|IP am Display prüfen.|Ekranın IP adresini kontrol edin.".localized(reportLanguage())
                        else uiText("Quiet devices may not appear. Check the IP on the home screen.|未广播的设备可能不显示。请回首页输入日历 IP。|Prueba la IP en Inicio.|IP auf der Startseite prüfen.|Ana sayfada IP’yi dene."))
                    TextButton({visible=false;d.go(Page.HOTSPOT)}){Text(tr("Compare with a hotspot"))}
                    Text(tr("Names stay here until you close this screen. They are excluded from reports."),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
