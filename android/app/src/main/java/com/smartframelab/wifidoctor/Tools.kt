package com.smartframelab.wifidoctor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

@Composable
internal fun Tools(d: Doctor) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    @Composable fun group(index:Int,title:String,hint:String,actions:List<Pair<String,String>>) {
        Panel {
            TextButton({expanded=if(expanded==index) -1 else index},Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface)
                    Text(hint,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if(expanded==index) "−" else "+",style=MaterialTheme.typography.headlineSmall)
            }
            if(expanded==index) {
                actions.forEach { (label,id) ->
                    TextButton({if(id=="Devices") d.go(Page.DEVICES) else d.sheet=id},Modifier.fillMaxWidth()) {
                        Text(label,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurface)
                        Text("›")
                    }
                }
                if(index==0) TextButton({d.go(Page.HOTSPOT)}) { Text(tr("Compare with a hotspot")) }
                if(index==2) NearbyLink(d)
            }
        }
    }
    DeviceShortcuts(d)
    group(0,uiText("Network checks|网络诊断|Diagnóstico de red|Netzwerkdiagnose|Ağ tanısı"),
        tr("Connection stability")+" · "+tr("API test"),listOf(
        tr("Network details") to "Network",tr("Service status") to "Health",tr("API test") to "Service",
        tr("Connection stability") to "Stability",tr("Nearby Wi-Fi") to "Environment",tr("Compare locations") to "Placement"))
    group(2,uiText("Device access|设备连接与维护|Acceso al dispositivo|Gerätezugriff|Cihaz erişimi"),
        uiText(wirelessTitle)+" · USB · Bluetooth",listOf(
        uiText(diagnosticTitle) to "Devices",tr("Bluetooth services") to "BLE"))
    SignalPanel(d)
}

@Composable internal fun ActiveSheet(d:Doctor) {
    ObserveUsb(d)
    val sheet=d.sheet
    WirelessKit(d) { d.sheet="" }
    if(sheet.startsWith("Wireless")) return
    else if (sheet == "ICS") IcsReader(d) { d.sheet="" }
    else if (sheet == "Receipt") ReceiptReader(d) { d.sheet="" }
    else if (sheet == "Health") ServiceHealth(d) { d.sheet="" }
    else if (sheet == "Stability") Stability(d) { d.sheet="" }
    else if (sheet == "USB" || sheet.startsWith("USB:")) UsbKit(d,sheet) { d.sheet="" }
    else if (sheet == "Display") DisplayReader(d) { d.sheet = "" }
    else if (sheet == "BLE") BluetoothCheck { d.sheet = "" }
    else if (sheet == "Placement") Placement(d) { d.sheet = "" }
    else if (sheet == "Environment") Environment(d) { d.sheet = "" }
    else if (sheet.isNotEmpty()) ToolSheet(d, sheet) { d.sheet = "" }
}

