package com.smartframelab.wifidoctor

import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest

internal const val usbTitle="USB & offline setup|USB 与离线安装|USB e instalación local|USB und Offline-Setup|USB ve çevrimdışı kurulum"
internal const val agentSigner="03bf14b36022079fceb680c7404f01d610f94b99cce6af2348e584b5b7768fc8"
internal fun officialAgent(name:String,signers:List<String>) =
    name=="com.smartframelab.displayagent" && signers==listOf(agentSigner)
internal fun interfaceName(cls:Int,sub:Int,protocol:Int)=when {
    cls==255 && sub==66 && protocol==1 -> "ADB"
    cls==8 -> "USB storage"
    cls==6 -> "PTP / MTP"
    else -> "$cls / $sub / $protocol"
}

@Suppress("DEPRECATION")
internal fun Context.bundledAgent(file:File):String {
    assets.open("DisplayAgent.apk").use { input -> file.outputStream().use { input.copyTo(it) } }
    val pm=packageManager
    val info=requireNotNull(pm.getPackageArchiveInfo(file.path,if(Build.VERSION.SDK_INT>=28)
        PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES))
    val certs=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
    check(officialAgent(info.packageName,certs.orEmpty().map { cert ->
        MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
    }))
    return requireNotNull(info.versionName)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun UsbKit(d:Doctor,route:String,close:()->Unit) {
    val context=LocalContext.current
    val manager=context.getSystemService(UsbManager::class.java)
    val lang=reportLanguage()
    var refresh by remember { mutableIntStateOf(0) }
    val devices=remember(refresh) { manager?.deviceList?.values?.sortedByDescending(::androidUsb).orEmpty() }
    var status by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    var selected by remember { mutableStateOf<android.hardware.usb.UsbDevice?>(null) }
    var reading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val bundled=remember { context.assets.list("")?.contains("DisplayAgent.apk")==true }
    var verified by remember { mutableStateOf("") }
    LaunchedEffect(bundled) {
        if(bundled) verified=withContext(Dispatchers.IO) {
            runCatching {
                val cache=File.createTempFile("verify-", ".apk",context.cacheDir)
                try { context.bundledAgent(cache) } finally { cache.delete() }
            }.getOrDefault("×")
        }
    }
    val install=uiText("Install or update Display Agent|安装或更新 Display Agent|Instalar o actualizar Display Agent|Display Agent installieren oder aktualisieren|Display Agent yükle veya güncelle")
    selected?.let { device ->
        AlertDialog(onDismissRequest={selected=null},title={Text(install)},text={
            Text((device.productName ?: "USB")+" · "+uiText("Only continue on your own display. Approve USB debugging on its screen once. Existing app data is kept.|仅限自己的设备。请在日历上确认本次 USB 调试授权，无需勾选始终允许。保留应用数据。|Autoriza la depuración USB una vez en tu pantalla. Se conservan los datos.|USB-Debugging am eigenen Display einmal erlauben. Daten bleiben erhalten.|Kendi ekranınızda USB hata ayıklamayı bir kez onaylayın. Veriler korunur."))
        },dismissButton={TextButton({selected=null}) {Text(tr("Cancel"))}},confirmButton={
            Button({
                selected=null
                sending=true
                status="USB …"
                scope.launch {
                    try {
                        val version=context.sendAgent(device) { n ->
                            status=if(n<0) "Allow USB debugging on the display|请在日历端允许 USB 调试|Autoriza USB en pantalla|USB am Display erlauben|Ekranda USB izni ver".localized(lang)
                                else "USB · $n%"
                        }
                        status="✓ Display Agent $version"
                    } catch(e:CancellationException) { throw e }
                    catch(_:Exception) { status="Install unconfirmed. Check the display, USB access and app signature.|安装未确认，请核对日历、USB 授权和签名。|Comprueba USB y la firma.|USB und Signatur prüfen.|USB ve imzayı kontrol edin.".localized(lang) }
                    finally { sending=false }
                }
            }) {Text(install)}
        })
    }
    val action=context.packageName+".USB_ACCESS"
    DisposableEffect(context) {
        val receiver=object:BroadcastReceiver() {
            override fun onReceive(c:Context,intent:Intent) { refresh++ }
        }
        val filter=IntentFilter(action).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if(Build.VERSION.SDK_INT>=33) context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver,filter)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val save=rememberLauncherForActivityResult(CreateDocument("application/vnd.android.package-archive")) { uri ->
        if(uri?.scheme=="content") scope.launch {
            status=withContext(Dispatchers.IO) {
                runCatching {
                    val file=File.createTempFile("agent-", ".apk",context.cacheDir)
                    try {
                        val version=context.bundledAgent(file)
                        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { out ->
                            file.inputStream().use { it.copyTo(out) }
                        }
                        "✓ Display Agent $version"
                    } finally { file.delete() }
                }.getOrElse { "Export failed|未通过校验或写入失败|Error al exportar|Export fehlgeschlagen|Dışa aktarılamadı".localized(lang) }
            }
        }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(true),properties=ModalBottomSheetProperties(securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            val single=directTool(route)
            if(single) ToolHeading(route,"USB",close) else Heading(uiText(diagnosticTitle)+" · USB")
            if(!single && bundled) Text("Display Agent · "+when(verified) {
                "" -> "…"
                "×" -> uiText("Invalid signature|签名校验失败|Firma inválida|Signatur ungültig|Geçersiz imza")
                else -> "$verified ✓"
            })
            if(!single) Text(uiText("Connect the phone to the display’s USB debugging port with a data cable. Keep the display powered. Unlock it to approve the connection.|请用数据线连接日历的 USB 调试口，日历保持独立供电并解锁。|Conecta el teléfono al puerto de depuración USB. Mantén la pantalla encendida y desbloqueada.|Datenkabel am USB-Debugging-Anschluss verwenden. Display mit Strom versorgen und entsperren.|USB hata ayıklama bağlantısını kullanın. Ekranın gücünü ve kilidini kontrol edin."))
            if(status.isNotEmpty()) Text(status)
            val host=context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
            if(!single) Text("USB Host / OTG · "+if(host) "✓" else "—")
            if(devices.isEmpty()) Text(uiText("No USB device detected. Check the data cable and USB role.|未检测到 USB 设备，请检查数据线和主机模式。|Comprueba el cable USB.|USB-Kabel und Rolle prüfen.|USB kablosunu kontrol edin."))
            for(device in devices) {
                if(!single) Text("VID %04X · PID %04X".format(device.vendorId,device.productId))
                if(!single) Text((0 until device.interfaceCount).map { i ->
                    val f=device.getInterface(i)
                    interfaceName(f.interfaceClass,f.interfaceSubclass,f.interfaceProtocol)
                }.distinct().joinToString(" · "))
                if(manager?.hasPermission(device)==true) {
                    Text(listOfNotNull(device.manufacturerName,device.productName,device.version).joinToString(" · "))
                    if(route!="USB:update" && androidUsb(device)) key(device.deviceId,refresh) {
                        var snapshot by remember { mutableStateOf<DisplaySnapshot?>(null) }
                        val usbScope=rememberCoroutineScope()
                        suspend fun read(q:DisplayQuery):String {
                            check(!reading && !sending)
                            reading=true
                            status="USB …"
                            try {
                                return context.usbSession(device) { transport ->
                                    transport.query(q) {
                                        status="Allow USB debugging on the display|请在日历端允许 USB 调试|Autoriza la depuración USB|USB-Debugging erlauben|USB hata ayıklamaya izin verin".localized(lang)
                                    }
                                }
                            } finally { reading=false;status="" }
                        }
                        if(!single || snapshot==null) Button({
                            usbScope.launch {
                                snapshot=null
                                d.usbResult=null
                                try { snapshot=parseSnapshot(read(DisplayQuery.Overview));d.usbResult=snapshot }
                                catch(e:CancellationException) { throw e }
                                catch(_:Exception) { status=tr("Unavailable") }
                            }
                        },enabled=!sending && !reading) { Text(if(single) uiText("Open tool|打开工具|Abrir|Öffnen|Aç") else uiText(diagnoseLabel)) }
                        snapshot?.let {
                            DeviceConsole(it,start=toolIndex(route),standalone=single,files={ request ->
                                check(!reading && !sending)
                                reading=true
                                try { context.usbSession(device) { transport -> transport.files(request) {} } }
                                finally { reading=false }
                            }) { q -> read(q) }
                        }
                    }
                    if(!single && verified !in listOf("","×") && (0 until device.interfaceCount).any { i ->
                        val f=device.getInterface(i)
                        interfaceName(f.interfaceClass,f.interfaceSubclass,f.interfaceProtocol)=="ADB"
                    }) Button({selected=device},enabled=!sending && !reading) {Text(install)}
                } else TextButton({
                    runCatching { manager?.requestPermission(device,PendingIntent.getBroadcast(context,device.deviceId,
                        Intent(action).setPackage(context.packageName),PendingIntent.FLAG_IMMUTABLE)) }
                    refresh++
                }) { Text(uiText("Allow USB access|请求 USB 访问|Permitir USB|USB erlauben|USB izni ver")) }
            }
            TextButton({refresh++}) { Text(uiText("Refresh|刷新|Actualizar|Aktualisieren|Yenile")) }
            if(single) return@Column
            Heading(uiText("USB drive alternative|通过 U 盘安装|Memoria USB|USB-Stick|USB bellek"))
            Text(uiText("Save the signed APK to a USB drive. Open it on the display and confirm installation. Manage updates and removal on the display.|将签名 APK 保存到 U 盘，在日历上打开并确认安装。更新和卸载在日历端完成。|Guarda el APK en USB y confirma la instalación en la pantalla.|APK auf USB speichern und am Display installieren.|APK’yi USB’ye kaydedip ekranda kurulumu onaylayın."))
            if(bundled) {
                Button(enabled=!sending && verified !in listOf("","×"), onClick={runCatching { save.launch("DisplayAgent.apk") }.onFailure {status=tr("Unavailable")} }) {
                    Text(uiText("Verify & save APK|校验并保存 APK|Verificar y guardar APK|APK prüfen und speichern|APK doğrula ve kaydet"))
                }
            } else Text(uiText("APK not bundled|此构建未包含 APK|APK no incluido|APK nicht enthalten|APK dahil değil"))
            TextButton(close) {Text(tr("Done"))}
        }
    }
}

private suspend fun Context.sendAgent(device:android.hardware.usb.UsbDevice,onProgress:(Int)->Unit) =
    withContext(Dispatchers.IO) {
        val file=File.createTempFile("install-", ".apk",cacheDir)
        try {
            val version=bundledAgent(file)
            usbSession(device) { transport ->
                check(file.inputStream().use { transport.install(it,file.length(),onProgress) })
            }
            version
        } finally { file.delete() }
    }

internal fun androidUsb(device:android.hardware.usb.UsbDevice) =
    (0 until device.interfaceCount).any { i ->
        val usb=device.getInterface(i)
        interfaceName(usb.interfaceClass,usb.interfaceSubclass,usb.interfaceProtocol)=="ADB"
    }

@Composable internal fun ObserveUsb(d:Doctor) {
    val context=LocalContext.current
    DisposableEffect(context) {
        fun refresh() {
            val devices=runCatching {
                context.getSystemService(UsbManager::class.java)?.deviceList?.values.orEmpty().filter(::androidUsb)
            }.getOrDefault(emptyList())
            d.usbResult=null
            d.usbDisplay=when(devices.size) {
                0 -> null
                1 -> devices.first().productName?.take(40) ?: "USB"
                else -> "USB × ${devices.size}"
            }
        }
        val receiver=object:BroadcastReceiver() {
            override fun onReceive(c:Context,intent:Intent) = refresh()
        }
        val filter=IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if(Build.VERSION.SDK_INT>=33) context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver,filter)
        refresh()
        onDispose { context.unregisterReceiver(receiver) }
    }
}

