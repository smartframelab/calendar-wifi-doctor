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

internal const val wirelessTitle="Wireless debugging|无线调试|Depuración inalámbrica|Drahtloses Debugging|Kablosuz hata ayıklama"

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun WirelessKit(d:Doctor,close:()->Unit) {
    key(d.activeWifi(),d.hosting,LocalContext.current.space(d.activeWifi()),d.wirelessEpoch) {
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
    var done by remember { mutableStateOf(false) }

    DisposableEffect(owner,network,space) {
        val stop=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP && (d.paired || d.sheet.startsWith("Wireless"))) d.disconnect() }
        owner?.lifecycle?.addObserver(stop)
        onDispose {
            owner?.lifecycle?.removeObserver(stop)
            session?.let { old -> Thread { runCatching { old.close() } }.start() }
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

    LaunchedEffect(visible,session,busy) {
        if(!visible && !busy) {
            code=""
            confirm=false
            if(session!=null) {
                kotlinx.coroutines.delay(300000)
                d.disconnect()
            }
        }
    }
    if(!visible) return
    LaunchedEffect(Unit) {
        if(!d.paired) ip=d.evidence?.fields?.ip.orEmpty()
    }
    val pairError=uiText("Pairing failed. Open a fresh code and check the pairing port.|配对失败，请重新获取配对码并核对配对端口。|Solicita otro código y revisa el puerto.|Neuen Code anfordern und Kopplungsport prüfen.|Yeni kod alın ve eşleme bağlantı noktasını kontrol edin.")
    val linkError=uiText("Check the connection port and retry.|连接失败，请核对无线调试主页的端口后重试。|Revisa el puerto y reintenta.|Port prüfen und erneut versuchen.|Bağlantı noktasını kontrol edip tekrar deneyin.")
    val readError=uiText("Connected. Could not read display details. Retry the check.|已连接，但读取设备信息失败。请重试检查。|Conectado. Reintenta la lectura.|Verbunden. Gerätedaten erneut abrufen.|Bağlandı. Cihaz bilgilerini yeniden okuyun.")
    val installError=uiText("Check the Agent version on the display before retrying.|安装结果未确认，请先在日历上查看 Agent 版本。|Comprueba la versión en la pantalla antes de repetir.|Vor erneutem Versuch Version am Display prüfen.|Tekrar denemeden önce sürümü kontrol edin.")
    val paired=pairPort!=null
    val mismatch=d.evidence?.fields?.ip?.let { it.isNotEmpty() && it!=ip }==true
    val valid=!mismatch && wirelessEndpoint(space,ip,port,pairPort)
    val ready=valid && (paired || code.length==6)
    fun runStep(install:Boolean=false) {
        if(busy || !ready) return
        val target=ip
        val number=port.toInt()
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
                        val link=current ?: WirelessSession().also { client=it }
                        check(network!=null && ctx.space(network)==space && space?.local(target)==true)
                        when {
                            install -> link.installConfirmed(ctx,requireNotNull(prior))
                            paired -> {
                                if(prior==null || !link.isConnected) {
                                    link.disconnect()
                                    check(link.connect(target,number))
                                }
                                connected=true
                                link.inspect(ctx)
                            }
                            else -> {
                                check(link.pair(target,number,pin))
                                null
                            }
                        }
                    }
                }
                check(network==d.activeWifi() && space==ctx.space(network) && !d.hosting)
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
                    port=""
                }
                info=null
            } finally { busy=false }
        }
    }
    LaunchedEffect(d.sheet) {
        when(d.sheet) {
            "WirelessCheck" -> if(info!=null && !busy) runStep()
            "WirelessInstall" -> if(info!=null && !busy) confirm=true
        }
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
            Heading(uiText(wirelessTitle))
            if(info==null) Text(uiText("Use a trusted Wi-Fi network. Turn off wireless debugging and forget this phone on the display when finished.|请使用可信 Wi-Fi。完成后在日历上忘记此手机并关闭无线调试。|Usa una red de confianza. Al terminar, olvida el teléfono y desactiva la depuración.|Vertrautes WLAN verwenden. Danach Telefon entfernen und Debugging ausschalten.|Güvenilir Wi-Fi kullanın. Bitince telefonu unutun ve hata ayıklamayı kapatın."))
            if(space==null) Text(uiText("Join the display’s Wi-Fi first.|请先让手机和日历连接同一 Wi-Fi。|Conéctate a la misma red.|Mit demselben WLAN verbinden.|Aynı Wi-Fi ağına bağlanın."))
            else if(info==null) {
                if(!paired) Text("1 / 2 · Android 11+\n"+uiText("Display → Developer options → Wireless debugging → Pair device with pairing code|日历 → 开发者选项 → 无线调试 → 使用配对码配对设备|Opciones de desarrollador → Depuración inalámbrica → Vincular con código|Entwickleroptionen → Drahtloses Debugging → Mit Code koppeln|Geliştirici seçenekleri → Kablosuz hata ayıklama → Kodla eşleştir"))
                else Text("2 / 2 · "+uiText("Return to Wireless debugging. Use the port beside IP address & port.|返回日历的无线调试主页，填写「IP 地址和端口」最后的端口号。|Vuelve a Depuración inalámbrica y usa el puerto junto a la IP.|Zurück zum drahtlosen Debugging. Port neben der IP eingeben.|Kablosuz hata ayıklamaya dönüp IP yanındaki bağlantı noktasını girin."))
                OutlinedTextField(ip,{ip=it.take(15)},Modifier.fillMaxWidth(),enabled=!busy&&!paired,singleLine=true,label={Text("IPv4")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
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
                DeviceReadings(result)
                Button({runStep()},Modifier.fillMaxWidth(),enabled=!busy) { Text(uiText(diagnoseLabel)) }
                if(result.canInstall || result.current) FilledTonalButton({confirm=true},Modifier.fillMaxWidth(),enabled=!busy) {
                    Text("$installLabel · ${result.version}")
                }
                if(done) Text("✓ Display Agent ${result.version}")
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(paired) Button(close,Modifier.fillMaxWidth(),enabled=!busy) { Text(tr("Done")) }
            TextButton({d.disconnect()}) { Text(if(paired || busy) end else tr("Done")) }
        }
    }
}
