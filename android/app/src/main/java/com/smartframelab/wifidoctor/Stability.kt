package com.smartframelab.wifidoctor

import android.net.Network
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private data class StabilityRun(val network: Network, val initial: StabilityPath)

private fun Doctor.pathReading() = StabilityPath(
    diagnosticEpoch, routeGeneration, apGeneration.takeIf { apKnown }, linkRadio.mhz
)

// A blocked connection must not hold the next sample open when the sheet closes.
private suspend fun phoneRequest(route: Network): Attempt = suspendCancellableCoroutine { pending ->
    val active = AtomicReference<HttpURLConnection?>()
    pending.invokeOnCancellation {
        active.getAndSet(null)?.let { connection ->
            Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { connection.disconnect() } }
        }
    }
    Dispatchers.IO.dispatch(EmptyCoroutineContext) {
        if (!pending.isActive) return@dispatch
        try {
            val result = ProbeResult.measure {
                val connection = route.openConnection(URL(CHECK)) as HttpURLConnection
                active.set(connection)
                if (!pending.isActive) {
                    connection.disconnect()
                    throw CancellationException()
                }
                connection
            }
            if (pending.isActive) pending.resume(result)
        } catch (ex: Exception) {
            if (pending.isActive) pending.resumeWithException(ex)
        } finally {
            active.set(null)
        }
    }
}

private fun stabilityReport(samples: List<Attempt>, stats: StabilityStats) = buildList {
    add(tr("Connection stability") + " · " + tr("Phone"))
    add(ProbeResult.summary(samples))
    add(tr("Unverified requests") + " · " + stats.unverified)
    add(tr("Longest unverified streak") + " · " + stats.longestGap)
    add(tr("Median change between adjacent replies") + " · " + (stats.medianChange?.let { "$it ms" } ?: "—"))
    add(when (stats.accessPoint) {
        ApObservation.SAME_CHANNEL_SWITCH -> tr("Access point changed between readings on the same channel.")
        ApObservation.SWITCH -> tr("The phone changed access points.")
        ApObservation.UNKNOWN -> tr("Access point details incomplete. Roaming cannot be ruled out.")
        ApObservation.UNCHANGED -> tr("No access point change observed.")
    })
    if (stats.channelChanged) add(tr("The phone changed Wi-Fi channels."))
}.joinToString("\n")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Stability(d: Doctor, close: () -> Unit) {
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    var run by remember { mutableStateOf<StabilityRun?>(null) }
    var readings by remember(d.diagnosticEpoch,d.routeGeneration,d.portal) { mutableStateOf(emptyList<Attempt>()) }
    var message by remember(d.diagnosticEpoch,d.routeGeneration,d.portal) { mutableStateOf("") }

    fun stop(reason: String) {
        run = null
        readings = emptyList()
        message = reason
    }
    DisposableEffect(owner, d.diagnosticEpoch) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && run != null) stop(tr("Check stopped"))
        }
        owner?.lifecycle?.addObserver(listener)
        onDispose { owner?.lifecycle?.removeObserver(listener) }
    }
    LaunchedEffect(run, d.routeGeneration, d.diagnosticEpoch, d.portal) {
        val session = run ?: return@LaunchedEffect
        val paths = mutableListOf<StabilityPath>()
        fun stillActive(): Boolean {
            d.refresh()
            val sample = d.pathReading()
            if (run != session || !session.initial.sameRun(sample) ||
                d.activeWifi() != session.network || d.portal) return false
            paths.add(sample)
            return true
        }
        try {
            val success = withTimeoutOrNull(60_000L) {
                repeat(STABILITY_REQUESTS) { i ->
                    if (i > 0) delay(2000)
                    if (!stillActive()) return@withTimeoutOrNull false
                    val result = phoneRequest(session.network)
                    if (!stillActive()) return@withTimeoutOrNull false
                    readings = readings + result
                }
                true
            }
            if (run != session) return@LaunchedEffect
            if (success == null) return@LaunchedEffect stop(tr("Time limit reached. Repeat in the same spot."))
            val stats = stabilityStats(readings.map { it.ms }, paths)
            if (!success || stats == null) return@LaunchedEffect stop(tr("Network or session changed. Start a new check."))
            d.stabilitySummary = stabilityReport(readings, stats)
            message = if (stats.unverified > 0) ProbeResult.guidance(readings)
                else "All phone requests succeeded.|手机端请求全部成功。|Todas las solicitudes del teléfono se completaron.|Alle Anfragen des Telefons waren erfolgreich.|Tüm telefon istekleri başarılı.".localized(Languages.choice.takeUnless { it=="auto" } ?: java.util.Locale.getDefault().language)
            run = null
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            stop(tr("Check stopped"))
        }
    }

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("Connection stability"), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(tr("Keep this phone beside the display. Run 12 HTTPS requests to SmartFrameLab in up to one minute."))
            Text(tr("Site delays affect the times. Missing replies do not measure Wi-Fi packet loss."),
                style = MaterialTheme.typography.bodySmall)
            if (run == null) {
                if (!d.connected || d.portal) Text(d.guidance)
                Button({
                    d.refresh()
                    val route = d.activeWifi()
                    if (route != null && !d.portal) {
                        message = ""
                        d.stabilitySummary = null
                        readings = emptyList()
                        run = StabilityRun(route, d.pathReading())
                    }
                }, Modifier.fillMaxWidth(), enabled = d.connected && !d.portal && !d.running && !d.checkingService) {
                    Text(tr("Start stability check"))
                }
            } else {
                LinearProgressIndicator(progress = { readings.size.toFloat() / STABILITY_REQUESTS }, modifier = Modifier.fillMaxWidth())
                Text(tr("Completed") + " · " + readings.size + "/" + STABILITY_REQUESTS)
                FilledTonalButton({ stop(tr("Check stopped")) }, Modifier.fillMaxWidth()) { Text(tr("Cancel")) }
            }
            d.stabilitySummary?.let { summary ->
                Panel {
                    Text(summary)
                    TextButton({
                        d.stabilitySummary = null
                        readings = emptyList()
                        message = ""
                    }) { Text(tr("Clear stability results")) }
                }
            }
            if (message.isNotEmpty()) Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            TextButton(close, Modifier.fillMaxWidth()) { Text(tr("Done")) }
        }
    }
}
