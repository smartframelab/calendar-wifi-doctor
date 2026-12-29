package com.smartframelab.wifidoctor

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

internal fun serviceId(uuid: UUID): String {
    val value = uuid.toString()
    if (!value.endsWith("-0000-1000-8000-00805f9b34fb")) return value
    return "0x" + value.take(8).removePrefix("0000").uppercase()
}

internal class ServiceSet {
    private val ids = linkedSetOf<String>()
    var heard = false
        private set
    fun record(services: List<UUID>): List<String> {
        heard = true
        for (id in services) {
            if (ids.size >= 64) break
            ids.add(serviceId(id))
        }
        return ids.toList()
    }
}

private enum class ScanState {
    READY, ACTIVE, DONE, STOPPED, DENIED, OFF, FAILED, LOCATION, UNSUPPORTED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BluetoothCheck(close: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val modern = Build.VERSION.SDK_INT >= 31
    val permission = if (modern) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION
    val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    var state by remember { mutableStateOf(if (supported) ScanState.READY else ScanState.UNSUPPORTED) }
    var seconds by remember { mutableIntStateOf(15) }
    var services by remember { mutableStateOf(emptyList<String>()) }
    var heard by remember { mutableStateOf(false) }
    fun clear() {
        services = emptyList()
        heard = false
        seconds = 15
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state = if (it[permission] == true) ScanState.ACTIVE else ScanState.DENIED
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (state == ScanState.ACTIVE || state == ScanState.DONE) state = ScanState.STOPPED
                clear()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(state) {
        if (state != ScanState.ACTIVE) return@LaunchedEffect
        if (owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) != true) {
            state = ScanState.STOPPED
            return@LaunchedEffect
        }
        if (!modern && Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) == 0) {
            state = ScanState.LOCATION
            return@LaunchedEffect
        }
        val observations = ServiceSet()
        var accepting = true
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (!accepting || state != ScanState.ACTIVE) return
                val record = result.scanRecord
                val ids = record?.serviceUuids.orEmpty() + record?.serviceData?.keys.orEmpty()
                services = observations.record(ids.map { it.uuid })
                heard = observations.heard
            }
            override fun onScanFailed(errorCode: Int) {
                if (accepting && state == ScanState.ACTIVE) state = ScanState.FAILED
            }
        }
        try {
            if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                state = ScanState.DENIED
                return@LaunchedEffect
            }
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            val scanner = adapter?.bluetoothLeScanner
            if (scanner == null) {
                state = ScanState.OFF
                return@LaunchedEffect
            }
            try {
                scanner.startScan(callback)
                repeat(15) {
                    delay(1000)
                    if (state != ScanState.ACTIVE) return@LaunchedEffect
                    if (adapter.bluetoothLeScanner == null) {
                        state = ScanState.OFF
                        return@LaunchedEffect
                    }
                    seconds--
                }
                state = ScanState.DONE
            } finally {
                accepting = false
                runCatching { scanner.stopScan(callback) }
            }
        } catch (_: SecurityException) {
            state = ScanState.DENIED
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalStateException) {
            state = ScanState.FAILED
        }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Bluetooth services"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(close) { Text(tr("Done")) }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Panel {
                    Text(when (state) {
                        ScanState.READY -> tr("Open setup on the display. Look for Bluetooth LE services for 15 seconds, even before Wi-Fi setup.")
                        ScanState.ACTIVE -> tr("Seconds left") + " · " + seconds
                        ScanState.DENIED -> tr("Check app permissions")
                        ScanState.OFF -> tr("Turn on Bluetooth and try again.")
                        ScanState.LOCATION -> tr("Turn on Location in Android settings to see nearby networks.")
                        ScanState.UNSUPPORTED -> tr("Bluetooth LE unavailable")
                        ScanState.FAILED -> tr("Android could not start the search. Wait a minute and retry.")
                        ScanState.STOPPED -> tr("Search stopped")
                        ScanState.DONE -> when {
                            services.isNotEmpty() -> tr("Search complete")
                            heard -> tr("Bluetooth activity detected without public service IDs.")
                            else -> tr("No services found")
                        }
                    }, fontWeight = FontWeight.SemiBold)
                    if (state == ScanState.ACTIVE) LinearProgressIndicator(progress = { (15 - seconds) / 15f }, modifier = Modifier.fillMaxWidth())
                    if (state == ScanState.READY || state == ScanState.DENIED)
                        Text(if (modern) tr("Allow Nearby devices to scan. No pairing or saved identifiers.")
                            else tr("Android requires location access for Bluetooth scans. No pairing or saved identifiers."))
                    if (state == ScanState.DONE && services.isEmpty())
                        Text("Some displays are visible only during setup.|部分设备仅在设置期间可见。|Algunas pantallas solo se ven durante la configuración.|Einige Displays sind nur beim Einrichten sichtbar.|Bazı ekranlar yalnızca kurulum sırasında görünür.".localized(reportLanguage()))
                    if (state != ScanState.UNSUPPORTED) Button({
                        if (state == ScanState.ACTIVE) state = ScanState.STOPPED
                        else {
                            clear()
                            if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) state = ScanState.ACTIVE
                            else request.launch(if (modern) arrayOf(permission) else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, permission))
                        }
                    }, Modifier.fillMaxWidth()) {
                        Text(when (state) {
                            ScanState.ACTIVE -> tr("Stop search")
                            ScanState.READY -> tr("Start search")
                            else -> tr("Search again")
                        })
                    }
                    if (state == ScanState.DENIED) TextButton({
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                    }) { Text(tr("Open app settings")) }
                }
            }
            item {
                Text(tr("Services") + " · " + services.size + if (services.size == 64) "+" else "",
                    style = MaterialTheme.typography.titleMedium)
                Text(tr("One device can advertise several services. An ID cannot confirm the model or Wi-Fi status."),
                    style = MaterialTheme.typography.bodySmall)
            }
            items(services, key = { it }) { id ->
                Panel {
                    Text(when (id) {
                        "0x180F" -> tr("Battery service")
                        "0x180A" -> tr("Device information service")
                        else -> tr("Advertised service")
                    }, fontWeight = FontWeight.Medium)
                    Text(id, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
