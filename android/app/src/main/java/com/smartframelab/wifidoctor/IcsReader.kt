package com.smartframelab.wifidoctor

import android.content.ContentResolver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private fun IcsFinding.message() = when (this) {
    IcsFinding.MISSING_ID -> tr("Missing UID. Export again from the original calendar.")
    IcsFinding.DUPLICATE -> tr("Repeated event ID and occurrence. Check for multiple versions before deleting anything.")
    IcsFinding.BAD_TIME -> tr("Check the start, end and recurrence dates. Use a valid date or time format.")
    IcsFinding.BAD_END -> tr("Check end dates and durations. An all-day event ends on the first day it no longer appears.")
    IcsFinding.UNKNOWN_ZONE -> tr("Time zone not recognized. Compare the source and display time zones.")
    IcsFinding.CLOCK_CHANGE -> tr("A clock change skips or repeats this local time. Check the intended hour.")
    IcsFinding.BAD_RULE -> tr("Check the recurrence frequency, interval, count and end date.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IcsReader(d: Doctor, close: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<IcsResult?>(null) }
    var error by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        result = null
        d.icsSummary = null
        error = ""
        busy = true
        scope.launch {
            try {
                val scan = withContext(Dispatchers.IO) {
                    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                    resolver.openInputStream(uri)?.use(IcsAnalysis::inspect) ?: throw IllegalArgumentException()
                }
                result = scan
                d.icsSummary = "ICS · " + tr("Event records") + " " + scan.events + " · " +
                    tr("To review") + " " + scan.flagged
            } catch (e: CancellationException) {
                throw e
            } catch (_: IcsLimit) {
                error = tr("File too large or complex. Export a shorter date range.")
            } catch (_: Exception) {
                error = tr("Could not read this file. Choose a UTF-8 iCalendar 2.0 export.")
            } finally {
                busy = false
            }
        }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(tr("Check an ICS file"), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(tr("Local check up to 2 MiB. Only counts go into the report. No events are added or changed."))
            Button({
                runCatching { picker.launch(arrayOf("*/*")) }.onFailure {
                    error = tr("Could not open the file picker.")
                }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text(tr("Choose .ics file")) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotEmpty()) Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error)
            d.icsSummary?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
            }
            result?.let { scan ->
                if (scan.events == 0) Text(tr("No event records found."))
                else {
                    Panel {
                        Text(tr("All-day events") + " · " + scan.allDay)
                        Text(tr("Recurring exceptions") + " · " + scan.exceptions)
                        Text(tr("Cancelled records") + " · " + scan.cancelled)
                        Text(tr("Floating times") + " · " + scan.floating)
                        if (scan.floating > 0) Text(tr("A floating time follows the local clock. Check whether that was intended."))
                    }
                    if (scan.flagged == 0) Text("No issues found in this file.|文件检查未发现问题。|No se detectaron problemas en el archivo.|Keine Probleme in der Datei gefunden.|Dosyada sorun bulunamadı.".localized(reportLanguage()))
                    scan.findings.forEach { (finding, numbers) ->
                        Panel {
                            Text(tr("Event records") + " · " + numbers.take(4).joinToString(", ") +
                                (if (numbers.size > 4) " … (+" + (numbers.size - 4) + ")" else ""),
                                color = MaterialTheme.colorScheme.primary)
                            Text(finding.message())
                        }
                    }
                }
            }
            if (d.icsSummary != null) TextButton({
                d.icsSummary = null
                result = null
                error = ""
            }, Modifier.fillMaxWidth()) { Text(tr("Clear ICS results")) }
            TextButton(close, Modifier.fillMaxWidth()) { Text(tr("Done")) }
        }
    }
}
