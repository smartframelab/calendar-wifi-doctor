package com.smartframelab.wifidoctor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.abs

internal data class Spot(
    val route: Int, val mhz: Int, val median: Double, val count: Int, val delivery: Int = 0, val ap: Int? = null
) {
    fun difference(reference: Spot): Double? =
        if (route == reference.route && mhz == reference.mhz && ap == reference.ap) median - reference.median else null

    companion object {
        fun measure(route: Int, samples: List<Radio>): Spot? {
            if (samples.size != 6) return null
            val frequency = samples.first().mhz
            if (frequency <= 0 || samples.any { it.mhz != frequency }) return null
            val values = samples.mapNotNull { it.dbm }.filter { it in -126..-1 }.sorted()
            val n = values.size
            if (n < 4) return null
            return Spot(route, frequency, (values[(n - 1) / 2] + values[n / 2]) / 2.0, n)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Placement(d: Doctor, close: () -> Unit) {
    var active by remember { mutableIntStateOf(-1) }
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && active >= 0) {
                active = -1
                error = "Check stopped"
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(active) {
        val target = active
        if (target < 0) return@LaunchedEffect
        d.refresh()
        val route = d.routeGeneration
        val frequency = d.linkRadio.mhz
        val generation = d.apGeneration
        val known = d.apKnown
        val samples = mutableListOf<Radio>()
        repeat(6) { i ->
            if (i > 0) delay(2000)
            if (active != target) return@LaunchedEffect
            d.refresh()
            if (!d.connected || d.routeGeneration != route || d.apGeneration != generation || d.linkRadio.mhz != frequency) {
                error = "Network or channel changed. Measure again."
                active = -1
                return@LaunchedEffect
            }
            samples.add(d.linkRadio)
            progress = i + 1
        }
        val reading = Spot.measure(route, samples)
        if (reading == null) error = "Too few signal readings. Try again."
        else d.spots[target] = reading.copy(ap = generation.takeIf { known })
        active = -1
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Compare locations"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(close) { Text(tr("Done")) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Hold the phone still for 10 seconds at each spot. Test delivery only if the display is there too."),
                style = MaterialTheme.typography.bodyMedium)
            val first = d.spots[0]
            val second = d.spots[1]
            if (!d.connected) Text(tr("Connect to Wi-Fi to begin."))
            if (error.isNotEmpty()) Text(tr(error), color = MaterialTheme.colorScheme.error)
            if (first != null && second != null) {
                val delta = second.difference(first)
                Panel {
                    if (delta == null) Text(tr("The route, access point or channel changed. Repeat both measurements."))
                    else {
                        if(first.ap==null) Text(tr("Access point unknown. The phone may have switched mesh nodes."))
                        val label = when {
                            delta < 0 -> tr("Lower median at the display")
                            delta > 0 -> tr("Higher median at the display")
                            else -> tr("Same median at both spots")
                        }
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        Text("${abs(delta)} dB", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(tr("Small differences can vary. Repeat the test and check delivery on the display."), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            repeat(2) { i ->
                val spot = d.spots[i]
                Panel {
                    Text(if (i == 0) tr("Beside the router") else tr("At the display"), fontWeight = FontWeight.Bold)
                    if (spot != null) {
                        Text("${spot.median} dBm", style = MaterialTheme.typography.headlineSmall)
                        Text(tr("Median signal") + " · ${spot.count}/6 · ${spot.mhz} MHz", style = MaterialTheme.typography.bodySmall)
                    }
                    if (active == i) {
                        LinearProgressIndicator(progress = { progress / 6f }, modifier = Modifier.fillMaxWidth())
                        TextButton({ active = -1 }) { Text(tr("Cancel") + " · $progress/6") }
                    } else {
                        Button({
                            error = ""
                            progress = 0
                            active = i
                        }, Modifier.fillMaxWidth(), enabled = active < 0 && d.connected) {
                            Text(if (spot == null) tr("Measure signal") else tr("Measure again"))
                        }
                    }
                    if (spot != null && active < 0) {
                        Text(tr("Display delivery"), style = MaterialTheme.typography.labelLarge)
                        Choice(List(4) { tr(d.outcomes.getString(it)) }, spot.delivery) {
                            d.spots[i] = spot.copy(delivery = it)
                        }
                    }
                }
            }
            if (d.spots.isNotEmpty()) TextButton({
                d.spots.clear()
                error = ""
            }, enabled = active < 0) { Text(tr("Clear comparison")) }
        }
    }
}
