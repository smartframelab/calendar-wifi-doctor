package com.smartframelab.wifidoctor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

internal const val checkIp="Check display · IP or photo|检查日历 · 输入 IP 或拍照|Pantalla · IP o foto|Display · IP oder Foto|Ekran · IP veya fotoğraf"
internal const val continueCheck="Continue diagnosis|继续诊断|Continuar diagnóstico|Diagnose fortsetzen|Tanıya devam et"
internal const val newTarget="Start with another display|更换设备并重新诊断|Cambiar de pantalla|Anderes Display prüfen|Başka ekranı kontrol et"

@Composable internal fun CurrentDisplay(d:Doctor) {
    Surface(onClick={d.go(Page.DEVICES)},shape=RoundedCornerShape(22.dp),color=MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(d.model?.getString("name") ?: d.linked?.model ?: if(d.evidence!=null) tr("My display") else tr("Choose display"))
                Text(d.linked?.let { "Android "+it.android } ?: d.evidence?.fields?.ip?.takeIf { it.isNotBlank() }
                    ?: uiText("Model optional · check by IP or photo|可不选型号，直接用 IP 或照片检查|Modelo opcional · IP o foto|Modell optional · IP oder Foto|Model isteğe bağlı · IP veya fotoğraf"),style=MaterialTheme.typography.bodySmall)
            }
            Text("›",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable internal fun JourneyPanel(d:Doctor) {
    if(d.paired || d.usbDisplay!=null || d.hasSaved) {
        Panel {
            ConnectionChoices(d)
        }
        if(d.paired) return
    }
    val item=d.evidence
    val next=nextStep(d.hosting,d.answers[0],d.answers[1],item!=null)
    Panel {
        if(item?.reply!=null) Text(item.observations(reportLanguage()).last())
        if(item?.latency!=null) Text("Ping · "+item.latency)
        when(next) {
            Next.ADDRESS -> {
                Heading(uiText("Find your display|先确认日历地址|Localiza la pantalla|Display finden|Ekranınızı bulun"))
                Button({d.sheet="Display"},Modifier.fillMaxWidth()) { Text(uiText(checkIp)) }
            }
            Next.HOTSPOT -> {
                Button({d.go(Page.HOTSPOT)},Modifier.fillMaxWidth()) {
                    Text(tr("Compare with a hotspot"))
                }
            }
            Next.REPORT -> Button({d.go(Page.REPORT)},Modifier.fillMaxWidth()) { Text(tr("Preview report")) }
        }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            if(!d.paired && !d.hasSaved && d.usbDisplay==null)
                TextButton({d.go(Page.DEVICES)}) { Text(uiText(diagnosticTitle)+" · "+uiText(wirelessTitle)+" / USB") }
            if(next==Next.ADDRESS) NearbyLink(d)
            if(next!=Next.HOTSPOT) TextButton({d.go(Page.HOTSPOT)}) { Text(tr("Compare with a hotspot")) }
        }
    }
}

@Composable internal fun DeviceActions(d:Doctor) {
    var reset by remember { mutableStateOf(false) }
    Panel {
        ConnectionChoices(d)
        if(d.linked==null) d.model?.let { Text(it.bands()); DetailLink(tr("View model details"),d.web) }
        if(d.linked==null) d.evidence?.fields?.ip?.takeIf { it.isNotEmpty() }?.let { Text("IPv4 · $it") }
        if(!d.paired) FilledTonalButton({d.sheet="Display"},Modifier.fillMaxWidth()) { Text(uiText(checkIp)) }
        if(!d.paired) FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            NearbyLink(d)
        }
        if(d.index>=0 || d.evidence!=null || d.paired || d.hasSaved || d.receipt!=null || d.answers.any { it!=0 })
            TextButton({reset=true}) { Text(uiText(newTarget)) }
    }
    if(reset) AlertDialog(onDismissRequest={reset=false},title={Text(uiText(newTarget))},
        text={Text(uiText("Disconnect and clear this diagnosis?|断开连接并清除此轮诊断结果？|¿Desconectar y borrar el diagnóstico?|Verbindung trennen und Diagnose löschen?|Bağlantı kesilip tanı temizlensin mi?"))},
        confirmButton={TextButton({d.resetDiagnosis();d.index=-1;reset=false}) { Text(uiText(newTarget)) }},
        dismissButton={TextButton({reset=false}) { Text(tr("Done")) }})
}

internal const val diagnoseLabel="Check display now|直接诊断日历|Diagnosticar pantalla|Display prüfen|Ekranı denetle"
internal const val agentUnavailable="Bundled Agent unavailable or invalid|内置安装包不可用或校验失败|Paquete no válido|Paket ungültig|Paket geçersiz"
internal fun WirelessInfo.actionLabel()=when {
    current -> "Reinstall Agent|重装 Agent|Reinstalar Agent|Agent neu installieren|Agent’ı tekrar yükle"
    installed==null -> "Install Agent|安装 Agent|Instalar Agent|Agent installieren|Agent yükle"
    else -> "Update Agent|更新 Agent|Actualizar Agent|Agent aktualisieren|Agent’ı güncelle"
}
@Composable internal fun DeviceReadings(device:WirelessInfo) {
    Heading(device.model+" · Android "+device.android)
    device.health?.lines(reportLanguage())?.forEach { Text(it) }
    Text(when {
        device.bundled==null -> uiText(agentUnavailable)
        device.current -> "Display Agent · "+device.version+" · "+uiText("Up to date|与内置版一致|Actualizado|Aktuell|Güncel")
        device.installed==null -> "Display Agent · "+uiText("Not installed|未安装|Sin instalar|Nicht installiert|Yüklü değil")
        device.canInstall -> "Display Agent · #"+device.installed+" → "+device.version
        else -> "Display Agent · #"+device.installed+" · "+uiText("Newer than bundled|高于内置版本|Más reciente|Neuere Version|Daha yeni")
    },style=MaterialTheme.typography.bodyMedium)
}

