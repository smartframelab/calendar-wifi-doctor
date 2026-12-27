package com.smartframelab.wifidoctor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import java.net.URL
import kotlinx.coroutines.*

// Only user-selected public status pages. Do not probe account, sync or activation APIs.
internal val publicStatusPages = listOf(
    "Google Workspace" to "https://www.google.com/appsstatus/dashboard/",
    "Apple iCloud" to "https://www.apple.com/support/systemstatus/",
    "Microsoft" to "https://status.cloud.microsoft/",
    "Aura Frames" to "https://help.auraframes.com/hc/en-us/articles/18215594461719-Aura-Frames-Systems-Status",
    "DAKboard" to "https://status.dakboard.com/"
)

internal fun statusObservation(trace: String): String {
    // Never copy URL, headers, response text or localized network error text into the report.
    val code = Regex("^HTTP ([0-9]{3}) · ").find(trace)?.groupValues?.get(1)?.toInt()
        ?: return tr("No HTTP reply here. Try another connection before assuming an outage.")
    return "HTTP $code · " + when (code) {
        in 200..299 -> tr("Status page reached. Check the notice for your service.")
        in 300..399 -> tr("Redirect received. Open the page to see its destination.")
        404 -> tr("The page was not found. This does not establish a service outage.")
        else -> tr("The status page returned an error. Check the service separately.")
    }
}

internal enum class DeliveryMark(val label: String) {
    NONE("Not checked"), SEEN("Update visible"), PENDING("Still waiting"), ERROR("Error shown")
}

internal fun compareService(app: DeliveryMark, screen: DeliveryMark): String? = when {
    DeliveryMark.NONE in listOf(app, screen) -> null
    app == DeliveryMark.SEEN && screen == DeliveryMark.SEEN ->
        "This update reached both. Check the original problem again."
    screen == DeliveryMark.SEEN -> "The display received this update. Check the app account and filters."
    app == DeliveryMark.SEEN -> "The app received this update. Check the display connection and filters."
    else -> "Verify the source account and check for a relevant incident before resetting anything."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServiceHealth(d: Doctor, close: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true)) {
        key(d.diagnosticEpoch, d.routeGeneration, d.portal) {
            ServiceContent(d, close)
        }
    }
}

@Composable
private fun ServiceContent(d: Doctor, close: () -> Unit) {
    val model = d.model?.getString("name").orEmpty()
    var provider by remember {
        mutableIntStateOf(publicStatusPages.indexOfFirst {
            model.startsWith(it.first.substringBefore(' '), ignoreCase = true)
        }.coerceAtLeast(0))
    }
    val url = publicStatusPages[provider].second
    var trace by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var app by remember { mutableStateOf(DeliveryMark.NONE) }
    var screen by remember { mutableStateOf(DeliveryMark.NONE) }
    val scope = rememberCoroutineScope()
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    val uri = LocalUriHandler.current
    val epoch = d.diagnosticEpoch
    val generation = d.routeGeneration
    var running by remember { mutableStateOf<Job?>(null) }
    val busy = running != null
    fun cancel() {
        running?.cancel()
        running = null
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) cancel() }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer); cancel() }
    }

    val observation = trace.takeIf { it.isNotEmpty() }?.let(::statusObservation)
    val comparison = compareService(app, screen)?.let(::tr)
    val summary = buildList {
        observation?.let { add(it) }
        if (app != DeliveryMark.NONE || screen != DeliveryMark.NONE) {
            add(tr("Manually checked") + " · " + tr("Companion app") + " · " + tr(app.label))
            add(tr("Display") + " · " + tr(screen.label))
        }
        comparison?.let { add(it) }
    }.takeIf { it.isNotEmpty() }?.joinToString("\n")
    LaunchedEffect(summary) {
        if (summary != null && epoch == d.diagnosticEpoch && generation == d.routeGeneration) {
            d.serviceSummary = tr("Service status")+" · "+publicStatusPages[provider].first+"\n"+summary
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Service status"), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            TextButton({ cancel(); close() }) { Text(tr("Done")) }
        }
        Text(tr("Choose a provider you use. This checks its public status page from this phone. Sync and activation are separate."))
        if (!busy) Choice(publicStatusPages.map { it.first }, provider) {
            if (it != provider) {
                provider = it
                notice = ""
                trace = ""
                app = DeliveryMark.NONE
                screen = DeliveryMark.NONE
                d.serviceSummary = null
            }
        } else Text(publicStatusPages[provider].first)
        SelectionContainer { Text(url, style = MaterialTheme.typography.bodySmall) }
        if (!d.connected || d.portal) Text(d.guidance)
        Button({
            if (busy) cancel() else {
                val route = d.activeWifi() ?: return@Button
                trace = ""
                notice = ""
                d.serviceSummary = null
                running = scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            try { traceService(route, URL(url)) }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { tr("Connection failed") }
                        }
                        if (epoch == d.diagnosticEpoch && generation == d.routeGeneration && route == d.activeWifi()) {
                            trace = result
                        }
                    } finally {
                        if (isActive) running = null
                    }
                }
            }
        }, Modifier.fillMaxWidth(), enabled = busy || (d.connected && !d.portal && !d.running && !d.checkingService)) {
            Text(if (busy) tr("Cancel") else tr("Check status page"))
        }
        if (notice.isNotBlank()) Text(notice)
        if (observation != null) {
            Text(observation, color = MaterialTheme.colorScheme.primary)
            SelectionContainer { Text(trace, style = MaterialTheme.typography.bodySmall) }
        }
        TextButton({
            runCatching { uri.openUri(url) }.onFailure { notice = tr("Guide unavailable") }
        }, enabled = !busy) { Text(tr("Open official status page") + " ↗") }

        Text(tr("Compare one new photo or event in the app and on the display."), style = MaterialTheme.typography.titleMedium)
        val labels = DeliveryMark.entries.map { tr(it.label) }
        ToolRow {
            Text(tr("Companion app"), Modifier.weight(1f).align(Alignment.CenterVertically))
            Choice(labels, app.ordinal) {
                if (it != app.ordinal) {
                    app = DeliveryMark.entries[it]
                    d.serviceSummary = null
                }
            }
        }
        ToolRow {
            Text(tr("Display"), Modifier.weight(1f).align(Alignment.CenterVertically))
            Choice(labels, screen.ordinal) {
                if (it != screen.ordinal) {
                    screen = DeliveryMark.entries[it]
                    d.serviceSummary = null
                }
            }
        }
        if (comparison != null) Text(comparison)
        if (summary == null && d.serviceSummary != null) {
            Text(tr("Previous check"), style = MaterialTheme.typography.labelLarge)
            Text(d.serviceSummary.orEmpty())
        }
        if (d.serviceSummary != null) TextButton({
            cancel()
            trace = ""
            notice = ""
            app = DeliveryMark.NONE
            screen = DeliveryMark.NONE
            d.serviceSummary = null
        }) { Text(tr("Clear service check")) }

        Text("SmartFrameLab", style = MaterialTheme.typography.titleMedium)
        DetailLink(if (model.isEmpty()) tr("Web checker") else tr("View model details") + " · " + model, d.web)
        DetailLink(tr("View router guide"), "https://smartframelab.com/tools/wifi-compatibility/",
            d.routers.getJSONObject(d.router).getString("name"))
        Spacer(Modifier.height(8.dp))
    }
}
