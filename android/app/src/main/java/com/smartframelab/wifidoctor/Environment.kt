package com.smartframelab.wifidoctor

import android.Manifest.permission.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

internal data class Observation(val name: String, val radio: Radio, val seen: Long) {
    fun age(now: Long) = if (seen in 1..now) (now - seen) / 1000 else null
    fun recent(now: Long) = (age(now) ?: Long.MAX_VALUE) < 60
}

internal fun List<Observation>.bandCounts(now: Long) =
    this.filter { it.recent(now) }
        .groupingBy { it.radio.band.ifEmpty { tr("Other") } }.eachCount().toSortedMap()

internal fun securityLabel(flags: String) = when {
    "SAE" in flags && "PSK" in flags -> "WPA2/WPA3 Personal"
    "SAE" in flags -> "WPA3 Personal"
    "EAP" in flags -> "Enterprise"
    "WEP" in flags -> "WEP"
    "OWE_TRANSITION" in flags -> "Open / Enhanced Open"
    "OWE" in flags -> "Enhanced Open"
    "WAPI" in flags -> "WAPI"
    "PSK" in flags && ("RSN" in flags || "WPA2" in flags) -> "WPA2 Personal"
    "PSK" in flags -> "Personal (PSK)"
    flags == "[ESS]" -> "Open"
    else -> "Unknown security"
}

internal fun List<Observation>.networks(current: String, now: Long) =
    filter { it.name.isNotBlank() && it.name != WifiManager.UNKNOWN_SSID }
        .groupBy { it.name }.entries.sortedWith(
            compareByDescending<Map.Entry<String,List<Observation>>> { it.key == current }
                .thenByDescending { it.value.any { row -> row.recent(now) } }
                .thenByDescending { it.value.maxOf { row -> row.radio.dbm ?: -127 } }
        )

