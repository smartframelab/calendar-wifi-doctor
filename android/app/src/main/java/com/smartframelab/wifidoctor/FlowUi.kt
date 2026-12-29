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
            if(d.linked!=null) {
                TextButton({d.go(Page.REPORT)}) { Text(tr("Preview report")) }
                TextButton({d.go(Page.HOTSPOT)}) { Text(tr("Compare with a hotspot")) }
            }
        }
        if(d.paired) return
    }
    val item=d.evidence
    val next=nextStep(d.hosting,d.task==2,d.answers[0],d.answers[1],item!=null,item?.delivered ?: d.previousDelivery)
    Panel {
        Text(uiText("What needs checking?|想检查什么？|¿Qué quieres comprobar?|Was prüfen?|Neyi kontrol edelim?"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf(tr("Calendar event"),tr("New photo"),tr("First activation")).forEachIndexed { i,label ->
                FilterChip(d.task==i,{d.chooseTask(i)},{Text(label)},border=null,shape=RoundedCornerShape(20.dp))
            }
        }
        d.previousDelivery?.let { Text(uiText(previousLabel(it))) }
        if(item?.reply!=null) Text(item.observations(reportLanguage()).last())
        if(item?.latency!=null) Text("Ping · "+item.latency)
        if(item?.delivered!=null) Text(if(item.delivered) uiText("Delivery confirmed|已确认送达|Entrega confirmada|Empfang bestätigt|Teslimat doğrulandı")
            else uiText("Delivery pending|尚未收到新内容|Entrega pendiente|Empfang ausstehend|Teslimat bekleniyor"))
        when(next) {
            Next.ADDRESS -> {
                Heading(uiText("Find your display|先确认日历地址|Localiza la pantalla|Display finden|Ekranınızı bulun"))
                Button({d.sheet="Display"},Modifier.fillMaxWidth()) { Text(uiText(checkIp)) }
            }
            Next.DELIVERY -> {
                DeliveryActions(d)
                TextButton({d.sheet="Display"}) { Text(uiText(checkIp)) }
            }
            Next.HOTSPOT -> {
                if(d.task==2) Text(tr("Try setup once per network. Stop as soon as the display activates."))
                Button({d.go(Page.HOTSPOT)},Modifier.fillMaxWidth()) {
                    Text(if(d.task==2 && !d.hosting && d.answers[0]==0) tr("Home Wi-Fi") else tr("Compare with a hotspot"))
                }
            }
            Next.REPORT -> Button({d.go(Page.REPORT)},Modifier.fillMaxWidth()) { Text(tr("Preview report")) }
        }
        if(item?.delivered!=null) TextButton({ d.sheet="Display" }) { Text(uiText("Edit result|修改送达记录|Editar resultado|Ergebnis ändern|Sonucu düzenle")) }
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
        d.model?.let { Text(it.bands()); DetailLink(tr("View model details"),d.web) }
        d.evidence?.fields?.ip?.takeIf { it.isNotEmpty() }?.let { Text("IPv4 · $it") }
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

internal fun previousLabel(delivered:Boolean)=if(delivered)
    "Previous network · received|上次网络 · 已收到|Red anterior · recibido|Vorheriges Netz · erhalten|Önceki ağ · alındı"
    else "Previous network · pending|上次网络 · 尚未收到|Red anterior · pendiente|Vorheriges Netz · ausstehend|Önceki ağ · bekliyor"

@Composable internal fun DeliveryActions(d:Doctor,enabled:Boolean=true) {
    if(d.task==2) return
    Text(if(d.task==0) uiText("Send a new event from another network. Did it arrive?|从另一个网络新建一条日程，日历收到了吗？|Envía un evento desde otra red. ¿Llegó?|Neuer Termin aus anderem Netz angekommen?|Başka ağdan yeni etkinlik geldi mi?")
        else uiText("Send a photo from another network. Did it arrive?|从另一个网络发一张照片，日历收到了吗？|Envía una foto desde otra red. ¿Llegó?|Neues Foto aus anderem Netz angekommen?|Başka ağdan yeni fotoğraf geldi mi?"))
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        listOf(true,false).forEach { arrived ->
            FilterChip(selected=d.evidence?.delivered==arrived,onClick={d.recordDelivery(arrived)},enabled=enabled,
                label={Text(if(arrived) uiText("Received|已收到|Recibido|Erhalten|Alındı")
                    else uiText("Still waiting|还没收到|En espera|Noch offen|Bekliyorum"))},
                shape=RoundedCornerShape(20.dp),border=null,
                colors=FilterChipDefaults.filterChipColors(containerColor=MaterialTheme.colorScheme.background))
        }
    }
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
        DeviceReadings(device)
        Button({d.sheet="WirelessCheck"},Modifier.fillMaxWidth()) { Text(uiText(diagnoseLabel)) }
        if(device.canInstall || device.current) FilledTonalButton({d.sheet="WirelessInstall"},Modifier.fillMaxWidth()) {
            Text(uiText(device.actionLabel())+" · "+device.version)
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

@Composable private fun ConnectionChoices(d:Doctor) {
    Heading(uiText(diagnosticTitle))
    val usb=d.usbDisplay
    val preferUsb=usbFirst(d.linked!=null,usb!=null)
    var selectUsb by remember(preferUsb,d.linked!=null) { mutableStateOf(preferUsb) }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        for(isUsb in listOf(preferUsb,!preferUsb)) {
            val label=if(isUsb) "USB" else uiText(wirelessTitle)
            val present=if(isUsb) usb!=null else d.linked!=null
            FilterChip(selected=selectUsb==isUsb,onClick={selectUsb=isUsb},border=null,
                shape=RoundedCornerShape(20.dp),label={Text(label+if(present && !isUsb) " ✓" else "")},
                colors=FilterChipDefaults.filterChipColors(containerColor=MaterialTheme.colorScheme.background))
        }
    }
    if(selectUsb) {
        Text(usb ?: uiText("Connect the display to this phone by USB.|请用数据线将日历直接连接到手机。|Conecta la pantalla al móvil por USB.|Display per USB mit dem Telefon verbinden.|Ekranı USB ile telefona bağlayın."))
        Button({d.sheet="USB"},Modifier.fillMaxWidth()) { Text(uiText(usbTitle)) }
    } else WirelessActions(d)
}