@Composable internal fun WirelessActions(d:Doctor) {
    val device=d.linked
    if(device!=null) {
        Button({d.sheet="Wireless"},Modifier.fillMaxWidth()) {
            Text(uiText("View diagnostics|查看诊断|Ver diagnóstico|Diagnose anzeigen|Tanıyı görüntüle"))
        }
    } else {
        Button({d.sheet="Wireless"},Modifier.fillMaxWidth(),enabled=!d.reconnecting) {
            Text(when {
                d.reconnecting -> uiText("Reconnecting…|正在重连…|Reconectando…|Verbinde…|Bağlanıyor…")
                d.paired -> uiText("Connect and check|连接并检查|Conectar y comprobar|Verbinden und prüfen|Bağlan ve kontrol et")
                d.hasSaved -> uiText("Reconnect display|重新连接设备|Reconectar pantalla|Erneut verbinden|Yeniden bağlan")
                else -> uiText("Pair display|配对设备|Vincular pantalla|Display koppeln|Ekranı eşleştir")
            })
        }
    }
}

private const val viewDevice="View diagnostics|查看诊断|Ver diagnóstico|Diagnose öffnen|Tanıyı aç"
private const val updateDevice="Update device|更新设备|Actualizar equipo|Gerät aktualisieren|Cihazı güncelle"

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ConnectionChoices(d:Doctor) {
    val usb=d.usbDisplay
    val linked=d.linked
    val first=usbFirst(linked!=null,usb!=null)
    var useUsb by remember(first,linked!=null) { mutableStateOf(first) }
    val order=listOf(first,!first)
    PrimaryTabRow(selectedTabIndex=order.indexOf(useUsb),containerColor=androidx.compose.ui.graphics.Color.Transparent) {
        order.forEach { isUsb ->
            val name=if(isUsb) "USB" else uiText(wirelessTitle)
            Tab(selected=useUsb==isUsb,onClick={useUsb=isUsb},text={
                Text(name+if(!isUsb && linked!=null) " ✓" else "")
            })
        }
    }
    if(useUsb) {
        Text(usb ?: uiText("Connect the display to this phone by USB.|请用数据线将日历直接连接到手机。|Conecta la pantalla al móvil por USB.|Display per USB mit dem Telefon verbinden.|Ekranı USB ile bağlayın."))
    }
    if(!useUsb && linked==null) {
        WirelessActions(d)
        return
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Button({d.sheet=if(useUsb) "USB" else "Wireless"},Modifier.weight(1f)) { Text(uiText(viewDevice)) }
        FilledTonalButton({d.sheet=if(useUsb) "USB:update" else "Wireless:update"},Modifier.weight(1f),
            enabled=if(useUsb) usb!=null else linked?.let { it.current || it.canInstall }==true) {
            Text(uiText(updateDevice))
        }
    }
}

internal fun directTool(route:String)=route.substringAfter(':',"").toIntOrNull() in 0..6

@Composable internal fun ToolHeading(route:String,name:String,close:()->Unit) {
    val label=sections.getOrNull(toolIndex(route)) ?: if(toolIndex(route)==6) exitDisplayLabel
        else "Portal diagnostics|认证诊断|Portal|Portaldiagnose|Portal tanısı"
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Heading(uiText(label))
            Text(name,style=MaterialTheme.typography.bodySmall)
        }
        TextButton(close) { Text(tr("Done")) }
    }
}

@Composable internal fun ConnectionCard(d:Doctor) {
    val device=d.linked
    val usb=device==null && !d.paired && d.usbDisplay!=null
    val name=if(usb) d.usbDisplay.orEmpty() else device?.model
        ?: d.savedName.takeIf { d.hasSaved && it.isNotBlank() }
        ?: d.wirelessTarget.ifBlank { tr("My display") }
    val status=when {
        usb -> "USB · "+uiText("Attached|已接入|Conectado|Angeschlossen|Takılı")
        device!=null -> "Wi-Fi · Android "+device.android+" · "+uiText("Connected|已连接|Conectado|Verbunden|Bağlı")
        d.reconnecting -> uiText("Reconnecting|正在重连|Reconectando|Verbinde erneut|Yeniden bağlanıyor")
        d.paired -> uiText("Paired · Connect|已配对 · 继续连接|Vinculado · Conectar|Gekoppelt · Verbinden|Eşlendi · Bağlan")
        else -> uiText("Saved · Connect|已记住 · 连接|Guardado · Conectar|Gespeichert · Verbinden|Kayıtlı · Bağlan")
    }
    Surface(onClick={d.sheet=if(usb) "USB" else "Wireless"},shape=RoundedCornerShape(24.dp),
        color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.tool_display),null,tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(name,style=MaterialTheme.typography.titleMedium)
                Text(status,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(d.paired) TextButton({d.disconnect()}) {Text(uiText("Disconnect|断开|Desconectar|Trennen|Kes"))}
            else Text("›",style=MaterialTheme.typography.titleLarge)
        }
    }
}
