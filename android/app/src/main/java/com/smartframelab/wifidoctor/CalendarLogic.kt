package com.smartframelab.wifidoctor

import java.time.LocalDate
import java.util.UUID

internal enum class TrialAction(val label: String) {
    CREATE("Create event"), MOVE("Move event"), WRITE_BACK("Write back"), REMOVE("Delete test event")
}

internal enum class TrialPoint(val label: String) {
    SOURCE("Source calendar online"), APP("Companion app"), SCREEN("Display"), NEXT("Next week unchanged")
}

internal enum class TrialState(val label: String) {
    UNCHECKED("Not checked"), MATCH("As expected"), WAITING("Still waiting"),
    MISMATCH("Different result"), ERROR("Error shown"), SKIPPED("Skipped")
}

internal data class TrialReading(val state: TrialState, val seconds: Long)

internal data class TrialStep(
    val action: TrialAction,
    val started: Long,
    val readings: Map<TrialPoint, TrialReading> = emptyMap()
) {
    fun check(point: TrialPoint, state: TrialState, now: Long): TrialStep {
        if (readings[point]?.state == state) return this
        if (state == TrialState.UNCHECKED) return copy(readings = readings - point)
        val reading = TrialReading(state, (now - started).coerceAtLeast(0) / 1000)
        return copy(readings = readings + (point to reading))
    }
}

// Each elapsed time is a manual observation since confirming the action, not a sync measurement.
internal data class CalendarSession(
    val code: String = "SFL-" + UUID.randomUUID().toString().take(6).uppercase(),
    val day: LocalDate = LocalDate.now().plusDays(1),
    val recurring: Boolean = true,
    val twoWay: Boolean = false,
    val action: TrialAction = TrialAction.CREATE,
    val editorOpened: Boolean = false,
    val steps: List<TrialStep> = emptyList()
) {
    val current get() = steps.lastOrNull()?.takeIf { it.action == action }
    val editable get() = !editorOpened && steps.isEmpty() && action == TrialAction.CREATE
    val mode get() = if (twoWay) "Two-way sync" else "One-way sync"
    val points get() = buildList {
        add(TrialPoint.SOURCE)
        add(TrialPoint.APP)
        add(TrialPoint.SCREEN)
        if (recurring && action in listOf(TrialAction.MOVE, TrialAction.WRITE_BACK)) add(TrialPoint.NEXT)
    }
    val next get() = when (action) {
        TrialAction.CREATE -> TrialAction.MOVE
        TrialAction.MOVE -> if (twoWay) TrialAction.WRITE_BACK else TrialAction.REMOVE
        TrialAction.WRITE_BACK -> TrialAction.REMOVE
        TrialAction.REMOVE -> null
    }

    fun start(now: Long): CalendarSession = if (current != null) this
        else copy(steps = steps + TrialStep(action, now))

    fun record(point: TrialPoint, state: TrialState, now: Long): CalendarSession {
        val previous = current ?: return this
        if (point !in points || (state == TrialState.SKIPPED && point != TrialPoint.APP)) return this
        return copy(steps = steps.dropLast(1) + previous.check(point, state, now))
    }

    // Intermediate checks are optional, including providers without a companion app.
    val canAdvance get() = current?.let { step ->
        points.filterNot { it == TrialPoint.APP }.all { step.readings[it]?.state == TrialState.MATCH } &&
            step.readings.values.all { it.state == TrialState.MATCH || it.state == TrialState.SKIPPED }
    } == true

    fun advance(): CalendarSession = if (canAdvance) copy(action = next ?: action) else this
    fun cleanup(): CalendarSession = copy(action = TrialAction.REMOVE)

    fun guidance(): String? {
        val checked = current?.readings ?: return null
        fun differs(point: TrialPoint) = checked[point]?.state in
            setOf(TrialState.MISMATCH, TrialState.ERROR)
        return when {
            differs(TrialPoint.NEXT) -> "Check whether the edit changed the whole series."
            action == TrialAction.REMOVE && checked.values.any { it.state == TrialState.MISMATCH } ->
                "Look for another subscription or a local copy before deleting anything else."
            action == TrialAction.WRITE_BACK && differs(TrialPoint.SOURCE) ->
                "Check write permission, the target calendar and two-way sync on the display."
            differs(TrialPoint.SOURCE) -> "Check the account and calendar on the provider’s website first."
            differs(TrialPoint.APP) -> "Check which calendars the companion app can access."
            differs(TrialPoint.SCREEN) -> "Check the date, time zone and hidden calendars on the display."
            checked.values.any { it.state == TrialState.WAITING } ->
                "Check again after refreshing. A delay alone does not prove a failure."
            canAdvance && action == TrialAction.REMOVE -> "The test event is gone from both the source and display."
            else -> null
        }
    }

    fun report(): String? {
        val observed = steps.filter { it.readings.isNotEmpty() }
        if (observed.isEmpty()) return null
        return buildList {
            add(tr("Calendar sync test") + " · " + tr(mode))
            add(tr("Manual observations since each action was confirmed."))
            for (step in observed) {
                add(tr(step.action.label))
                for (point in TrialPoint.entries) {
                    val read = step.readings[point] ?: continue
                    val time = if (read.state == TrialState.SKIPPED) "" else " · ${read.seconds} s"
                    add("${tr(point.label)} · ${tr(read.state.label)}$time")
                }
            }
            guidance()?.let { add(tr(it)) }
        }.joinToString("\n")
    }
}
