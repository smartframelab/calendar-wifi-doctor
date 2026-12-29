package com.smartframelab.wifidoctor

import android.app.Application
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.webkit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.*
import android.net.*
import android.net.wifi.WifiInfo
import android.os.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.*
import java.net.HttpURLConnection
import java.text.DateFormat
import java.util.Date

private const val WEB = "https://smartframelab.com/tools/wifi-compatibility/"
internal const val CHECK = "https://smartframelab.com/wifi-check.txt"

class MainActivity : ComponentActivity() {
    private val state by viewModels<Doctor>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Languages.load(this)
        enableEdgeToEdge()
        setContent { App(state) }
    }
    override fun onResume() {
        super.onResume()
        state.refresh()
    }
    override fun onStop() {
        if (!isChangingConfigurations && state.running) state.stop()
        if(state.checkingService) state.cancelService()
        state.nearby.clear()
        super.onStop()
    }
}

class Doctor(app: Application) : AndroidViewModel(app) {
    val prefs = app.getSharedPreferences("doctor", Context.MODE_PRIVATE)
    val data = JSONObject(app.assets.open("catalog.json").bufferedReader().use { it.readText() })
    val devices = data.getJSONArray("devices")
    val stages = data.getJSONArray("stages")
    val routers = data.getJSONArray("routers")
    val outcomes = data.getJSONArray("outcomes")
    internal val spots = mutableStateMapOf<Int, Spot>()
    internal var calendarTrial by mutableStateOf(CalendarSession())
    internal var icsSummary by mutableStateOf<String?>(null)
    internal var stabilitySummary by mutableStateOf<String?>(null)
    internal var serviceSummary by mutableStateOf<String?>(null)
    internal var receipt by mutableStateOf<DisplayReceipt?>(null)
    internal val recentReceipts = ReceiptHistory()
    internal var diagnosticEpoch by mutableIntStateOf(0)
    internal var apKnown by mutableStateOf(false)
    internal var apGeneration by mutableIntStateOf(0)
    private var accessPoint:String? = null
    internal fun activeWifi() = network?.takeUnless { portal }
    internal var task by mutableIntStateOf(0)
    internal var trialId by mutableStateOf(newTrialId())
    internal val taskLabel get() = listOf(tr("Calendar event"), tr("New photo"), tr("First activation"))[task]
    internal val activated get() = task==2 && 1 in answers
    fun chooseTask(next:Int) {
        if(task==next) return
        task=next
        val retained=evidence?.copy(delivered=null)
        clearComparison()
        evidence=retained
    }
    var index by mutableIntStateOf(-1)
    var router by mutableIntStateOf(0)
    val model get() = devices.optJSONObject(index)
    val web get() = model?.let { WEB + "?q=" + Uri.encode(it.getString("name")) } ?: WEB
    var answers by mutableStateOf(listOf(0,0,0))
    var testingStep by mutableIntStateOf(-1)
        private set
    private val snapshots = mutableStateMapOf<Int,String>()
    var hosting by mutableStateOf(prefs.getBoolean("hosting",false))
        private set
    internal var previousDelivery by mutableStateOf<Boolean?>(null)
        private set
    private fun archiveAddress() {
        evidence?.delivered?.let { previousDelivery=it }
        evidence=null
    }
    internal fun recordDelivery(arrived:Boolean) {
        previousDelivery=null
        evidence=evidence?.copy(delivered=arrived)
    }
    fun changeHost(value:Boolean) {
        if (running || value == hosting) return
        disconnect()
        hosting = value
        prefs.edit().putBoolean("hosting",value).apply()
        stop()
        cancelService()
        archiveAddress()
        nearby.clear()
    }
    fun stepResult(i:Int) = snapshots[i]
    fun clearComparison() {
        if (testingStep >= 0) stop()
        answers=listOf(0,0,0)
        snapshots.clear()
        previousDelivery=null
        evidence=null
        receipt=null
        serviceSummary=null
        trialId = newTrialId()
    }
    fun resetDiagnosis() {
        stop()
        cancelService()
        clearComparison()
        forgetDisplay()
        nearby.clear()
        diagnosticEpoch++
        spots.clear()
        icsSummary=null
        stabilitySummary=null
        calendarTrial=CalendarSession()
    }
    val advice get() = when {
        answers.all { it==0 } && evidence?.delivered==true -> "You confirmed delivery. Repeat after a change.|已确认本次送达。调整设置后可重复此检查。|Entrega confirmada. Repite tras un cambio.|Empfang bestätigt. Nach Änderungen erneut prüfen.|Teslimat doğrulandı. Değişiklikten sonra tekrarlayın.".localized(Languages.choice.takeUnless { it=="auto" } ?: java.util.Locale.getDefault().language)
        answers.all { it==0 } && evidence?.delivered==false -> tr("Compare with a hotspot")
        activated -> tr("Activation succeeded. Keep the display paired. Choose an event or photo to test delivery.")
        task==2 && answers.take(2).all { it!=0 } -> tr("Check the setup code, account and service status before trying again.")
        task==2 -> tr("Try setup once per network. Stop as soon as the display activates.")
        hosting && answers[1]==0 -> tr("Check the display over the hotspot. Record only the selected task.")
        else -> tr(data.getJSONObject("results").getString(answers.joinToString("")))
    }
    internal fun findings(includeReceipt:Boolean=true) = listOfNotNull(
        calendarTrial.report(), icsSummary, if(includeReceipt) receipt?.description() else null, stabilitySummary, serviceSummary, placementSummary(spots)
    )
    private var stack by mutableStateOf(listOf(Page.CHECK))
    internal val page get()=stack.last()
    internal val selected get()=stack.last { it.ordinal<4 }.ordinal
    internal var sheet by mutableStateOf("")
    internal var wirelessTarget by mutableStateOf("")
    internal var paired by mutableStateOf(false)
    internal var linked by mutableStateOf<WirelessInfo?>(null)
    internal var wirelessEpoch by mutableIntStateOf(0)
    internal val remembered=RememberedStore(app)
    internal var hasSaved by mutableStateOf(remembered.available)
    internal var reconnecting by mutableStateOf(false)
    internal var usbDisplay by mutableStateOf<String?>(null)
    internal fun forgetDisplay() {
        remembered.forget()
        hasSaved=false
        disconnect()
    }
    internal fun disconnect(manual:Boolean=true) {
        if(manual && hasSaved) remembered.automatic=false
        reconnecting=false
        if(sheet.startsWith("Wireless")) sheet=""
        wirelessTarget=""
        wirelessEpoch++
        paired=false
        linked=null
    }
    internal fun go(target:Page) {
        sheet=""
        stack=stack.visit(target)
    }
    internal fun back() {
        sheet=""
        if(stack.size>1) stack=stack.dropLast(1)
    }
    var filter by mutableStateOf("")
    internal var evidence by mutableStateOf<ScreenEvidence?>(null)
    internal val nearby = Nearby(app)
    fun startDiscovery() {
        refresh()
        if(!portal) manager.lan(network)?.let { nearby.start(it) }
    }
    var config by mutableStateOf(listOf<String>())
    var query by mutableStateOf("")
    var theme by mutableIntStateOf(prefs.getInt("theme",0))
    var save by mutableStateOf(prefs.getBoolean("save",false))
    var metrics by mutableStateOf(if (save) prefs.getString("metrics","").orEmpty() else "")
    var last by mutableStateOf(prefs.getString("last","").orEmpty())
    var running by mutableStateOf(false)
    internal var attempts by mutableStateOf(emptyList<Attempt>())
    val samples get() = attempts.map { it.ms }
    val median: Int? get() = ProbeResult.median(samples)
    val summary get() = when {
        running -> tr("Completed") + " · " + attempts.size + "/" + ProbeResult.count
        attempts.isEmpty() -> tr("No phone check recorded")
        else -> ProbeResult.summary(attempts)
    }
    var portal by mutableStateOf(false)
    val guidance get() = when {
        portal -> tr("Open Wi-Fi settings and complete sign-in before checking this network.")
        !connected -> tr("Choose a Wi-Fi network in Settings to check this phone.")
        running -> tr("Stay on this Wi-Fi network until the check finishes.")
        else -> ProbeResult.guidance(attempts)
    }
    val report get() = buildList {
        add("Digital Calendar & Frame Wi-Fi Doctor")
        if(hosting) add(tr("Hotspot on this phone · hotspot probe skipped")) else if(snapshots.isEmpty()) add(tr("Current phone check") + " · $summary") else add(tr("Network labels chosen manually"))
        val lang=Languages.choice.takeUnless { it=="auto" } ?: java.util.Locale.getDefault().language
        add("Phone|手机实测|Teléfono|Telefon|Telefon".localized(lang)+" · "+listOfNotNull(band,radio,linkRadio.security?.let(::tr)).joinToString(" "))
        evidence?.let { item ->
            add("Display settings confirmed|已核对日历设置|Datos confirmados|Displaydaten bestätigt|Ekran doğrulandı".localized(lang))
            addAll(item.observations(lang))
        }
        previousDelivery?.let { add(previousLabel(it).localized(lang)) }
        linked?.let { device ->
            add("Android · "+device.android)
            addAll(device.health?.lines(lang).orEmpty())
            device.installed?.let { add("Display Agent · #$it") }
        }
        addAll(findings())
        add("Interpretation|分析建议|Interpretación|Einschätzung|Yorum".localized(lang)+" · "+compatibility())
        add(taskLabel)
        answers.take(if(task==2) 2 else 3).forEachIndexed { i, answer ->
            if (activated && answer==0) return@forEachIndexed
            val label=stages.getJSONObject(i).getString("name")
            add(ProbeResult.reportLine(tr(label),tr(outcomes.getString(answer)),snapshots[i]?.substringAfter(" · ")))
        }
        add(advice)
        add(WEB)
    }.joinToString("\n\n")

