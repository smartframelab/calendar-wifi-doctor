package com.smartframelab.wifidoctor

import android.content.Intent
import android.os.SystemClock
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun CalendarSession.draft(): Intent {
    val begin = day.atTime(15, 0).atZone(ZoneId.systemDefault())
    return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
        putExtra(CalendarContract.Events.TITLE, code)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toInstant().toEpochMilli())
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin.plusMinutes(15).toInstant().toEpochMilli())
        putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE)
        if (recurring) putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY;COUNT=2")
    }
}

private fun CalendarSession.instructions() = when (action) {
    TrialAction.CREATE -> if (recurring) tr("Save two weekly occurrences at 15:00. Check the repeat count in the editor.")
        else tr("Save one event at 15:00.")
    TrialAction.MOVE -> if (recurring) tr("In the source calendar, move only the first occurrence to 15:15. Next week should stay at 15:00.")
        else tr("In the source calendar, move the event to 15:15.")
    TrialAction.WRITE_BACK -> if (recurring) tr("On the display, move only the first occurrence to 15:30. Next week should stay at 15:00.")
        else tr("On the display, move this event to 15:30 in the linked calendar.")
    TrialAction.REMOVE -> tr("In the source calendar, delete only the test event with this code, including its repeats. Check that it disappears.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarTrial(d: Doctor, close: () -> Unit) {
    val trial = d.calendarTrial
    var confirmReset by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var unavailable by remember(trial.code) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(trial.action, trial.code) { scroll.scrollTo(0) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Calendar sync test"), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text(tr("Done")) }
            }
            SelectionContainer {
                Text(trial.code + " · " + trial.day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (trial.editable) {
                TrialOption(tr("Two weekly occurrences"), trial.recurring) {
                    d.calendarTrial = trial.copy(recurring = it)
                }
                TrialOption(tr("Test two-way sync"), trial.twoWay) {
                    d.calendarTrial = trial.copy(twoWay = it)
                }
                Text(tr("Use a private calendar you can edit. Remove reminders and guests. Keep two-way testing off for read-only displays."),
                    style = MaterialTheme.typography.bodySmall)
            } else Text(tr(trial.mode), style = MaterialTheme.typography.labelLarge)
            Text(tr(trial.action.label), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(trial.instructions())
            if (trial.current == null) {
                if (trial.action == TrialAction.CREATE) {
                    if (trial.editable && !unavailable) {
                        FilledTonalButton({
                            runCatching { context.startActivity(trial.draft()) }
                                .onSuccess { d.calendarTrial = trial.copy(editorOpened = true) }
                                .onFailure { unavailable = true }
                        }, Modifier.fillMaxWidth()) { Text(tr("Open calendar editor")) }
                    }
                    if (unavailable) Text(tr("No editor available. Create the event manually with the code above."))
                    if (trial.editorOpened) Text(tr("If you cancelled, create the event manually or reset this test."))
                }
                Button({ d.calendarTrial = trial.start(SystemClock.elapsedRealtime()) }, Modifier.fillMaxWidth()) {
                    Text(if (trial.action == TrialAction.REMOVE) tr("I deleted the test event") else tr("I saved the change"))
                }
            } else {
                Text(tr("Manual observations since each action was confirmed."), style = MaterialTheme.typography.bodySmall)
                for (point in trial.points) {
                    val reading = trial.current?.readings?.get(point)
                    val choices = if (point == TrialPoint.APP) TrialState.entries else TrialState.entries.filterNot { it == TrialState.SKIPPED }
                    ToolRow {
                        Text(tr(point.label), Modifier.weight(1f).align(Alignment.CenterVertically))
                        Choice(choices.map { tr(it.label) }, choices.indexOf(reading?.state ?: TrialState.UNCHECKED).coerceAtLeast(0)) {
                            d.calendarTrial = trial.record(point, choices[it], SystemClock.elapsedRealtime())
                        }
                    }
                    if (reading != null && reading.state != TrialState.SKIPPED) {
                        Text("+${reading.seconds} s", style = MaterialTheme.typography.labelMedium)
                    }
                }
                trial.guidance()?.let { Text(tr(it), color = MaterialTheme.colorScheme.primary) }
                val next = trial.next
                if (trial.canAdvance && next != null) {
                    Button({ d.calendarTrial = trial.advance() }, Modifier.fillMaxWidth()) { Text(tr(next.label)) }
                }
            }
            if (trial.action != TrialAction.REMOVE && trial.next?.let { it != TrialAction.REMOVE || !trial.canAdvance } == true) {
                if (trial.editorOpened || trial.steps.isNotEmpty()) {
                    TextButton({ d.calendarTrial = trial.cleanup() }) { Text(tr("Go to cleanup")) }
                }
            }
            Text(tr("This app cannot read or delete events. Remove the test event yourself before leaving."),
                style = MaterialTheme.typography.bodySmall)
            TextButton({ confirmReset = true }, Modifier.fillMaxWidth()) { Text(tr("Reset calendar test")) }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(tr("Reset calendar test")) },
        text = { Text(trial.code + " · " + tr("Reset clears these notes only. Delete any saved test event in your calendar first.")) },
        confirmButton = {
            TextButton({ d.calendarTrial = CalendarSession(); confirmReset = false }) { Text(tr("Reset calendar test")) }
        },
        dismissButton = { TextButton({ confirmReset = false }) { Text(tr("Cancel")) } }
    )
}

@Composable
private fun TrialOption(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change)
    }
}