@Suppress("DEPRECATION")
private fun WifiManager.observations() = scanResults.map {
    Observation(it.SSID.orEmpty(), Radio(it.frequency, it.level.takeIf { n -> n in -126..-1 },
        security = securityLabel(it.capabilities.orEmpty())), it.timestamp / 1000)
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
internal fun Environment(d: Doctor, close: () -> Unit) {
    val current = d.ssid
    var model by remember { mutableStateOf(d.model) }
    var choosing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val wifi = remember { context.applicationContext.getSystemService(WifiManager::class.java) } ?: run { TextButton(close) { Text(tr("Wi-Fi unavailable · Close")) }; return }
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    var rows by remember { mutableStateOf(emptyList<Observation>()) }
    var message by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var pending by remember { mutableStateOf<Long?>(null) }
    var requested by remember { mutableStateOf(false) }
    var access by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requested = true
        access = it[ACCESS_FINE_LOCATION] == true
    }
    LaunchedEffect(owner) {
        owner?.lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    now = SystemClock.elapsedRealtime()
                    access = context.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    enabled = wifi.isWifiEnabled
                    location = if (Build.VERSION.SDK_INT >= 28)
                        context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
                    else Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
                    if (!access || !enabled || !location) {
                        rows = emptyList()
                        pending = null
                        message = ""
                    }
                    pending?.let { start ->
                        try {
                            val results = wifi.observations()
                            if (results.any { it.seen in start..now } || now - start >= 12000) {
                                rows = results
                                message = if (results.any { it.seen in start..now }) "New readings received."
                                    else tr("No new readings yet. Showing available Android results.")
                                pending = null
                            }
                        } catch (_: SecurityException) {
                            pending = null
                            rows = emptyList()
                            message = tr("Android blocked access. Check Wi-Fi and location permissions.")
                        }
                    }
                    delay(1000)
                }
            } finally {
                rows = emptyList()
                pending = null
                message = ""
            }
        }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(tr("Nearby Wi-Fi"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(close) { Text(tr("Done")) }
        }
        FilledTonalButton({ choosing = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(model?.let { it.getString("name") + " · " + it.bands() } ?: tr("Compare a display"))
        }
        if(model!=null && model!==d.model) {
            TextButton({
                val selected=(0 until d.devices.length()).firstOrNull { d.devices.getJSONObject(it) === model }
                if(selected!=null) { d.resetDiagnosis(); d.index=selected }
            }) { Text(tr("Use this display and clear earlier results")) }
        }
        if (choosing) ModelPicker(d.devices, { choosing = false }) {
            model = it
            choosing = false
        }
        val groups = remember(rows, current, now / 1000) { rows.networks(current, now) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(if (model == null) tr("Android requires precise location for Wi-Fi scans. Names stay on this screen.")
                    else tr("This phone checks visible bands. A match cannot confirm sign-in or activation. Names stay here."),
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                when {
                    !enabled -> Text(tr("Enable Wi-Fi on this phone to check nearby networks."))
                    !location -> Text(tr("Turn on Location in Android settings to see nearby networks."))
                    !access -> {
                        Button({ permission.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)) }) { Text(tr("Allow precise location")) }
                        if (requested) TextButton({
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                        }) { Text(tr("Open app settings")) }
                    }
                    else -> Button({
                        try {
                            val start = SystemClock.elapsedRealtime()
                            if (wifi.startScan()) {
                                pending = start
                                message = tr("Waiting for Android…")
                            } else {
                                rows = wifi.observations()
                                message = tr("Android declined a fresh scan. Results may be cached. Try again later.")
                            }
                        } catch (_: SecurityException) {
                            rows = emptyList()
                            message = tr("Scan blocked. Check Wi-Fi and precise location access.")
                        }
                    }, Modifier.fillMaxWidth(), enabled = pending == null) {
                        Text(if (pending != null) tr("Checking…") else if (rows.isEmpty()) tr("Check nearby Wi-Fi") else tr("Check again"))
                    }
                }
                if (message.isNotEmpty()) {
                    val recentBands = groups.flatMap { it.value }.bandCounts(now)
                    if (message != "New readings received.") Text(message, style = MaterialTheme.typography.bodyMedium)
                    if (pending == null && groups.isNotEmpty()) {
                        Text(if (recentBands.isEmpty()) tr("No recent readings. Check again to refresh.")
                            else tr("Last 60 s ·") + " " + recentBands.entries.joinToString("   ") { "${it.key} × ${it.value}" },
                            style = MaterialTheme.typography.titleSmall)
                    }
                    if (pending == null && groups.isEmpty()) Text(tr("No named networks returned. Move closer and retry."))
                }
                if (groups.isNotEmpty()) Text(tr("Same names are grouped. A missing band may still be available. Readings a minute old or more are marked stale."),
                    style = MaterialTheme.typography.bodySmall)
            }
            items(groups, key = { it.key }) { (name, points) ->
                Panel {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (name == current) Text(tr("Matches your Wi-Fi name"), color = MaterialTheme.colorScheme.primary)
                    val recent = points.filter { it.recent(now) }
                    val selected = model
                    if (selected != null) {
                        val fit = bandFit(selected.getString("band"), points, now)
                        Text(fit.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(fit.advice, style = MaterialTheme.typography.bodyMedium)
                    } else if (recent.isNotEmpty() && recent.none { it.radio.band == "2.4 GHz" })
                        Text(tr("2.4 GHz didn’t appear in recent readings. For a 2.4 GHz display, check the router’s band settings."))
                    points.sortedBy { it.radio.mhz }.forEach { point ->
                        val r = point.radio
                        Column {
                            Text(listOf(r.band, r.summary).filter { it.isNotBlank() }.joinToString(" · "), fontWeight = FontWeight.Medium)
                            val age = point.age(now)?.let { if (it >= 60) tr("Stale") + " · " + (it/60) + " " + tr("Minutes ago") else "$it " + tr("Seconds ago") } ?: tr("Age unknown")
                            Text(tr(r.security.orEmpty()) + " · $age", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