    private val manager = app.getSystemService(ConnectivityManager::class.java)
    private var network: Network? = null
    private var job: Job? = null
    var connected by mutableStateOf(false)
    var status by mutableStateOf(tr("Unavailable"))
    internal var linkRadio by mutableStateOf(Radio(0, null))
        private set
    var routeGeneration by mutableIntStateOf(0)
        private set
    val band get() = linkRadio.band
    val radio get() = linkRadio.summary
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
    }
    init { manager.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper())) }
    override fun onCleared() { nearby.clear(); manager.unregisterNetworkCallback(callback) }

    var ssid by mutableStateOf("")
    var service by mutableStateOf("")
    var checkingService by mutableStateOf(false)
    private var serviceJob:Job?=null
    fun cancelService() {
        serviceJob?.cancel()
        checkingService=false
        service=""
    }
    fun testService(input:String) {
        refresh()
        val route=network ?: return
        if(portal || checkingService || running) return
        val url=ProbeResult.serviceURL(input) ?: return
        checkingService=true
        service=""
        serviceJob=viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    try { traceService(route, url) }
                    catch (_: IllegalArgumentException) { tr("Check the HTTPS address and port.") }
                    catch (_: SecurityException) { tr("Network access denied.") }
                }
                if(manager.activeNetwork==route) service="GET $url\n$result"
            } finally { if(isActive) checkingService=false }
        }
    }

    @Suppress("DEPRECATION")
    fun refresh() {
        val active = manager.activeNetwork
        val caps = manager.getNetworkCapabilities(active)
        val wifi = active?.takeIf { caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        portal = wifi != null && caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        if (network != wifi) routeGeneration++
        if (network != wifi || portal) {
            if(paired || sheet.startsWith("Wireless")) disconnect(manual=false)
            archiveAddress()
            serviceSummary = null
            stabilitySummary = null
            stop()
            cancelService()
            nearby.clear(changed=true)
        }
        network = wifi
        connected = wifi != null
        status = when {
            wifi == null || caps == null -> tr("No active Wi-Fi path")
            portal -> tr("Sign in required")
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> tr("Internet validated")
            else -> tr("Internet unconfirmed")
        }
        val local=if(connected) runCatching {
            getApplication<Application>().getSystemService(android.net.wifi.WifiManager::class.java).connectionInfo
        }.getOrNull() else null
        val info = if (Build.VERSION.SDK_INT >= 31 && connected) caps?.transportInfo as? WifiInfo ?: local else local
        ssid=local?.ssid?.takeUnless { it==android.net.wifi.WifiManager.UNKNOWN_SSID }?.trim('"').orEmpty()
        val link = manager.lan(wifi)?.let(manager::getLinkProperties)
        if(evidence?.space != getApplication<Application>().space(activeWifi())) evidence=null
        val id = listOf(local?.bssid,info?.bssid).filterNotNull().firstOrNull {
            it.isNotBlank() && it != "02:00:00:00:00:00" && it!="00:00:00:00:00:00"
        }
        if(accessPoint != id) apGeneration++
        accessPoint=id
        apKnown=id!=null
        linkRadio = Radio.read(info)
        config = buildList {
            link?.interfaceName?.let { add(tr("Interface") + " · $it") }
            link?.linkAddresses?.forEach { add("IP · $it") }
            link?.routes?.filter { it.isDefaultRoute }?.mapNotNull { it.gateway?.hostAddress }?.distinct()?.forEach { add(tr("Gateway") + " · $it") }
            link?.dnsServers?.forEach { add("DNS · "+it.hostAddress) }
            link?.mtu?.takeIf { it>0 }?.let { add("MTU · $it bytes") }
            if (link!=null && Build.VERSION.SDK_INT>=28) add(tr("Private DNS ·") + " "+if(link.isPrivateDnsActive) tr("Active") else tr("Off"))
            if (link!=null) add(tr("Metered ·") + " "+if(manager.isActiveNetworkMetered) tr("Yes") else tr("No"))
            linkRadio.standard?.let { add(tr("Standard") + " · $it") }
            linkRadio.security?.let { add(tr("Security") + " · " + tr(it)) }
            linkRadio.tx?.let { add(tr("Transmit link") + " · $it Mbps") }
            linkRadio.rx?.let { add(tr("Receive link") + " · $it Mbps") }
            if (linkRadio.tx == null && linkRadio.rx == null) {
                info?.linkSpeed?.takeIf { it > 0 }?.let { add(tr("Wi-Fi link rate") + " · $it Mbps") }
            }
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add(tr("VPN on current route"))
        }
    }
    fun stop() {
        job?.cancel()
        testingStep=-1
        running = false
        attempts = emptyList()
    }
    fun start(step:Int = -1) {
        if (hosting && step == 1) return
        refresh()
        if (portal || running || checkingService) return
        val route = network ?: return
        stop()
        if(step>=0) snapshots.remove(step)
        testingStep=step
        running = true
        job = viewModelScope.launch {
            repeat(ProbeResult.count) {
                val attempt = withContext(Dispatchers.IO) {
                    ProbeResult.measure { route.openConnection(java.net.URL(CHECK)) as HttpURLConnection }
                }
                ensureActive()
                if (manager.activeNetwork != route) {
                    stop()
                    refresh()
                    return@launch
                }
                attempts = attempts + attempt
            }
            running = false
            if(step>=0) snapshots[step]=DateFormat.getTimeInstance().format(Date())+" · "+summary
            testingStep=-1
            if (save) {
                last = (listOf(DateFormat.getDateTimeInstance().format(Date())+" · "+summary)+last.lines().filter { it.isNotBlank() }).take(5).joinToString("\n")
                metrics = appendCheck(metrics, CheckStats.from(attempts))
                prefs.edit().putString("last",last).putString("metrics",metrics).apply()
            }
        }
    }

}

