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
            if(next==Next.ADDRESS) NearbyLink(d)
            if(next!=Next.HOTSPOT) TextButton({d.go(Page.HOTSPOT)}) { Text(tr("Compare with a hotspot")) }
        }
    }
}

@Composable internal fun DeviceActions(d:Doctor) {
    var reset by remember { mutableStateOf(false) }
    Panel {
        Heading(d.model?.getString("name") ?: d.linked?.model ?: tr("My display"))
        d.model?.let { Text(it.bands()); DetailLink(tr("View model details"),d.web) }
        d.evidence?.fields?.ip?.takeIf { it.isNotEmpty() }?.let { Text("IPv4 · $it") }
        Button({d.sheet="Display"},Modifier.fillMaxWidth()) { Text(uiText(checkIp)) }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            NearbyLink(d)
            TextButton({ d.sheet="Wireless" }) { Text(uiText(wirelessTitle)) }
            TextButton({ d.sheet="USB" }) { Text(uiText(usbTitle)) }
        }
        if(d.index>=0 || d.evidence!=null || d.paired || d.receipt!=null || d.answers.any { it!=0 })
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
