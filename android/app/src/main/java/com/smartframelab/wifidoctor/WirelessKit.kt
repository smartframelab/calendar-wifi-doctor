package com.smartframelab.wifidoctor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.*
import kotlinx.coroutines.*

internal const val diagnosticTitle="Device diagnostics|设备诊断|Diagnóstico del dispositivo|Gerätediagnose|Cihaz tanısı"
internal const val wirelessTitle="Wireless|无线|Inalámbrico|Drahtlos|Kablosuz"
internal const val autoLabel="Reconnect on this Wi-Fi|在此 Wi-Fi 自动重连|Reconectar en esta Wi-Fi|In diesem WLAN wiederverbinden|Bu Wi-Fi ağında tekrar bağlan"
internal const val forgetLabel="Forget display|忘记设备|Olvidar dispositivo|Gerät vergessen|Cihazı unut"

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun WirelessKit(d:Doctor,close:()->Unit) {
    key(d.routeGeneration,d.activeWifi(),d.hosting,LocalContext.current.space(d.activeWifi()),d.wirelessEpoch) {
        WirelessPanel(d,close)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun WirelessPanel(d:Doctor,close:()->Unit) {
    val ctx=LocalContext.current
    val owner=LocalView.current.findViewTreeLifecycleOwner()
    val scope=rememberCoroutineScope()
    val network=d.activeWifi()
    val space=if(d.hosting) null else ctx.space(network)
    var ip by remember { mutableStateOf("") }
    val visible=d.sheet.startsWith("Wireless")
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var pairPort by remember { mutableStateOf<Int?>(null) }
    var session by remember { mutableStateOf<WirelessSession?>(null) }
    var info by remember { mutableStateOf<WirelessInfo?>(null) }
    var failure by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED)==true) }
    var picking by remember { mutableStateOf(false) }
    var remembered by remember { mutableStateOf<RememberedDisplay?>(null) }
    var auto by remember { mutableStateOf(!d.hasSaved || d.remembered.automatic) }
    var restore by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    val route=remember(network,space) { ctx.routeId(network,space) }
    var done by remember { mutableStateOf(false) }

    DisposableEffect(owner,network,space) {
        val stop=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_START) foreground=true
            if(event==Lifecycle.Event.ON_STOP) {
                foreground=false
                if(!picking && (d.paired || d.reconnecting || d.sheet.startsWith("Wireless"))) d.disconnect(manual=false)
            }
        }
        owner?.lifecycle?.addObserver(stop)
        onDispose {
            owner?.lifecycle?.removeObserver(stop)
            session?.let { old -> Thread { runCatching { old.close() } }.start() }
            d.reconnecting=false
            d.wirelessTarget=""
            d.paired=false
            d.linked=null
            session=null
            code=""
            port=""
            pairPort=null
            info=null
            confirm=false
            done=false
        }
    }

    LaunchedEffect(foreground,picking) {
        if(!foreground && picking) {
            delay(120000)
            if(!foreground) d.disconnect(manual=false)
        }
    }
    LaunchedEffect(visible) {
        if(!visible) { code=""; confirm=false }
        else if(session==null && remembered==null) ip=d.evidence?.fields?.ip.orEmpty()
    }
    LaunchedEffect(foreground,route) {
        if(!foreground || session!=null || !d.hasSaved || space==null) return@LaunchedEffect
        val saved=withContext(Dispatchers.IO) { runCatching { d.remembered.load() }.getOrNull() }
        if(saved==null) {
            saveError=true
            return@LaunchedEffect
        }
        if(busy || session!=null || !d.hasSaved || code.isNotEmpty()) return@LaunchedEffect
        d.savedName=saved.model
        remembered=saved
        ip=saved.ip
        port=saved.port.toString()
        restore=resumeAllowed(d.remembered.automatic,saved.route,route,space,ip,saved.port,d.evidence?.fields?.ip.orEmpty())
    }
    LaunchedEffect(session,foreground) {
        val link=session ?: return@LaunchedEffect
        if(!foreground) return@LaunchedEffect
        while(isActive) {
            delay(5000)
            if(!busy && info!=null && !link.isConnected) {
                d.disconnect(manual=false)
                break
            }
        }
    }
    val pairError=uiText("Pairing failed. Open a fresh code and check the pairing port.|配对失败，请重新获取配对码并核对配对端口。|Solicita otro código y revisa el puerto.|Neuen Code anfordern und Kopplungsport prüfen.|Yeni kod alın ve eşleme bağlantı noktasını kontrol edin.")
    val linkError=uiText("Check the connection port and retry.|连接失败，请核对无线调试主页的端口后重试。|Revisa el puerto y reintenta.|Port prüfen und erneut versuchen.|Bağlantı noktasını kontrol edip tekrar deneyin.")
    val readError=uiText("Connected. Could not read display details. Retry the check.|已连接，但读取设备信息失败。请重试检查。|Conectado. Reintenta la lectura.|Verbunden. Gerätedaten erneut abrufen.|Bağlandı. Cihaz bilgilerini yeniden okuyun.")
    val installError=uiText("Check the Agent version on the display before retrying.|安装结果未确认，请先在日历上查看 Agent 版本。|Comprueba la versión en la pantalla antes de repetir.|Vor erneutem Versuch Version am Display prüfen.|Tekrar denemeden önce sürümü kontrol edin.")
    val paired=pairPort!=null || remembered!=null
    val mismatch=d.evidence?.fields?.ip?.let { it.isNotEmpty() && it!=ip }==true
    val valid=!mismatch && wirelessEndpoint(space,ip,port,pairPort)
    val ready=valid && (paired || code.length==6)
    fun runStep(install:Boolean=false,save:Boolean=auto) {
        if(busy || !ready) return
        val target=ip
        val number=port.toInt()
        val peer=remembered
        val pin=code
        code=""
        failure=""
        busy=true
        val prior=info
        val current=session
        scope.launch {
            var client=current
            var connected=false
            try {
                val result=withTimeout(if(install) 90000L else 25000L) {
                    runInterruptible(Dispatchers.IO) {
                        val link=current ?: (peer?.let { WirelessSession(it.identity) } ?: WirelessSession()).also { client=it }
                        check(network!=null && ctx.space(network)==space && space?.local(target)==true)
                        when {
                            install -> link.installConfirmed(ctx,requireNotNull(prior))
                            paired -> {
                                if(prior==null || !link.isConnected) {
                                    link.disconnect()
                                    check(link.connect(target,number))
                                }
                                connected=true
                                link.inspect(ctx).also { check(peer==null || peer.model==it.model) }
                            }
                            else -> {
                                check(link.pair(target,number,pin))
                                null
                            }
                        }
                    }
                }
                check(network==d.activeWifi() && space==ctx.space(network) && !d.hosting)
                if(result!=null && !install && save) {
                    val record=RememberedDisplay(target,number,result.model,route,requireNotNull(client).identity)
                    val saved=withContext(Dispatchers.IO) {
                        runCatching { d.remembered.seal(record) }.getOrNull()
                    }
                    ensureActive()
                    saveError=saved==null
                    if(saved!=null) {
                        d.remembered.save(saved)
                        d.savedName=record.model
                        remembered=record
                        d.hasSaved=true
                    }
                }
                ensureActive()
                session=client
                d.wirelessTarget=target
                d.paired=true
                d.linked=result
                if(!paired) {
                    pairPort=number
                    port=""
                }
                info=result
                done=install
            } catch(e:Exception) {
                val retry=paired && isActive && current!=null && network==d.activeWifi() && space==ctx.space(network) && !d.hosting
                if(!retry) client?.let { old -> Thread { runCatching { old.close() } }.start() }
                if(!isActive) return@launch
                failure=when {
                    install -> installError
                    connected -> readError
                    paired -> linkError
                    else -> pairError
                }
                d.linked=null
                if(!retry) d.wirelessTarget=""
                d.paired=retry
                if(!retry) {
                    session=null
                    pairPort=null
                    if(peer==null) port=""
                }
                info=null
            } finally { if(isActive) { busy=false;d.reconnecting=false } }
        }
    }
    LaunchedEffect(restore) {
        if(restore && foreground && ready && !busy && session==null && d.remembered.automatic) {
            restore=false
            d.reconnecting=true
            runStep()
        }
    }
    if(!visible) return
    LaunchedEffect(d.sheet) {
        if(d.sheet=="Wireless:update" && info!=null && !busy) confirm=true
    }
    val installLabel=uiText(info?.actionLabel() ?: "Install or update|安装或更新|Instalar o actualizar|Installieren oder aktualisieren|Yükle veya güncelle")
    val end=uiText("Disconnect|断开连接|Desconectar|Trennen|Bağlantıyı kes")
    if(confirm && info!=null) AlertDialog(onDismissRequest={confirm=false}, title={Text(installLabel)},
        text={Text("Display Agent ${info?.version} → ${info?.model} ($ip)")},
        confirmButton={TextButton({confirm=false;runStep(true)}) { Text(installLabel) }},
        dismissButton={TextButton({confirm=false}) { Text(uiText("Cancel|取消|Cancelar|Abbrechen|İptal")) }})
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(true),
        properties=ModalBottomSheetProperties(securePolicy=SecureFlagPolicy.SecureOn)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            val single=directTool(d.sheet)
            val connected=session
            val reading=info
            if(single && connected!=null && reading!=null && !busy) {
                ToolHeading(d.sheet,reading.model,close)
                key(connected,d.sheet) {
                    DeviceConsole(DisplaySnapshot(reading.facts,requireNotNull(reading.health)),
                        start=toolIndex(d.sheet),standalone=true,
                        files={ request -> runInterruptible(Dispatchers.IO) { connected.files(request) } },
                        picking={picking=it}) { q -> runInterruptible(Dispatchers.IO) { connected.query(q) } }
                }
                return@Column
            }
            Heading(uiText(diagnosticTitle)+" · "+uiText(wirelessTitle))
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Text(uiText(autoLabel),Modifier.weight(1f))
                Switch(auto,{ enabled ->
                    auto=enabled
                    if(d.hasSaved) d.remembered.automatic=enabled
                    if(enabled && info!=null && !d.hasSaved) runStep(save=true)
                },enabled=!busy)
            }
            if(auto && !paired) Text(uiText("Save this pairing on this phone. The six digits are never saved.|仅在手机上保存配对身份，不保存六位配对码。|Se guarda la vinculación, nunca el código.|Kopplung lokal speichern, ohne Code.|Eşleme telefonda saklanır, kod saklanmaz."))
            if(saveError) Text(uiText("Could not restore or save pairing.|无法恢复或保存配对，请重新配对。|No se pudo guardar la vinculación.|Kopplung nicht verfügbar.|Eşleme kaydedilemedi."))
            if(remembered!=null && info==null) Text(remembered!!.model+" · "+uiText("Saved. Check the current port.|已记住，请核对当前连接端口。|Comprueba el puerto actual.|Aktuellen Port prüfen.|Geçerli bağlantı noktasını kontrol edin."))
            if(info==null && !paired) Text(uiText("Use your own display on trusted Wi-Fi. To revoke access, forget this phone on the display.|仅在可信 Wi-Fi 下连接自己的设备。要撤销授权，请在日历上忘记此手机。|Usa tu pantalla en una red de confianza. Para revocar el acceso, olvida este teléfono en la pantalla.|Nur das eigene Display im vertrauten WLAN verbinden. Zum Widerrufen das Telefon am Display entfernen.|Kendi ekranınızı güvenilir Wi-Fi üzerinden bağlayın. Erişimi iptal etmek için ekranınızda bu telefonu unutun."))
            if(space==null) Text(uiText("Join the display’s Wi-Fi first.|请先让手机和日历连接同一 Wi-Fi。|Conéctate a la misma red.|Mit demselben WLAN verbinden.|Aynı Wi-Fi ağına bağlanın."))
            else if(info==null) {
                if(!paired) Text("1 / 2 · Android 11+\n"+uiText("Display → Developer options → Wireless debugging → Pair device with pairing code|日历 → 开发者选项 → 无线调试 → 使用配对码配对设备|Opciones de desarrollador → Depuración inalámbrica → Vincular con código|Entwickleroptionen → Drahtloses Debugging → Mit Code koppeln|Geliştirici seçenekleri → Kablosuz hata ayıklama → Kodla eşleştir"))
                else if(remembered==null) Text("2 / 2 · "+uiText("Return to Wireless debugging. Use the port beside IP address & port.|返回日历的无线调试主页，填写「IP 地址和端口」最后的端口号。|Vuelve a Depuración inalámbrica y usa el puerto junto a la IP.|Zurück zum drahtlosen Debugging. Port neben der IP eingeben.|Kablosuz hata ayıklamaya dönüp IP yanındaki bağlantı noktasını girin."))
                OutlinedTextField(ip,{ip=it.take(15)},Modifier.fillMaxWidth(),enabled=!busy && (!paired || remembered!=null && info==null),singleLine=true,label={Text("IPv4")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                OutlinedTextField(port,{port=it.filter { c->c in '0'..'9' }.take(5)},Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,
                    label={Text(if(paired) uiText("Connection port|连接端口|Puerto de conexión|Verbindungsport|Bağlantı noktası") else uiText("Pairing port|配对端口|Puerto de vinculación|Kopplungsport|Eşleme noktası"))},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                if(!paired) OutlinedTextField(code,{ code=it.filter { c->c in '0'..'9' }.take(6) },Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,
                    label={Text(uiText("Six-digit code|六位配对码|Código de seis cifras|Sechsstelliger Code|Altı haneli kod"))},
                    visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
                if(mismatch) Text(uiText(newTarget)+" · "+tr("Devices"))
                else if(ip.isNotBlank() && port.isNotBlank() && !valid) Text(uiText("Check the local IP and port. The two ports differ.|请核对同网段 IP 和端口。连接与配对端口不同。|Revisa la IP local y los dos puertos distintos.|Lokale IP und die beiden unterschiedlichen Ports prüfen.|Yerel IP ve iki farklı bağlantı noktasını kontrol edin."))
                if(failure.isNotEmpty()) Text(failure,color=MaterialTheme.colorScheme.error)
                Button({runStep()},Modifier.fillMaxWidth(),enabled=ready&&!busy) {
                    Text(if(paired) uiText("Connect and check|连接并检查|Conectar y comprobar|Verbinden und prüfen|Bağlan ve kontrol et") else uiText("Pair|配对|Vincular|Koppeln|Eşleştir"))
                }
            }
            info?.let { result ->
                Heading(result.model+" · Android "+result.android)
                val active=session
                if(active!=null && !busy) key(active) {
                    DeviceConsole(DisplaySnapshot(result.facts,requireNotNull(result.health)),
                        start=toolIndex(d.sheet),files={ request -> runInterruptible(Dispatchers.IO) { active.files(request) } },
                        picking={ picking=it }) { q ->
                        runInterruptible(Dispatchers.IO) { active.query(q) }
                    }
                }
                Button({runStep()},Modifier.fillMaxWidth(),enabled=!busy) { Text(uiText(diagnoseLabel)) }
                if(result.canInstall || result.current) FilledTonalButton({confirm=true},Modifier.fillMaxWidth(),enabled=!busy) {
                    Text("$installLabel · ${result.version}")
                }
                if(result.installed!=null) Text("Display Agent · #"+result.installed)
                if(done) Text("✓ Display Agent ${result.version}")
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(paired) Button(close,Modifier.fillMaxWidth(),enabled=!busy) { Text(tr("Done")) }
            if(d.hasSaved) TextButton({d.forgetDisplay()},enabled=!busy) { Text(uiText(forgetLabel)) }
            TextButton({d.disconnect()}) { Text(if(paired || busy) end else tr("Done")) }
        }
    }
}