@Composable
internal fun largeType() = LocalDensity.current.fontScale >= 1.3f

@Composable
internal fun ToolRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (largeType()) 1 else 2,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable private fun App(d: Doctor) {
    val dark = d.theme == 2 || (d.theme == 0 && isSystemInDarkTheme())
    val colors = if (dark) darkColorScheme(primary=Color(0xFFFF777E),secondaryContainer=Color(0xFF422629),onSecondaryContainer=Color(0xFFFFDBDE),onPrimary=Color.Black,background=Color(0xFF121214),surface=Color(0xFF202024))
        else lightColorScheme(primary=Color(0xFFCC0018),secondaryContainer=Color(0xFFFDECEE),onSecondaryContainer=Color(0xFF9B0015),background=Color(0xFFF4F4F7),surface=Color.White)
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window
        if (window != null) {
            val bars = androidx.core.view.WindowCompat.getInsetsController(window,view)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
        }
    }
    val names = listOf(tr("Check"),tr("Devices"),tr("Tools"),tr("Report"))
    val icons = listOf(Icons.Default.Home,Icons.Default.Search,Icons.Default.Build,Icons.Default.List,Icons.Default.Settings)
    MaterialTheme(colorScheme=colors) {
        val saved=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        androidx.activity.compose.BackHandler(d.page!=Page.CHECK && d.sheet.isEmpty()) { d.back() }
        ActiveSheet(d)
        Scaffold(bottomBar={
            val selectedTab=d.selected
            val measure = androidx.compose.ui.text.rememberTextMeasurer()
            val style = MaterialTheme.typography.labelSmall
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            val available = with(LocalDensity.current) { (maxWidth / names.size - 12.dp).toPx() }
            if (largeType() || names.any { measure.measure(it, style).size.width > available }) {
                val state = rememberLazyListState()
                LaunchedEffect(selectedTab) { state.scrollToItem(selectedTab) }
                LazyRow(Modifier.background(colors.surface).navigationBarsPadding().fillMaxWidth(),
                    state = state, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    itemsIndexed(names) { i, name ->
                        FilterChip(selected = selectedTab == i, onClick = { d.go(Page.entries[i]) },
                            label = { Text(name) }, modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp))
                    }
                }
            } else NavigationBar(containerColor=colors.surface) {
                names.forEachIndexed { i,name ->
                    NavigationBarItem(selectedTab==i,{ d.go(Page.entries[i]) },{ Icon(icons[i],null) },label={ Text(name,maxLines=1,softWrap=false,style=MaterialTheme.typography.labelSmall) },
                        colors=NavigationBarItemDefaults.colors(selectedIconColor=colors.primary,selectedTextColor=colors.primary,indicatorColor=colors.primary.copy(alpha=.09f)))
                }
            }
            }
        }) { insets ->
            saved.SaveableStateProvider(d.page.name) {
                val scroll = rememberScrollState()
                Column(Modifier.padding(insets).fillMaxSize().then(if(d.page==Page.DEVICES) Modifier else Modifier.verticalScroll(scroll)).imePadding()
                    .padding(horizontal=16.dp,vertical=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        if(d.page==Page.CHECK) {
                            LabSignature()
                            Spacer(Modifier.weight(1f))
                        } else {
                            if(d.page==Page.SETTINGS || d.page==Page.HOTSPOT)
                                IconButton({d.back()}) { Icon(Icons.AutoMirrored.Filled.ArrowBack,uiText("Back|返回|Atrás|Zurück|Geri")) }
                            Text(when(d.page) {
                                Page.SETTINGS -> tr("Settings")
                                Page.HOTSPOT -> if(d.task==2) tr("First activation") else tr("Compare with a hotspot")
                                else -> names[d.selected]
                            },Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                        }
                        if(d.page==Page.SETTINGS) ThemeMenu(d)
                        else IconButton({d.go(Page.SETTINGS)}) { Icon(Icons.Default.Settings,tr("Open settings")) }
                    }
                    if(d.reconnecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(d.paired) Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton({d.sheet="Wireless"},Modifier.weight(1f)) {
                            Text(d.linked?.let { it.model+" · Android "+it.android } ?: uiText("Paired · Connect|已配对 · 继续连接|Vinculado · Conectar|Gekoppelt · Verbinden|Eşlendi · Bağlan"))
                        }
                        TextButton({d.disconnect()}) { Text(uiText("Disconnect|断开连接|Desconectar|Trennen|Bağlantıyı kes")) }
                    }
                    if(!d.paired && d.page in listOf(Page.CHECK,Page.TOOLS,Page.REPORT)) CurrentDisplay(d)
                    when(d.page) {
                        Page.CHECK -> Check(d)
                        Page.DEVICES -> Devices(d)
                        Page.TOOLS -> Tools(d)
                        Page.HOTSPOT -> Hotspot(d)
                        Page.REPORT -> {

                            d.linked?.let { device -> Panel {
                                DeviceReadings(device)
                            } }
                            Panel {
                                Heading(d.taskLabel)
                                d.previousDelivery?.let { Text(uiText(previousLabel(it))) }
                                Text(d.advice)
                                TextButton({ d.go(Page.CHECK) }) { Text(uiText(continueCheck)) }
                                if(d.hosting) Text(tr("Hotspot on this phone · probe skipped"),color=colors.primary)
                            }
                            d.receipt?.let { sample ->
                                Panel {
                                    Text(sample.description(showRadio=true))
                                    HardwarePanel(sample.details,reportLanguage())
                                    sample.details.filterKeys { it < Fact.Bluetooth }.reportRows(reportLanguage()).forEach { (key,value) -> CopyLine("$key · $value") }
                                }
                            }
                            EvidencePanel(d)
                            PhoneReport(d)
                            Panel {
                                Heading(d.taskLabel)
                                repeat(if(d.task==2) 2 else 3) { i ->
                                    if (d.activated && d.answers[i]==0) return@repeat
                                    ToolRow {
                                        Text(tr(d.stages.getJSONObject(i).getString("name")), Modifier.weight(1f))
                                        Text(if(d.answers[i]==0) tr("Display untested") else tr(d.outcomes.getString(d.answers[i])),fontWeight=FontWeight.SemiBold)
                                    }
                                    d.stepResult(i)?.let { Text(tr("Phone ·") + " "+it,style=MaterialTheme.typography.bodySmall) }
                                }
                            }
                            d.findings(includeReceipt=false).forEach { Panel { Text(it) } }
                            if (!d.running) ExportPreview(d.report)
                            ResetButton(d)
                            if (d.save && d.last.isNotBlank()) CheckHistory(d)
                            else Panel {
                                Heading(tr("Recent phone checks"))
                                if (d.save) Text(tr("Save two new checks to compare them. Older summaries are read-only."))
                                else {
                                    Text(tr("Enable history in Settings to compare up to five phone checks."))
                                    TextButton({ d.go(Page.SETTINGS) }) { Text(tr("Settings")) }
                                }
                            }
                        }
                        Page.SETTINGS -> Settings(d)
                    }
                }
            }
        }
    }
}

