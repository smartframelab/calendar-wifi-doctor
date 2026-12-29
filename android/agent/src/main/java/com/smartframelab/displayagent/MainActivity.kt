package com.smartframelab.displayagent

import com.smartframelab.wifidoctor.*
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import java.util.Locale
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFFFA5AE), onPrimary = Color.Black)
            else lightColorScheme(primary = Color(0xFFC30021), background = Color(0xFFF4F4F7), surface = Color.White)
            MaterialTheme(colorScheme = colors) { ExitHeader(this@MainActivity) { DisplayCheck() } }
        }
    }
}

@Composable
private fun DisplayCheck() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("display-agent", Context.MODE_PRIVATE) }
    var language by remember { mutableStateOf(preferences.getString("language", "") ?: "") }
    val config = LocalConfiguration.current
    val resources = remember(language, config) {
        val settings = Configuration(config)
        if (language.isNotEmpty()) settings.setLocale(Locale.forLanguageTag(language))
        context.createConfigurationContext(settings).resources
    }
    val view = LocalView.current
    val owner = view.findViewTreeLifecycleOwner()
    val manager = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    val scope = rememberCoroutineScope()
    var pendingExpiry by remember { mutableLongStateOf(0L) }
    var pending by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    val save=androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val data=pending
        val expiry=pendingExpiry
        pending=""
        if(uri?.scheme=="content" && data.isNotEmpty()) scope.launch {
            state=withContext(Dispatchers.IO) {
                runCatching {
                    check(elapsedMillis()<expiry)
                    requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(data.toByteArray()) }
                    "✓"
                }.getOrDefault("×")
            }
        }
    }
    fun export(code:String,expiresAt:Long) {
        pending=code
        pendingExpiry=expiresAt
        runCatching { save.launch("display-check.txt") }.onFailure { state="×"; pending="" }
    }
    var job by remember { mutableStateOf<Job?>(null) }
    var route by remember { mutableStateOf<Network?>(null) }
    var info by remember { mutableStateOf(context.deviceInfo(manager.activeNetwork)) }
    var message by remember { mutableIntStateOf(0) }
    var completed by remember { mutableIntStateOf(0) }
    var receipt by remember { mutableStateOf<Receipt?>(null) }
    val scroll = rememberScrollState()

    fun stop(reason: Int = 0) {
        job?.cancel()
        job = null
        route = null
        receipt = null
        message = reason
        completed = 0
    }
    fun start() {
        stop()
        if (owner?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
        val current = manager.activeNetwork
        info = context.deviceInfo(current)
        if (current == null) {
            message = R.string.offline
            return
        }
        route = current
        job = scope.launch {
            try {
                val result = checkDisplay(context, manager, current) { completed = it }
                receipt = result
                info = result.device
                job = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ChangedNetwork) {
                stop(R.string.changed)
            } catch (_: Exception) {
                stop(R.string.problem)
            }
        }
    }

    DisposableEffect(owner, manager) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) stop()
            if (event == Lifecycle.Event.ON_RESUME) info = context.deviceInfo(manager.activeNetwork)
        }
        owner?.lifecycle?.addObserver(listener)
        val observer = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (route != null && route != network) stop(R.string.changed)
                if (route == null) info = context.deviceInfo(network)
            }
            override fun onLost(network: Network) {
                if (network == route) stop(R.string.changed)
                if (route == null) info = context.deviceInfo(null)
            }
        }
        val registered = runCatching { manager.registerDefaultNetworkCallback(observer, Handler(Looper.getMainLooper())) }.isSuccess
        onDispose {
            owner?.lifecycle?.removeObserver(listener)
            if (registered) manager.unregisterNetworkCallback(observer)
            job?.cancel()
        }
    }
    DisposableEffect(route != null) {
        val previous = view.keepScreenOn
        view.keepScreenOn = route != null
        onDispose { view.keepScreenOn = previous }
    }
    LaunchedEffect(receipt) {
        val result = receipt ?: return@LaunchedEffect
        scroll.scrollTo(0)
        while (true) {
            val remaining = result.expiresAt - elapsedMillis()
            if (remaining <= 0) {
                stop(R.string.expired)
                break
            }
            if (manager.activeNetwork != route) {
                stop(R.string.changed)
                break
            }
            delay(minOf(1000L, remaining))
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 720.dp
            val result = receipt
            Column(
                Modifier.widthIn(max = if (wide) 1024.dp else 560.dp).fillMaxWidth()
                    .verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SmartFrameLab  /  Display Agent", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    LanguageMenu(resources, language) {
                        preferences.edit().putString("language", it).apply()
                        language = it
                    }
                }
                if (result == null) {
                    Text(resources.getString(R.string.title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(resources.getString(R.string.description))
                    if (job != null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(resources.getString(R.string.progress) + " · $completed / 3")
                    }
                    if (state.isNotEmpty()) Text("display-check.txt · $state")
                    if (message != 0) Text(resources.getString(message), color = MaterialTheme.colorScheme.error)
                    Button(onClick = { if (job == null) start() else stop() }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(resources.getString(if (job == null) R.string.start else R.string.stop))
                    }
                    if (job == null) OutlinedButton({
                        context.startActivity(android.content.Intent(context,PortalActivity::class.java))
                    },Modifier.fillMaxWidth()) { Text(portalTitle.localized(resources.configuration.locales[0].language)) }
                    key(manager.activeNetwork) { PathPanel(resources.configuration.locales[0].language) }
                    var counter by remember { mutableIntStateOf(0) }
                    var samples by remember(counter, info) { mutableStateOf(emptyMap<Fact,String>()) }
                    if (job == null) {
                        TextButton(onClick = { counter++ }) {
                            Text("Check sensors offline|离线检测传感器|Comprobar sensores sin conexión|Sensoren offline prüfen|Sensörleri çevrimdışı denetle".localized(resources.configuration.locales[0].language))
                        }
                        LaunchedEffect(counter, info) {
                            if (counter > 0) samples = context.readSensors()
                        }
                    }
                    DeviceInfoPanel(resources, info.copy(snapshot = info.snapshot.copy(facts = info.snapshot.facts + samples)))
                } else {
                    val actions: @Composable () -> Unit = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button({ start() }, Modifier.weight(1f)) { Text(resources.getString(R.string.rerun)) }
                            TextButton({ stop() }, Modifier.weight(1f)) { Text(resources.getString(R.string.clear)) }
                        }
                        DeviceInfoPanel(resources, info)
                        Text(resources.getString(R.string.privacy), style = MaterialTheme.typography.bodySmall)
                    }
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            ResultPanel(resources, result, Modifier.weight(1f),::export)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { actions() }
                        }
                    } else {
                        ResultPanel(resources, result, Modifier.fillMaxWidth(),::export)
                        actions()
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageMenu(res: Resources, current: String, select: (String) -> Unit) {
    val options = mapOf("" to res.getString(R.string.system), "en" to "English", "zh" to "中文", "es" to "Español", "de" to "Deutsch", "tr" to "Türkçe")
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }) { Text(options.getValue(current) + " ▾") }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (tag, name) ->
                DropdownMenuItem(text = { Text(if (tag == current) "✓  $name" else name) }, onClick = {
                    select(tag)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun DeviceInfoPanel(res: Resources, info: DeviceInfo) {
    val unknown = res.getString(R.string.unknown)
    val lang = res.configuration.locales[0].language
    val data = buildList {
        add(R.string.network to when (info.transport) {
            "W" -> "Wi-Fi"
            "E" -> res.getString(R.string.ethernet)
            "O" -> res.getString(R.string.other)
            else -> unknown
        })
        if (info.transport == "W") {
            add(R.string.band to when (info.band) {
                24 -> "2.4 GHz"
                5, 6 -> info.band.toString() + " GHz"
                else -> unknown
            })
            add(R.string.signal to (info.dbm?.let { "$it dBm" } ?: unknown))
        }

    }
    Surface(shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(res.getString(R.string.info), style = MaterialTheme.typography.titleMedium)
            HardwarePanel(info.snapshot.facts,lang)
            val rows = data.map { res.getString(it.first) to it.second } +
                info.snapshot.facts.filterKeys { it < Fact.Bluetooth }.reportRows(lang) +
                info.snapshot.local.filterNot { it.first == "RSSI" || it.first.startsWith("Network|") }
                    .map { it.first.localized(lang) to it.second.localized(lang) }
            SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { (key, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(key, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, Modifier.weight(1f), textAlign = TextAlign.End)
                }
            }
            } }
        }
    }
}

