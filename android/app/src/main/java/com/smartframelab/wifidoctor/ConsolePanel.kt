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

internal val sections=listOf(
    "Device info|设备信息|Dispositivo|Gerät|Cihaz",
    "Network|网络诊断|Red|Netzwerk|Ağ",
    "Apps|已装应用|Apps|Apps|Uygulamalar",
    "Terminal|终端|Terminal|Terminal|Terminal",filesTitle
)
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ConsoleTabs(index:Int,select:(Int)->Unit) {
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        sections.forEachIndexed { i,label ->
            FilterChip(selected=i==index,onClick={select(i)},label={Text(uiText(label))})
        }
    }
}

@Composable internal fun DeviceConsole(snapshot:DisplaySnapshot,start:Int=0,standalone:Boolean=false,files:RequestFiles,picking:(Boolean)->Unit={},query:suspend (DisplayQuery)->String) {
    if(start==5 || start==6) {
        OpenDisplayPortal(snapshot.facts[Fact.Model] ?: "Android",query,exit=start==6,show=true)
        return
    }
    var index by remember(start) { mutableIntStateOf(start) }
    if(!standalone) ConsoleTabs(index) { index=it }
    if(!standalone && index==0) OpenDisplayPortal(snapshot.facts[Fact.Model] ?: "Android",query)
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
        4 -> FilesPanel(snapshot.facts[Fact.Model] ?: "Android",files,picking)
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
    var input by remember { mutableStateOf("") }
    var previous by remember { mutableStateOf("") }
    var selected by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(20) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val typed=if(input.isBlank()) TypedCheck(choices[selected]) else typedCheck(input)
    val current=typed?.query
    if(!apps) {
        OutlinedTextField(input,{
            input=it.take(128);result=null;failed=false;refresh=0
        },Modifier.fillMaxWidth(),enabled=!loading,singleLine=true,
            label={Text(uiText("Custom diagnostic command|自定义诊断命令|Comando de diagnóstico|Diagnosebefehl|Tanı komutu"))},
            placeholder={Text("getprop ro.product.model")},isError=current==null)
        if(previous.isNotBlank() && previous!=input) TextButton({
            input=previous;result=null;failed=false;refresh=0
        },enabled=!loading) { Text("↑ $previous") }
        if(current==null) Text(uiText("Unsupported. Try wm size or uptime.|不支持此命令。可试 wm size 或 uptime。|Prueba wm size o uptime.|Versuche wm size oder uptime.|wm size veya uptime deneyin."))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        choices.forEachIndexed { i,_ ->
            FilterChip(i==selected,{
                if(selected!=i || input.isNotBlank()) { input="";selected=i;limit=20;search="";result=null;failed=false;refresh=0 }
            },label={Text(uiText(labels[i]))},enabled=!loading)
        }
    }
    if(!apps) {
        Text(uiText("Read-only commands|只读诊断命令|Comandos de lectura|Nur Lesebefehle|Salt okunur komutlar"))
        if(current!=null) Text("$ "+current.command,fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall)
    }
    val action=if(apps) "Refresh|刷新|Actualizar|Aktualisieren|Yenile" else "Run command|执行命令|Ejecutar|Ausführen|Çalıştır"
    Button({if(input.isNotBlank()) previous=input;refresh++},enabled=!loading && current!=null) { Text(uiText(action)) }
    LaunchedEffect(current,refresh) {
        if(current==null || (!apps && refresh==0)) return@LaunchedEffect
        loading=true
        failed=false
        result=null
        try {
            val reply=withTimeout(55000) { query(current) }
            result=if(current==DisplayQuery.UserApps || current==DisplayQuery.SystemApps)
                installedPackages(reply).filter { it.contains(typed.filter,true) }.joinToString("\n") else reply
        } catch(e:Exception) {
            ensureActive()
            failed=true
        } finally { loading=false }
    }
    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(failed) Text(uiText("Check the connection and authorization, then retry.|请检查连接和授权后重试。|Revisa la conexión y los permisos.|Verbindung und Freigabe prüfen.|Bağlantıyı ve izni kontrol edin."))
    result?.let { raw ->
        if(raw.isBlank()) Text(uiText("No results|没有返回内容|Sin resultados|Keine Ergebnisse|Sonuç yok"))
        else if(!apps && current!=DisplayQuery.UserApps && current!=DisplayQuery.SystemApps) CopyLine(raw)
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

@Composable private fun OpenDisplayPortal(model:String,query:suspend (DisplayQuery)->String,exit:Boolean=false,show:Boolean=false) {
    val scope=rememberCoroutineScope()
    var pending by remember { mutableStateOf(show) }
    var running by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val label=if(exit) uiText(exitDisplayLabel) else uiText("Open portal diagnostics on display|在设备上打开认证页诊断|Abrir diagnóstico en pantalla|Portaldiagnose am Display öffnen|Portal tanısını ekranda aç")
    OutlinedButton({pending=true},enabled=!running) { Text(label) }
    if(message.isNotBlank()) Text(uiText(message))
    if(pending) AlertDialog(onDismissRequest={pending=false},title={Text(model)},text={
        Text(if(exit) uiText("Close diagnostics and stop folder sharing on this display? The phone stays connected. Requires version 0.10.4 or later.|退出这台日历上的诊断并停止文件共享？手机连接会保留。需日历端 0.10.4 或更高版本。|¿Cerrar el diagnóstico y la carpeta compartida? El móvil sigue conectado.|Diagnose und Freigabe beenden? Das Telefon bleibt verbunden.|Tanı ve paylaşım kapatılsın mı? Telefon bağlı kalır.") else uiText("Opens SmartFrameLab on this display. Approve permissions there. Requires Display Agent 0.10.3 or later.|将在这台设备上打开 SmartFrameLab，权限需在设备上确认。需安装日历端 0.10.3 或更高版本。|Autoriza en la pantalla. Requiere Display Agent 0.10.3+.|Am Display bestätigen. Display Agent 0.10.3+ erforderlich.|Ekranda onaylayın. Display Agent 0.10.3+ gerekir."))
    },dismissButton={TextButton({pending=false}) { Text(tr("Cancel")) }},confirmButton={
        Button({
            pending=false;running=true;message=""
            scope.launch {
                try {
                    val response=withTimeout(55000) { query(if(exit) DisplayQuery.ExitDisplay else DisplayQuery.OpenPortal) }
                    check("Error" !in response && "Exception" !in response && (if(exit) "Starting: Intent" in response else "Status: ok" in response))
                    message="Check the display.|请查看设备屏幕。|Mira la pantalla.|Display prüfen.|Ekranı kontrol edin."
                } catch(e:Exception) {
                    ensureActive()
                    message="Check installation and device access.|请检查日历端版本和设备授权。|Comprueba la instalación y los permisos.|Installation und Zugriff prüfen.|Kurulumu ve erişimi kontrol edin."
                } finally { running=false }
            }
        }) { Text(label) }
    })
}