@Composable internal fun Panel(content:@Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}

@Composable internal fun Heading(text:String) = Text(text,Modifier.semantics { heading() },style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
// Same geometry as SmartFrameLab /brand/icon.svg, with extra weight at small sizes.
@Composable private fun LabSignature() {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.heightIn(min = 48.dp).clickable(onClickLabel = tr("Open SmartFrameLab website")) {
            openLink(context, "https://smartframelab.com/")
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Canvas(Modifier.size(25.dp)) {
            val unit = size.width / 150f
            val frames = androidx.compose.ui.graphics.Path().apply {
                moveTo(8*unit,108*unit)
                lineTo(8*unit,8*unit)
                lineTo(108*unit,8*unit)
                moveTo(42*unit,42*unit)
                lineTo(142*unit,42*unit)
                lineTo(142*unit,142*unit)
                lineTo(42*unit,142*unit)
            }
            drawPath(frames, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 5*unit, cap = androidx.compose.ui.graphics.StrokeCap.Square))
            drawRect(Color(0xFFD84A3A), androidx.compose.ui.geometry.Offset(127*unit,127*unit),
                androidx.compose.ui.geometry.Size(15*unit,15*unit))
        }
        Text("SMARTFRAMELAB", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
    }
}

private fun openLink(context: Context, url: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    catch (_: ActivityNotFoundException) { android.widget.Toast.makeText(context,tr("No browser available"),0).show() }
}

@Composable private fun Link(text:String,url:String) {
    val context = LocalContext.current
    TextButton({ openLink(context, url) }) { Text("$text ↗") }
}

@Composable internal fun QuickTool(title:String,icon:Int,open:()->Unit) {
    Surface(onClick=open,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(17.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(androidx.compose.ui.res.painterResource(icon),null,Modifier.size(25.dp),tint=MaterialTheme.colorScheme.primary)
            Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable private fun ResponseChart(samples:List<Int?>) {
    val accent=MaterialTheme.colorScheme.primary
    val max=samples.filterNotNull().maxOrNull()?.coerceAtLeast(1) ?: return
    val description = samples.mapIndexed { i, ms ->
        tr("Request") + " ${i+1}: " + (ms?.let { "$it ms" } ?: tr("Failed"))
    }.joinToString(", ")
    Canvas(Modifier.fillMaxWidth(.78f).height(38.dp).semantics { contentDescription = description }) {
        var prev:Offset?=null
        samples.forEachIndexed { index,value ->
            val point=if(value==null) null else Offset(index*size.width/(ProbeResult.count-1),size.height*(1f-value.toFloat()/max))
            if(point!=null) {
                prev?.let {drawLine(accent,it,point,2.dp.toPx(),StrokeCap.Round)}
                drawCircle(accent,3.dp.toPx(),point)
            }
            prev=point
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Check(d:Doctor) {
    val accent=MaterialTheme.colorScheme.primary
    JourneyPanel(d)
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if(!d.hosting) Surface(onClick={d.sheet="Network"},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal=18.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.wifi),null,Modifier.size(28.dp),tint=accent)
            Column(Modifier.weight(1f)) {
                Heading(d.ssid.ifBlank { if(d.connected) tr("Current Wi-Fi") else tr("Wi-Fi offline") })
                Text(listOf(d.status,d.band,d.radio.substringAfterLast(" · ")).filter{it.isNotBlank()}.joinToString(" · "),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›",fontSize=24.sp)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        if(d.hosting) Icon(androidx.compose.ui.res.painterResource(R.drawable.tool_hotspot),null,
            Modifier.padding(end=12.dp).size(24.dp),tint=accent)
        Text(tr("This phone hosts the hotspot"),Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
        Switch(d.hosting,{d.changeHost(it)},enabled=!d.running)
    }
    key(d.hosting,d.routeGeneration) { PathPanel(reportLanguage(),d.hosting) }
    if(!d.hosting) TextButton({expanded=!expanded}) { Text((if(expanded) "−  " else "+  ")+tr("Run Wi-Fi check")) }
    if (!d.hosting && (expanded || d.running)) Panel {
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
            val fraction = d.samples.size.toFloat() / ProbeResult.count
            if (largeType()) {
                if (d.running) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                else d.median?.let { Text("$it ms", style = MaterialTheme.typography.headlineMedium) }
            } else Box(Modifier.size(124.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                    val stroke=Stroke(6.dp.toPx(),cap=StrokeCap.Round)
                    drawArc(accent.copy(alpha=.10f),135f,270f,false,style=stroke)
                    if(fraction>0) drawArc(accent,135f,270f*fraction,false,style=stroke)
                }
                when {
                    d.running -> Text("\${d.samples.size}/\${ProbeResult.count}", Modifier.clearAndSetSemantics { })
                    d.median != null -> Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(d.median.toString(),fontSize=if ((d.median ?: 0) >= 1000) 22.sp else 32.sp,fontWeight=FontWeight.SemiBold)
                        Text("ms")
                    }
                    else -> Icon(androidx.compose.ui.res.painterResource(R.drawable.wifi),null,Modifier.size(56.dp),tint=accent)
                }
            }
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Heading(when {
                d.running -> tr("Checking Wi-Fi…")
                d.portal -> tr("Sign in to Wi-Fi")
                !d.connected -> tr("Wi-Fi offline")
                d.samples.isEmpty() -> tr("Ready to check")
                d.median == null -> tr("No verified replies")
                d.samples.any { it == null } -> tr("Some requests failed")
                else -> tr("Median response")
            }) }
            if(d.running || d.samples.isNotEmpty()) CopyLine(d.summary)
            if(d.samples.isNotEmpty()) ResponseChart(d.samples)
            if(!d.running && d.attempts.isNotEmpty()) TextButton({d.sheet="Requests"}) {Text(tr("Request details  ›"))}
        }
        Button({ if(d.running) d.stop() else d.start() },Modifier.fillMaxWidth().heightIn(min=54.dp),enabled=d.connected && !d.portal && !d.checkingService) {
            Text(if(d.running) tr("Stop") else if(d.samples.isEmpty()) tr("Run Wi-Fi check") else tr("Check again"))
        }
        Text(d.guidance,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!d.connected || d.portal) TextButton({d.sheet="Network"}) { Text(tr("Open network details")) }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ToolSheet(d: Doctor, sheet: String, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest=dismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(bottom=20.dp)) {
            when(sheet) {
                "Network" -> CurrentWifi(d)
                "Requests" -> Requests(d)
                else -> ServiceCheck(d)
            }
            TextButton(dismiss,Modifier.align(Alignment.End).padding(end=16.dp)){Text(tr("Done"))}
        }
    }
}

@Composable private fun Requests(d:Doctor) {
    Panel {
        Heading(tr("Requests ·") + " "+d.attempts.size)
        CopyLine("GET "+CHECK)
        d.attempts.forEachIndexed { i,a ->
            CopyLine(listOfNotNull("#"+(i+1),a.code?.let{"HTTP $it"},a.elapsed?.let{"$it ms"},a.reason?.let(::tr) ?: a.failure?.label?.let(::tr) ?: tr("Verified")).joinToString(" · "))
        }
    }
}

@Composable private fun ServiceCheck(d:Doctor) {
    Panel {
        Heading(tr("Test a service"))
        var address by remember { mutableStateOf("") }
        DisposableEffect(d) { onDispose { d.cancelService() } }
        val url=ProbeResult.serviceURL(address)
        TextField(address,{address=it; d.service=""},Modifier.fillMaxWidth(),singleLine=true,enabled=!d.checkingService,
            label={Text(tr("HTTPS address"))},placeholder={Text("https://example.com/health")})
        TextButton({ address = CHECK; d.service = "" }, enabled = !d.checkingService) { Text(tr("Use SmartFrameLab test URL")) }
        if(!d.connected || d.portal) Text(d.guidance)
        Text(tr("One GET request. Use a public health endpoint without credentials or query parameters."),style=MaterialTheme.typography.bodySmall)
        Button({d.testService(address)},enabled=url!=null && d.connected && !d.portal && !d.running && !d.checkingService) {
            Text(if(d.checkingService) tr("Checking…") else tr("Send GET"))
        }
        if (d.checkingService) TextButton({ d.cancelService() }) { Text(tr("Cancel")) }
        if (d.service.isNotEmpty()) CopyLine(d.service)
    }
}

@Composable private fun CopyLine(value:String) {
    val context=LocalContext.current
    Row(Modifier.fillMaxWidth().heightIn(min=40.dp).clickable(onClickLabel=tr("Copy")) {
        val clip=ClipData.newPlainText("Wi-Fi Doctor",value)
        if(Build.VERSION.SDK_INT>=33) clip.description.extras=PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        if(Build.VERSION.SDK_INT<33) android.widget.Toast.makeText(context,tr("Copied"),0).show()
    },verticalAlignment=Alignment.CenterVertically) {
        Text(value,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
        Icon(androidx.compose.ui.res.painterResource(R.drawable.copy_result),tr("Copy"),Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun CurrentWifi(d:Doctor) {
    val context=LocalContext.current
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){d.refresh()}
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(tr("Current Wi-Fi"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            IconButton({d.refresh()}) { Icon(Icons.Default.Refresh,tr("Refresh")) }
        }
        Text(d.status)
        if(d.connected) {
            if(d.ssid.isNotBlank()) CopyLine(tr("Network ·") + " "+d.ssid)
            else if(context.checkSelfPermission(ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Text(tr("Android may require precise location to show the network name."),style=MaterialTheme.typography.bodySmall)
                TextButton({permission.launch(arrayOf(ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION))}){Text(tr("Show Wi-Fi name"))}
            } else Text(tr("Name hidden by Android. Check location settings."))
            CopyLine(listOf(d.band,d.radio).filter{it.isNotBlank()}.joinToString(" · ").ifBlank{tr("Radio details unavailable")})
            var more by remember { mutableStateOf(false) }
            val primary=d.config.filter { it.startsWith(tr("Gateway")) || it.startsWith("DNS") || it.startsWith("IP") && !it.contains(":") }
            primary.forEach { CopyLine(it) }
            if(d.config.size>primary.size) {
                TextButton({more=!more}) { Text(if(more) tr("Less") else tr("More network details")) }
                if(more) (d.config-primary.toSet()).forEach {CopyLine(it)}
            }
        }
        val supported = d.model?.optString("band")
        if ((supported=="single" && d.band=="5 GHz") ||
        (supported in listOf("single","dual") && d.band=="6 GHz")) {
            Text(tr("This phone uses") + " "+d.band+". Check whether your router also offers 2.4 GHz for the display. Both bands may share a name.")
        }
        TextButton({ context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) }) { Text(tr("Open Wi-Fi settings")) }
    }
}

internal fun JSONObject.bands() = when(getString("band")) {
    "single" -> tr("2.4 GHz only")
    "listed24" -> tr("2.4 GHz listed · 5 GHz unclear")
    "dual" -> tr("2.4 and 5 GHz")
    else -> tr("Check model variant")
}

@Composable private fun Devices(d:Doctor) {
    var pending by remember { mutableIntStateOf(-1) }
    fun select(i:Int) {
        if(d.index>=0 && d.index!=i) d.resetDiagnosis()
        d.index=i
        d.query=""
        d.back()
    }
    if(pending>=0) AlertDialog(onDismissRequest={pending=-1},title={Text(uiText(newTarget))},
        text={Text(d.devices.getJSONObject(pending).getString("name"))},
        confirmButton={TextButton({select(pending)}) { Text(uiText(newTarget)) }},
        dismissButton={TextButton({pending=-1}) { Text(uiText("Cancel|取消|Cancelar|Abbrechen|İptal")) }})
    val tokens=d.query.lowercase().split(Regex("[^a-z0-9]+"))
    val matches = (0 until d.devices.length()).filter { index ->
        val device=d.devices.getJSONObject(index)
        val key=device.getString("name").lowercase().filter { it.isLetterOrDigit() }
        (d.filter.isEmpty() || d.filter==device.getString("band")) && tokens.all { key.contains(it) }
    }
    val groups=matches.sortedBy { d.devices.getJSONObject(it).getString("name").lowercase() }
        .groupBy { d.devices.getJSONObject(it).getString("name").take(1).uppercase() }
    val letters=groups.keys.toList()
    val state=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val focus=LocalFocusManager.current
    LaunchedEffect(d.query,d.filter) { state.scrollToItem(0) }
    fun jump(letter:String) {
        focus.clearFocus()
        val index=1+letters.takeWhile { it!=letter }.sumOf { 1+groups.getValue(it).size }
        scope.launch { state.scrollToItem(index) }
    }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f),state=state,verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    DeviceActions(d)
                    TextField(d.query,{ d.query=it },Modifier.fillMaxWidth(),singleLine=true,placeholder={ Text(tr("Brand or model")) },
                    shape=CircleShape,colors=TextFieldDefaults.colors(focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent,
                    focusedContainerColor=MaterialTheme.colorScheme.onSurface.copy(alpha=.06f),unfocusedContainerColor=MaterialTheme.colorScheme.onSurface.copy(alpha=.06f)))
                    val options = mapOf("" to tr("All models"),"dual" to tr("Dual band"),"single" to tr("2.4 GHz only"),"listed24" to tr("2.4 GHz listed"),"unknown" to tr("Unspecified"))
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        options.forEach { (key,label)-> FilterChip(shape=CircleShape,border=null,colors=FilterChipDefaults.filterChipColors(containerColor=MaterialTheme.colorScheme.surface,selectedContainerColor=MaterialTheme.colorScheme.primary,selectedLabelColor=MaterialTheme.colorScheme.onPrimary),selected=d.filter==key,onClick={d.filter=key},label={Text(label)}) }
                    }
                    Text(tr("Models") + " · " + matches.size + "/" + d.devices.length() + " · "+d.data.getString("checked"),style=MaterialTheme.typography.bodySmall)
                    if(matches.isEmpty()) TextButton({d.filter="";d.query=""}){Text(tr("Clear filters"))}
                }
            }
            groups.forEach { (letter,rows) ->
                item(key=letter) { Heading(letter) }
                items(rows,key={ it }) { i ->
                    val device = d.devices.getJSONObject(i)
                    ListItem({ Heading(device.getString("name")) },Modifier.clip(RoundedCornerShape(24.dp)).clickable {
                        if(d.index>=0 && d.index!=i) pending=i else select(i)
                    },supportingContent={ Text(device.bands()) }, trailingContent={ if(d.index==i) Icon(Icons.Default.Check,null) })
                }
            }
        }
        if(letters.size>1) Column(Modifier.width(32.dp).fillMaxHeight().pointerInput(letters) {
            detectVerticalDragGestures { change,_ ->
                change.consume()
                jump(letters[(change.position.y*letters.size/size.height).toInt().coerceIn(letters.indices)])
            }
        }) {
            letters.forEach { letter ->
                Box(Modifier.weight(1f).fillMaxWidth().clickable { jump(letter) },contentAlignment=Alignment.Center) {
                    Text(letter,fontSize=12.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable internal fun Choice(items:List<String>,index:Int,onPick:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open=true }) { Text(items[index]); Icon(Icons.Default.ArrowDropDown,null) }
        DropdownMenu(open,{open=false}) {
            items.forEachIndexed { i,item -> DropdownMenuItem({Text(item)},{open=false;onPick(i)}) }
        }
    }
}

@Composable private fun Hotspot(d:Doctor) {
    Panel {
        Heading(tr("Compare the same task"))
        Choice(listOf(tr("Calendar event"),tr("New photo"),tr("First activation")),d.task,d::chooseTask)
        Text(uiText("Changing tasks clears the comparison. Switching to hotspot mode keeps it.|切换任务会清空对照记录，切换热点模式会保留记录。|Cambiar de tarea borra los resultados. Cambiar a punto de acceso los conserva.|Aufgabenwechsel löscht den Vergleich. Hotspot-Wechsel behält ihn bei.|Görev değişince sonuçlar silinir. Erişim noktası modunda korunur."), style=MaterialTheme.typography.bodySmall)
        Text(when(d.task) {
            0 -> tr("Use a fresh event in the same calendar at each step.")
            1 -> tr("Use a different photo from the same sender at each step.")
            else -> d.advice
        })
    }
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(tr("This phone hosts the hotspot"),Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
            Switch(d.hosting,{ d.changeHost(it) },enabled=!d.running)
        }
        Text(if(d.hosting) tr("Join the display to this hotspot. Mobile data may apply.")
        else tr("Using another phone’s hotspot? Join it on both devices. Phone checks are optional."),style=MaterialTheme.typography.bodyMedium)
    }
    val order = (if(d.hosting) listOf(1,0,2) else listOf(0,1,2)).filter {
        d.task!=2 || it!=2 && (!d.activated || d.answers[it]!=0)
    }
    order.forEach { i ->
        Panel {
            val stage = d.stages.getJSONObject(i)
            Heading(tr(stage.getString("name")))
            if(d.task==0) CopyLine(d.trialId+"-"+("ABC"[i]))
            if(d.activated) {
                d.stepResult(i)?.let { Text(tr("Phone ·")+" "+it) }
            } else if (i==1 && d.hosting) {
                Text(tr("Phone check skipped"),color=MaterialTheme.colorScheme.primary)
            } else {
                var tips by remember(i) { mutableStateOf(false) }
                TextButton({tips=!tips}) { Text(if(tips) tr("Hide tips") else tr("How to test")) }
                if(tips) Text(if(d.task==2) d.advice else tr(stage.getString("tip")))
                val current=d.testingStep==i
                val previous=d.stepResult(i)
                if(current || (d.connected && !d.portal)) Button({ if(current) d.stop() else d.start(i) },
                enabled=current || (!d.running && !d.checkingService && d.connected && !d.portal),
                modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Text(if(current) tr("Stop ·") + " "+d.summary else if(previous==null) tr("Check phone · Step") + " "+(i+1) else tr("Recheck phone · Step") + " "+(i+1))
                }
                previous?.let { Text(tr("Last completed ·") + " "+it,style=MaterialTheme.typography.bodyMedium) }
            }
            Text(d.taskLabel,style=MaterialTheme.typography.labelLarge)
            if(d.activated) Text(tr(d.outcomes.getString(d.answers[i])))
            else Choice(List(4){tr(d.outcomes.getString(it))},d.answers[i]) { value ->
                d.answers=d.answers.toMutableList().apply { set(i,value) }
            }
        }
    }
    Panel {
        TextButton({ d.go(Page.DEVICES) }) { Text(d.model?.getString("name") ?: tr("Choose your display")) }
        d.model?.let { model ->
            Heading(model.bands())
            DetailLink(tr("View model details"), d.web)
        }
        var routerOpen by remember { mutableStateOf(false) }
        TextButton({routerOpen=!routerOpen}) { Text(if(routerOpen) tr("Hide router") else tr("Router options")) }
        if(routerOpen) {
            Choice(List(d.routers.length()){d.routers.getJSONObject(it).getString("name")},d.router){d.router=it}
            DetailLink(tr("View router guide"), WEB, d.routers.getJSONObject(d.router).getString("name"))
        }
    }
    Panel {
        Heading(d.advice)
        Button({ d.go(Page.REPORT) }) { Text(tr("Preview report")) }
        TextButton({ d.clearComparison() }) { Text(tr("Clear comparison")) }
    }
}

@Composable private fun ThemeMenu(d:Doctor) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({open=true},Modifier.semantics { contentDescription=tr("Theme") }) {
            Canvas(Modifier.size(24.dp).background(MaterialTheme.colorScheme.onSurface,CircleShape)
                .padding(2.dp).clip(CircleShape)) {
                drawArc(Color.White,90f,180f,true)
                drawArc(Color.Black,270f,180f,true)
            }
        }
        DropdownMenu(open,{open=false}) {
            listOf(tr("System"),tr("Light"),tr("Dark")).forEachIndexed { i,name ->
                DropdownMenuItem(text={Text(name)},onClick={
                    d.theme=i
                    d.prefs.edit().putInt("theme",i).apply()
                    open=false
                },trailingIcon={if(d.theme==i) Icon(Icons.Default.Check,null)})
            }
        }
    }
}

@Composable private fun Settings(d:Doctor) {
    Panel {
        LanguagePicker(d)
        Heading(tr("About"))
        LabSignature()
        Text("Digital Calendar & Frame Wi-Fi Doctor",fontWeight=FontWeight.SemiBold)
        Column {
            DetailLink(tr("Web checker"),d.web,icon=Icons.Default.Search)
            DetailLink(tr("More projects"),"https://smartframelab.com/about/#projects",icon=Icons.Default.List)
            DetailLink(tr("Hotspot guide"),"https://smartframelab.com/guides/digital-frame-wifi-hotspot/",icon=Icons.Default.Info)
        }
    }
    val context=LocalContext.current
    var show by remember { mutableStateOf(false) }
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.github_mark),null,Modifier.size(32.dp))
            Column {
                Heading(tr("GitHub · Source & license"))
                Text("v0.9.6-dev · Dec 27, 2026",style=MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth().clickable {
            openLink(context,"https://github.com/smartframelab/calendar-wifi-doctor")
        }.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("smartframelab/calendar-wifi-doctor",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
            Text("↗")
        }
        Text(tr("Android releases and iOS source"),style=MaterialTheme.typography.bodySmall)
        TextButton({show=true},colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.onSurface)) { Text(tr("MITNC-1.0 · License & notices")) }
    }
    if(show) AlertDialog(onDismissRequest={show=false},title={Text(tr("License & notices"))},text={
        val notice=remember { context.assets.open("Notices.txt").bufferedReader().use { it.readText() } }
        Text(notice,Modifier.verticalScroll(rememberScrollState()))
    },confirmButton={TextButton({show=false}){Text(tr("Done"))}})
    Panel {
        Heading(tr("Privacy"))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(tr("Keep up to five phone checks"),Modifier.weight(1f))
            Switch(d.save,{ enabled ->
                d.save=enabled
                if(!enabled) { d.last=""; d.metrics="" }
                d.prefs.edit().putBoolean("save",enabled).putString("last",d.last).putString("metrics",d.metrics).apply()
            },colors=SwitchDefaults.colors(checkedTrackColor=MaterialTheme.colorScheme.primary))
        }
        Text(tr("Only the time and response summary are saved locally. Turn this off to clear them. No Wi-Fi names or passwords appear in reports."))
    }

}

