package com.smartframelab.wifidoctor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private val sections=listOf(
    "Device info|设备信息|Dispositivo|Gerät|Cihaz",
    "Network|网络诊断|Red|Netzwerk|Ağ",
    "Apps|已装应用|Apps|Apps|Uygulamalar",
    "Terminal|终端|Terminal|Terminal|Terminal"
)
@Composable internal fun ConsoleTabs(index:Int,select:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        sections.forEachIndexed { i,label ->
            FilterChip(selected=i==index,onClick={select(i)},label={Text(uiText(label))})
        }
    }
}

@Composable internal fun DeviceConsole(snapshot:DisplaySnapshot,start:Int=0,query:suspend (DisplayQuery)->String) {
    var index by remember(start) { mutableIntStateOf(start) }
    ConsoleTabs(index) { index=it }
    val lang=reportLanguage()
    val network=Fact.Frequency..Fact.Portal
    val facts=snapshot.facts
    when(index) {
        0 -> {
            facts.filterKeys { it !in network && it<Fact.Bluetooth }.reportRows(lang).forEach { (k,v)->CopyLine("$k · $v") }
            HardwarePanel(facts,lang)
        }
        1 -> {
            snapshot.health.lines(lang).forEach { CopyLine(it) }
            facts.filterKeys { it in network }.reportRows(lang).forEach { (k,v)->CopyLine("$k · $v") }
        }
        2,3 -> key(index) { QueryPanel(index==2,query) }
    }
}

@Composable private fun QueryPanel(apps:Boolean,query:suspend (DisplayQuery)->String) {
    val choices=if(apps) listOf(DisplayQuery.UserApps,DisplayQuery.SystemApps)
        else DisplayQuery.entries.takeWhile { it!=DisplayQuery.UserApps }
    val labels=if(apps) listOf("User apps|用户应用|Instaladas|Nutzer-Apps|Kullanıcı","System apps|系统应用|Sistema|System|Sistem")
        else listOf("Android",Fact.Screen.labels,Fact.Memory.labels,Fact.Disk.labels,Fact.Power.labels,
            "Hardware|硬件|Hardware|Hardware|Donanım","Sensors|传感器|Sensores|Sensoren|Sensörler","Wi-Fi",Fact.Validated.labels,
            "Automatic time|自动设置时间|Hora automática|Automatische Uhrzeit|Otomatik saat",
            "Time|时间|Hora|Uhrzeit|Saat","Uptime|运行时长|Tiempo activo|Laufzeit|Çalışma süresi")
    var selected by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(20) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val current=choices[selected]
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        choices.forEachIndexed { i,_ ->
            FilterChip(i==selected,{
                if(selected!=i) { selected=i;limit=20;search="";result=null;failed=false;refresh=0 }
            },label={Text(uiText(labels[i]))},enabled=!loading)
        }
    }
    if(!apps) {
        Text(uiText("Read-only commands|只读诊断命令|Comandos de lectura|Nur Lesebefehle|Salt okunur komutlar"))
        Text("$ "+current.command,fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall)
    }
    val action=if(apps) "Refresh|刷新|Actualizar|Aktualisieren|Yenile" else "Run command|执行命令|Ejecutar|Ausführen|Çalıştır"
    Button({refresh++},enabled=!loading) { Text(uiText(action)) }
    LaunchedEffect(current,refresh) {
        if(!apps && refresh==0) return@LaunchedEffect
        loading=true
        failed=false
        result=null
        try {
            val reply=withTimeout(55000) { query(current) }
            result=if(apps) installedPackages(reply).joinToString("\n") else reply
        } catch(e:Exception) {
            ensureActive()
            failed=true
        } finally { loading=false }
    }
    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(failed) Text(uiText("Check the connection and authorization, then retry.|请检查连接和授权后重试。|Revisa la conexión y los permisos.|Verbindung und Freigabe prüfen.|Bağlantıyı ve izni kontrol edin."))
    result?.let { raw ->
        if(raw.isBlank()) Text(uiText("No results|没有返回内容|Sin resultados|Keine Ergebnisse|Sonuç yok"))
        else if(!apps) CopyLine(raw)
        else {
            val rows=raw.lines()
            val matches=rows.filter { it.contains(search.trim(),true) }
            OutlinedTextField(search,{search=it;limit=20},Modifier.fillMaxWidth(),singleLine=true,
                label={Text(uiText("Package name|搜索包名|Paquete|Paketname|Paket adı")+" · "+matches.size+"/"+rows.size)})
            matches.take(limit).forEach { CopyLine(it) }
            if(limit<matches.size) TextButton({limit+=20}) { Text(uiText("More|更多|Más|Mehr|Daha fazla")) }
        }
    }
}