private suspend fun <T> Context.usbSession(device:android.hardware.usb.UsbDevice,block:(AgentTransport)->T):T =
    withContext(Dispatchers.IO) {
        val manager=getSystemService(UsbManager::class.java)
        check(manager.hasPermission(device))
        val iface=(0 until device.interfaceCount).map(device::getInterface).single {
            interfaceName(it.interfaceClass,it.interfaceSubclass,it.interfaceProtocol)=="ADB"
        }
        val bulk=(0 until iface.endpointCount).map(iface::getEndpoint).filter { it.type==2 }
        val input=bulk.single { it.direction==128 }
        val output=bulk.single { it.direction==0 }
        val job=coroutineContext.job
        val connection=requireNotNull(manager.openDevice(device))
        try {
            check(connection.claimInterface(iface,false))
            val wire=object:AgentWire {
                override fun write(bytes:ByteArray) {
                    job.ensureActive()
                    check(connection.bulkTransfer(output,bytes,bytes.size,5000)==bytes.size)
                }
                override fun read(size:Int):ByteArray {
                    val bytes=ByteArray(size)
                    var offset=0
                    while(offset<size) {
                        job.ensureActive()
                        val n=connection.bulkTransfer(input,bytes,offset,size-offset,45000)
                        check(n>0)
                        offset+=n
                    }
                    return bytes
                }
            }
            block(AgentTransport(wire))
        } finally {
            runCatching { connection.releaseInterface(iface) }
            connection.close()
        }
    }