@Composable
private fun ResultPanel(res: Resources, result: Receipt, modifier: Modifier, export:(String,Long)->Unit) {
    val remaining by produceState(600, result) {
        do {
            value = ((result.expiresAt - elapsedMillis() + 999L) / 1000L).coerceIn(0, 600).toInt()
            delay(1000)
        } while (value > 0)
    }
    val valid = result.times.count { it != null }
    Surface(modifier = modifier, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(res.getString(R.string.success) + " · $valid / 3", style = MaterialTheme.typography.titleLarge)
            Text(result.times.joinToString("   ·   ") { value -> value?.let { "$it ms" } ?: "—" })
            if (valid < 3) Text(res.getString(R.string.partial), style = MaterialTheme.typography.bodySmall)
            if (result.code.split(':').getOrNull(5) == "2") Text(res.getString(R.string.clock), style = MaterialTheme.typography.bodySmall)
            Text(res.getString(R.string.handoff), textAlign = TextAlign.Center)
            val lang = res.configuration.locales[0].language
            var detailed by remember(result) { mutableStateOf(false) }
            var showCode by remember(result,detailed) { mutableStateOf(false) }
            if (result.extended != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Include device details (Android 0.9.10+)|附带设备明细（安卓 0.9.10+）|Incluir datos del dispositivo (Android 0.9.10+)|Gerätedetails mitsenden (Android 0.9.10+)|Cihaz bilgilerini ekle (Android 0.9.10+)".localized(lang), Modifier.weight(1f))
                    Switch(detailed,{detailed=it})
                }
                if (detailed) Text("Includes model, system, storage and network metrics. No addresses.|含型号、系统、存储及网络指标，不含网络地址。|Incluye modelo, sistema, espacio y red sin direcciones.|Modell, System, Speicher und Netzwerte ohne Adressen.|Model, sistem, depolama ve ağ ölçümleri dahil. Adresler hariç.".localized(lang), style=MaterialTheme.typography.bodySmall)
            }
            val extra = result.extended?.takeIf { detailed }
            TextButton({export(extra?.first ?: result.code,result.expiresAt)}) {
                Text("Save result file|保存结果文件|Guardar archivo|Datei speichern|Dosyayı kaydet".localized(lang))
            }
            (extra?.second ?: result.bitmap)?.let {
                Image(it.asImageBitmap(), res.getString(R.string.qr), Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f),
                    filterQuality = FilterQuality.None)
            }
            if (detailed && !showCode) TextButton({showCode=true}) {
                Text("Show code|查看结果码|Mostrar código|Code anzeigen|Kodu göster".localized(lang))
            } else SelectionContainer {
                Text(extra?.first ?: result.code, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
            }
            Text(res.getString(R.string.remaining) + " · " + String.format(Locale.ROOT, "%d:%02d", remaining / 60, remaining % 60),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable private fun SettingsLinks(context:Context,lang:String) {
    var open by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    val title="System settings|系统设置|Ajustes del sistema|Systemeinstellungen|Sistem ayarları".localized(lang)
    IconButton({open=true;blocked=false},Modifier.size(48.dp)) {
        Icon(Icons.Filled.Settings,contentDescription=title,modifier=Modifier.size(22.dp))
    }
    if(open) AlertDialog(onDismissRequest={open=false},title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Open a system page on this display. Only enable debugging on your own device. Turn it off when finished.|仅打开本机系统页面。仅在自己的设备上启用调试，用完请关闭。|Activa la depuración solo en tu dispositivo y desactívala al terminar.|Debugging nur am eigenen Gerät aktivieren und danach ausschalten.|Yalnızca kendi cihazınızda hata ayıklamayı açın ve işiniz bitince kapatın.".localized(lang))
            val links=listOf(
                android.provider.Settings.ACTION_WIFI_SETTINGS to "Wi-Fi",
                android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS to "About device|关于设备|Acerca del dispositivo|Geräteinformationen|Cihaz hakkında".localized(lang),
                android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS to "Developer options|开发者选项|Opciones de desarrollador|Entwickleroptionen|Geliştirici seçenekleri".localized(lang),
                android.provider.Settings.ACTION_SETTINGS to title
            )
            links.forEach { (action,label) ->
                TextButton({
                    blocked=try {
                        context.startActivity(android.content.Intent(action))
                        false
                    } catch(_:android.content.ActivityNotFoundException) { true }
                      catch(_:SecurityException) { true }
                },Modifier.fillMaxWidth()) { Text(label) }
            }
            if(blocked) Text("Page unavailable. Ask the owner or manufacturer.|系统未开放此页面，请联系管理员或厂商。|Consulta al administrador o fabricante.|Bitte Administrator oder Hersteller fragen.|Yöneticiye veya üreticiye danışın.".localized(lang),color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton({open=false}) { Text("OK|确定|Aceptar|OK|Tamam".localized(lang)) }})
}

private const val portalTitle="Portal diagnostics|认证页诊断|Diagnóstico del portal|Portaldiagnose|Portal tanısı"

class PortalActivity : ComponentActivity() {
    private var revision by mutableIntStateOf(0)
    override fun onResume() {
        super.onResume()
        revision++
    }
    @Suppress("DEPRECATION")
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val ctx=this@PortalActivity
            val locale=getSharedPreferences("display-agent",Context.MODE_PRIVATE).getString("language","").orEmpty()
            val config=Configuration(LocalConfiguration.current)
            if(locale.isNotBlank()) config.setLocale(Locale.forLanguageTag(locale))
            val res=createConfigurationContext(config).resources
            val lang=res.configuration.locales[0].language
            val permission=android.Manifest.permission.BLUETOOTH_CONNECT
            val fine=android.Manifest.permission.ACCESS_FINE_LOCATION
            val ask=androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { revision++ }
            var requestedName by remember { mutableStateOf(false) }
            var denied by remember { mutableStateOf(false) }
            val locate=androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
                    requestedName=it[fine]==true
                    denied=!requestedName
                    revision++
                }
            var state by remember { mutableStateOf<PortalState?>(null) }
            var granted by remember { mutableStateOf(false) }
            var showName by remember { mutableStateOf(false) }
            var failed by remember { mutableStateOf(false) }
            LaunchedEffect(revision) {
                ctx.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while(isActive) {
                        granted=Build.VERSION.SDK_INT<31 || checkSelfPermission(permission)==0
                        showName=requestedName && checkSelfPermission(fine)==0
                        val bt=granted
                        val ssid=showName
                        state=withContext(Dispatchers.IO) { runCatching { ctx.portalState(lang,bt,ssid) }.getOrNull() }
                        failed=state==null
                        delay(5000)
                    }
                }
            }
            MaterialTheme(colorScheme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(primary=Color(0xffbc1424))) {
                ExitHeader(ctx) { Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(22.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text("SmartFrameLab · "+portalTitle.localized(lang),style=MaterialTheme.typography.headlineSmall)
                        state?.let { Text(it.summary) }
                        Text("Local diagnostics only. No sign-in or password required.|仅在本机检查，无需登录或输入密码。|Diagnóstico local, sin contraseña.|Lokale Diagnose ohne Passwort.|Yerel tanı, parola gerekmez.".localized(lang))
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Button({revision++}) { Text("Refresh|刷新|Actualizar|Aktualisieren|Yenile".localized(lang)) }
                            OutlinedButton({finish()}) { Text("Close|关闭|Cerrar|Schließen|Kapat".localized(lang)) }
                        }
                        PortalResources(lang,revision)
                        PortalControls(state,lang,granted)
                        if(!granted && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH)) {
                            Text("Nearby devices permission lets this page read Bluetooth status.|允许读取蓝牙状态后，可请求系统开启蓝牙。|Permite leer el estado de Bluetooth.|Berechtigung für den Bluetooth-Status.|Bluetooth durumunu okumak için izin gerekir.".localized(lang))
                            OutlinedButton({ask.launch(permission)}) { Text("Check Bluetooth|检查蓝牙|Ver Bluetooth|Bluetooth prüfen|Bluetooth kontrolü".localized(lang)) }
                        }
                        if(failed) Text(res.getString(R.string.unknown))
                        if(state?.device?.transport=="W") {
                            TextButton({
                                denied=false
                                if(showName || checkSelfPermission(fine)==0) {
                                    requestedName=!showName
                                    if(!requestedName) state=null
                                    revision++
                                } else locate.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,fine))
                            }) {
                                Text((if(showName) "Hide SSID|隐藏网络名称|Ocultar SSID|SSID ausblenden|SSID gizle"
                                    else "Show SSID (precise location)|显示 Wi-Fi 名称（需精确定位权限）|Mostrar SSID (ubicación precisa)|SSID anzeigen (genauer Standort)|SSID göster (hassas konum)").localized(lang))
                            }
                            if(denied) Text("SSID hidden. Other checks still work.|网络名称已隐藏，其他检查仍可使用。|SSID oculto. Las demás pruebas siguen activas.|SSID verborgen. Andere Prüfungen bleiben aktiv.|SSID gizli. Diğer kontroller çalışır.".localized(lang))
                        }
                        state?.let { PortalDetails(it,lang) }
                    }
                    }
                }
            }
        }
    }
}

private fun exitDisplay(activity:android.app.Activity) {
    activity.getSystemService(android.app.ActivityManager::class.java).appTasks.forEach { task ->
        runCatching { task.finishAndRemoveTask() }
    }
    activity.finish()
}

class ExitActivity : android.app.Activity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        exitDisplay(this)
    }
}

@Composable internal fun ExitHeader(activity:android.app.Activity,body:@Composable ()->Unit) {
    val lang=activity.getSharedPreferences("display-agent",Context.MODE_PRIVATE)
        .getString("language","").orEmpty().ifBlank { LocalConfiguration.current.locales[0].language }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.align(Alignment.End).padding(end=12.dp),verticalAlignment=Alignment.CenterVertically) {
                if(activity is PortalActivity || activity is MainActivity) SettingsLinks(activity,lang)
                TextButton({exitDisplay(activity)}) {
                    Text("Exit diagnostics|退出诊断|Salir del diagnóstico|Diagnose beenden|Tanıdan çık".localized(lang))
                }
            }
            Box(Modifier.weight(1f)) { body() }
        }
    }
}