@Composable
private fun SignalPanel(d: Doctor) {
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val r = d.linkRadio
    var history by remember(d.routeGeneration, d.apGeneration, r.mhz) { mutableStateOf(emptyList<Reading>()) }
    var paused by remember(d.routeGeneration, d.apGeneration, r.mhz) { mutableStateOf(false) }
    LaunchedEffect(owner, paused, d.routeGeneration, d.apGeneration, r.mhz) {
        if (paused) return@LaunchedEffect
        owner?.lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            history = emptyList()
            while (true) {
                d.refresh()
                if (d.connected) history = history.appendReading(SystemClock.elapsedRealtime(), d.linkRadio.dbm)
                delay(2000)
            }
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Phone signal"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (d.connected) TextButton({ paused = !paused }) { Text(if (paused) tr("Restart") else tr("Pause")) }
        }
        if (!d.connected) {
            Text(tr("Connect to Wi-Fi to begin."))
            return@Panel
        }
        val values = history.mapNotNull { it.dbm }
        val current = history.lastOrNull()?.dbm
        ToolRow {
            Text(current?.let { "$it dBm" } ?: "—", Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(r.band.takeIf { it.isNotBlank() }, r.channel?.let { "Ch $it" }).joinToString(" · "))
        }
        if (values.isNotEmpty()) {
            val accent = MaterialTheme.colorScheme.primary
            val guide = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)
            Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                for (y in listOf(.2f, .5f, .8f)) drawLine(guide, Offset(0f, size.height*y), Offset(size.width, size.height*y))
                val end = history.last().time
                var previous: Offset? = null
                for (sample in history) {
                    val point = sample.dbm?.let {
                        Offset(size.width * (1f - (end - sample.time) / 60000f), size.height * (-it / 127f))
                    }
                    if (point != null) {
                        previous?.let { drawLine(accent, it, point, 2.dp.toPx(), StrokeCap.Round) }
                        drawCircle(accent, 2.dp.toPx(), point)
                    }
                    previous = point
                }
            }
            Text(tr("Last 60 s ·") + " " + tr("Low") + " ${values.min()} · " + tr("High") + " ${values.max()} dBm", style = MaterialTheme.typography.bodySmall)
        } else Text(tr("Waiting for a signal reading from Android."))
        if (paused) Text(tr("Chart paused. Restart clears the trace."))
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))
        listOf(tr("Wi-Fi standard") to r.standard, tr("Security") to r.security).forEach { (label, value) ->
            ToolRow {
                Text(label, Modifier.weight(1f))
                Text(value?.let(::tr) ?: tr("Unavailable"), fontWeight = FontWeight.Medium)
            }
        }
        Text(tr("Stand beside the display. A less negative reading means a stronger signal at this phone."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal const val exitDisplayLabel="Exit display diagnostics|退出日历端|Cerrar diagnóstico|Diagnose beenden|Tanıdan çık"

@Composable private fun DeviceShortcuts(d:Doctor) {
    val wireless=d.linked!=null
    val usb=d.usbDisplay!=null
    val labels=sections+"Portal diagnostics|认证诊断|Portal|Portaldiagnose|Portal tanısı"
    val icons=listOf(R.drawable.tool_display,R.drawable.tool_network,R.drawable.tool_apps,
        R.drawable.tool_terminal,R.drawable.tool_files,R.drawable.tool_portal)
    val colors=MaterialTheme.colorScheme
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(uiText("Device tools|设备工具|Herramientas|Gerätewerkzeuge|Cihaz araçları"),
                Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            TextButton({d.go(Page.DEVICES)}) {
                Text(when {
                    wireless -> uiText(wirelessTitle)+" ✓"
                    usb -> "USB ›"
                    else -> uiText("Connect device|连接设备|Conectar|Verbinden|Bağlan")+" ›"
                })
            }
        }
        if(!wireless) Text(if(usb) uiText("Authorize USB on the display to proceed.|请在日历上确认 USB 调试授权。|Autoriza USB.|USB am Display erlauben.|USB iznini onaylayın.")
            else uiText("Connect via wireless debugging or USB to use these tools.|连接无线调试或 USB 后即可使用。|Conecta por Wi-Fi o USB.|Über WLAN oder USB verbinden.|Wi-Fi veya USB ile bağlanın."),
            style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
        BoxWithConstraints {
            val count=when {
                maxWidth>=600.dp -> 6
                maxWidth>=270.dp -> 3
                else -> 2
            }
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf(5,4,3,0,1,2).chunked(count).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach { i ->
                            val route=toolRoute(i,wireless,usb)
                            Surface(onClick={route?.let {d.sheet=it}},enabled=route!=null,
                                modifier=Modifier.weight(1f),shape=androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                                color=colors.surfaceContainerLow) {
                                Column(Modifier.padding(horizontal=4.dp,vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Icon(androidx.compose.ui.res.painterResource(icons[i]),null,Modifier.size(24.dp),
                                        tint=if(route==null) colors.outline else colors.primary)
                                    Text(uiText(labels[i]),style=MaterialTheme.typography.labelLarge,
                                        textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                                        color=if(route==null) colors.onSurfaceVariant else colors.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
        val exit=toolRoute(6,wireless,usb)
        if(exit!=null) TextButton({d.sheet=exit}) { Text(uiText(exitDisplayLabel)) }
    }
    PortalHotspot(d)
}