@Composable internal fun DetailLink(label: String, url: String, router: String? = null, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val context=LocalContext.current
    var visible by remember { mutableStateOf(false) }
    if(icon==null) TextButton({ visible = true }) { Text(label) }
    else Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable { openLink(context,url) },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Icon(icon,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.primary)
        Text(label,Modifier.weight(1f),fontWeight=FontWeight.Medium)
        Text("›",fontSize=22.sp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.5f))
    }
    if (!visible) return
    Dialog(onDismissRequest = { visible = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.92f), shape = MaterialTheme.shapes.extraLarge) {
            Column {
                Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(router ?: "SmartFrameLab", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton({ visible = false }) { Text(tr("Done")) }
                }
                var failure by remember { mutableStateOf("") }
                var loading by remember { mutableStateOf(true) }
                if (failure.isNotEmpty()) {
                    Column(Modifier.padding(24.dp)) {
                        Heading(tr("Guide unavailable"))
                        Text(failure)
                        CopyLine(url)
                        TextButton({ loading = true; failure = "" }) { Text(tr("Try again")) }
                        TextButton({openLink(context,url)}) { Text(tr("Open in browser")) }
                    }
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { context ->
                                WebView(context).apply {
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                    settings.javaScriptEnabled = true
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                                    webViewClient = object : WebViewClient() {
                                        private var focused = false
                                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                            val uri = request.url
                                            if (uri.scheme != "https") return true
                                            if (uri.host == "smartframelab.com" && uri.port in listOf(-1,443)) return false
                                            if (request.isForMainFrame) {
                                                if (request.hasGesture()) openLink(context, uri.toString())
                                                else failure = tr("Redirect blocked")
                                            }
                                            return true
                                        }
                                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                            if (request.isForMainFrame) failure = error.description.toString()
                                        }
                                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                            if (request.isForMainFrame) failure = "HTTP "+response.statusCode
                                        }
                                        override fun onPageFinished(view: WebView, address: String) {
                                            loading = false
                                            if (focused || router == null || !address.startsWith(WEB)) return
                                            focused = true
                                            view.evaluateJavascript("""
                                                (() => {
                                                  const menu = document.querySelector('#router');
                                                  const tab = document.querySelector('.tabs [data-go="2"]');
                                                  if (!menu || !tab) return;
                                                  tab.click();
                                                  const option = Array.from(menu.options).find(o => o.text === ${JSONObject.quote(router)});
                                                  if (option) {
                                                    menu.value = option.value;
                                                    menu.dispatchEvent(new Event('change',{bubbles:true}));
                                                  }
                                                  document.querySelector('#context')?.scrollIntoView();
                                                })()
                                            """.trimIndent(), null)
                                        }
                                    }
                                    loadUrl(url)
                                }
                            },
                            onRelease = { it.webViewClient = WebViewClient(); it.stopLoading(); it.destroy() }
                        )
                        if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportPreview(text: String) {
    val context = LocalContext.current
    var preview by remember(text) { mutableStateOf(false) }
    FilledTonalButton({ preview = true }, Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Share, null)
        Text("  " + tr("Preview shared text"))
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = { Text(tr("Preview shared text")) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { CopyLine(text) } },
        dismissButton = { TextButton({ preview = false }) { Text(tr("Done")) } },
        confirmButton = {
            Button({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null))
                preview = false
            }) { Text(tr("Share report")) }
        }
    )
}

