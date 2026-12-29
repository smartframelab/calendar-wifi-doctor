package com.smartframelab.wifidoctor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

@Composable
internal fun Tools(d: Doctor) {
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    Panel {
        Text(tr("Calendar and display"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Button({ sheet="Calendar" },Modifier.fillMaxWidth()) { Text(tr("Calendar sync test")) }
        FilledTonalButton({ sheet="ICS" },Modifier.fillMaxWidth()) { Text(tr("Check an ICS file")) }
        FilledTonalButton({ sheet="Receipt" },Modifier.fillMaxWidth()) { Text(tr("Import display result")) }
        ToolRow {
            TextButton({ sheet="Health" },Modifier.weight(1f)) { Text(tr("Service status")) }
            TextButton({ sheet="Stability" },Modifier.weight(1f)) { Text(tr("Connection stability")) }
        }
    }
    Button({ sheet = "Display" }, Modifier.fillMaxWidth()) { Text(tr("Read display settings")) }
    ToolRow {
        FilledTonalButton({ sheet = "Placement" }, Modifier.weight(1f)) { Text(tr("Compare locations")) }
        FilledTonalButton({ sheet = "BLE" }, Modifier.weight(1f)) { Text(tr("Bluetooth services")) }
    }
    FilledTonalButton({sheet="Wireless"},Modifier.fillMaxWidth()) { Text(uiText(wirelessTitle)) }
    FilledTonalButton({sheet="USB"},Modifier.fillMaxWidth()) { Text(uiText(usbTitle)) }
    SignalPanel(d)
    FilledTonalButton({ sheet = "Environment" }, Modifier.fillMaxWidth()) { Text(tr("Nearby Wi-Fi")) }
    ToolRow {
        Box(Modifier.weight(1f)) { QuickTool(tr("Network details"), R.drawable.tool_network) { sheet = "Network" } }
        Box(Modifier.weight(1f)) { QuickTool(tr("Hotspot"), R.drawable.tool_hotspot) { d.tab = 5 } }
    }
    ToolRow {
        Box(Modifier.weight(1f)) { QuickTool(tr("API test"), R.drawable.tool_api) { sheet = "Service" } }
        Box(Modifier.weight(1f)) { NearbyLink(d) { open -> QuickTool(uiText(lanTitle), R.drawable.tool_nearby, open) } }
    }
    if (sheet == "Calendar") CalendarTrial(d) { sheet="" }
    else if (sheet == "ICS") IcsReader(d) { sheet="" }
    else if (sheet == "Receipt") ReceiptReader(d) { sheet="" }
    else if (sheet == "Health") ServiceHealth(d) { sheet="" }
    else if (sheet == "Stability") Stability(d) { sheet="" }
    else if (sheet == "Wireless") WirelessKit(d) { sheet="" }
    else if (sheet == "USB") UsbKit { sheet="" }
    else if (sheet == "Display") DisplayReader(d) { sheet = "" }
    else if (sheet == "BLE") BluetoothCheck { sheet = "" }
    else if (sheet == "Placement") Placement(d) { sheet = "" }
    else if (sheet == "Environment") Environment(d) { sheet = "" }
    else if (sheet.isNotEmpty()) ToolSheet(d, sheet) { sheet = "" }
}

@Composable
private fun SignalPanel(d: Doctor) {
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val r = d.linkRadio
    var history by remember(d.routeGeneration, d.apGeneration, r.mhz) { mutableStateOf(emptyList<Reading>()) }
    var paused by remember(d.routeGeneration, d.apGeneration, r.mhz) { mutableStateOf(false) }
    LaunchedEffect(owner, paused, d.routeGeneration, d.apGeneration, r.mhz) {
        if (paused) return@LaunchedEffect
        owner?.lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            history = emptyList()
            while (true) {
                d.refresh()
                if (d.connected) history = history.appendReading(SystemClock.elapsedRealtime(), d.linkRadio.dbm)
                delay(2000)
            }
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Phone signal"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (d.connected) TextButton({ paused = !paused }) { Text(if (paused) tr("Restart") else tr("Pause")) }
        }
        if (!d.connected) {
            Text(tr("Connect this phone to Wi-Fi to see signal readings. Hosting a hotspot? Record delivery in Hotspot below."))
            return@Panel
        }
        val values = history.mapNotNull { it.dbm }
        val current = history.lastOrNull()?.dbm
        ToolRow {
            Text(current?.let { "$it dBm" } ?: "—", Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(r.band.takeIf { it.isNotBlank() }, r.channel?.let { "Ch $it" }).joinToString(" · "))
        }
        if (values.isNotEmpty()) {
            val accent = MaterialTheme.colorScheme.primary
            val guide = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)
            Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                for (y in listOf(.2f, .5f, .8f)) drawLine(guide, Offset(0f, size.height*y), Offset(size.width, size.height*y))
                val end = history.last().time
                var previous: Offset? = null
                for (sample in history) {
                    val point = sample.dbm?.let {
                        Offset(size.width * (1f - (end - sample.time) / 60000f), size.height * (-it / 127f))
                    }
                    if (point != null) {
                        previous?.let { drawLine(accent, it, point, 2.dp.toPx(), StrokeCap.Round) }
                        drawCircle(accent, 2.dp.toPx(), point)
                    }
                    previous = point
                }
            }
            Text(tr("Last 60 s ·") + " " + tr("Low") + " ${values.min()} · " + tr("High") + " ${values.max()} dBm", style = MaterialTheme.typography.bodySmall)
        } else Text(tr("Waiting for a signal reading from Android."))
        if (paused) Text(tr("Chart paused. Restart clears the trace."))
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))
        listOf(tr("Wi-Fi standard") to r.standard, tr("Security") to r.security).forEach { (label, value) ->
            ToolRow {
                Text(label, Modifier.weight(1f))
                Text(value?.let(::tr) ?: tr("Unavailable"), fontWeight = FontWeight.Medium)
            }
        }
        Text(tr("Stand beside the display. A less negative reading means a stronger signal at this phone."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