@Composable
private fun CheckHistory(d: Doctor) {
    val rows = d.last.lines()
    val stats = d.metrics.lines().takeWhile { CheckStats.decode(it) != null }.mapNotNull(CheckStats::decode).take(rows.size)
    var selected by remember(d.last, d.metrics) { mutableStateOf(listOf(0, 1).take(stats.size)) }
    Panel {
        Heading(tr("Recent phone checks"))
        Text(if (stats.size < 2) tr("Save two new checks to compare them. Older summaries are read-only.")
            else tr("Select two checks to compare."), style = MaterialTheme.typography.bodySmall)
        rows.forEachIndexed { index, row ->
            if (index >= stats.size) Text(row, style = MaterialTheme.typography.bodySmall)
            else {
                val active = index in selected
                Surface(onClick = {
                    selected = if (active) selected - index else (selected + index).takeLast(2)
                }, modifier = Modifier.semantics { role = Role.Checkbox; toggleableState = androidx.compose.ui.state.ToggleableState(active) }, shape = RoundedCornerShape(18.dp), color = if (active) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(active, null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(row.substringBefore(" · "), style = MaterialTheme.typography.labelMedium)
                            val stat = stats[index]
                            Text("${stat.replies}/${ProbeResult.count}  ·  " + (stat.median?.let { "$it ms" } ?: "—"),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        if (selected.size == 2) {
            val pair = CheckPair(stats[selected.max()], stats[selected.min()])
            val comparison = pair.render(::tr)
            Text(comparison)
            ExportPreview("Wi-Fi Doctor · " + tr("Recent phone checks") + "\n\n" + comparison)
        }
    }
}

@Composable
internal fun reportLanguage():String = Languages.choice.takeUnless { it=="auto" }
    ?: androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language

@Composable
private fun PhoneReport(d:Doctor) {
    val context = LocalContext.current
    val lang = reportLanguage()
    var expanded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val info = remember(refresh,d.routeGeneration,d.hosting) {
        context.deviceSnapshot(context.getSystemService(ConnectivityManager::class.java)?.activeNetwork)
    }
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading("This phone|本机信息|Este teléfono|Dieses Telefon|Bu telefon".localized(lang))
                Text(listOfNotNull(info.facts[Fact.Maker],info.facts[Fact.Model]).joinToString(" "))
            }
            TextButton({ expanded = !expanded }) {
                Text((if(expanded) "Collapse|收起|Ocultar|Einklappen|Daralt"
                    else "Device details|设备明细|Detalles|Gerätedetails|Cihaz bilgileri").localized(lang))
            }
        }
        if (expanded) {
            Text("Local only. These details stay out of shared reports.|仅本机可见，分享报告不含这些明细。|Estos datos no se comparten.|Nur lokal, nicht im geteilten Bericht.|Yalnızca bu cihazda. Paylaşılan rapora eklenmez.".localized(lang))
            TextButton({ refresh++ }) { Text("Refresh|刷新|Actualizar|Aktualisieren|Yenile".localized(lang)) }
            var samples by remember(info,refresh) { mutableStateOf(emptyMap<Fact,String>()) }
            LaunchedEffect(info,refresh) { samples = context.readSensors() }
            HardwarePanel(info.facts + samples,lang)
            info.facts.filterKeys { it < Fact.Bluetooth }.reportRows(lang).forEach { (k,v) -> CopyLine("$k · $v") }
            info.local.forEach { (k,v) -> CopyLine(k.localized(lang)+" · "+v.localized(lang)) }
            if(d.connected && d.ssid.isNotBlank()) CopyLine("SSID · "+d.ssid)
        }
    }
}
