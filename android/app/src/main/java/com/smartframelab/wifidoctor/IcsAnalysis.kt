package com.smartframelab.wifidoctor

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

internal enum class IcsFinding {
    MISSING_ID, DUPLICATE, BAD_TIME, BAD_END, UNKNOWN_ZONE, CLOCK_CHANGE, BAD_RULE
}

// Never return file names, property values, network addresses or event identifiers.
internal data class IcsResult(
    val events: Int,
    val allDay: Int,
    val floating: Int,
    val exceptions: Int,
    val cancelled: Int,
    val findings: Map<IcsFinding, List<Int>>
) {
    val flagged get() = findings.values.flatten().distinct().size
}

internal class IcsLimit : Exception()

/** Targeted VEVENT diagnostics. No recurrence expansion, attachments, links or calendar writes. */
internal object IcsAnalysis {
    const val maxBytes = 2 * 1024 * 1024
    private val stamp = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", java.util.Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val frequencies = setOf("SECONDLY", "MINUTELY", "HOURLY", "DAILY", "WEEKLY", "MONTHLY", "YEARLY")
    private val keep = setOf("UID", "DTSTART", "DTEND", "DURATION", "RRULE", "RECURRENCE-ID", "STATUS")

    private data class Field(val name: String, val value: String, val type: String?, val zone: String?)
    private data class Moment(val time: LocalDateTime, val allDay: Boolean, val zone: String?) {
        val floating get() = !allDay && zone == null
    }

    private fun readCalendar(stream: InputStream): String {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(count > 0)
            if (out.size() + count > maxBytes) throw IcsLimit()
            out.write(buffer, 0, count)
        }
        // A folded line may split a UTF-8 character. Unfold before decoding (RFC 5545 §3.1).
        val raw = out.toByteArray()
        var used = 0
        var line = 0
        var lines = 0
        var i = 0
        while (i < raw.size) {
            val c = raw[i++].toInt()
            if (c == 10 || c == 13) {
                if (c == 13 && i < raw.size && raw[i].toInt() == 10) i++
                if (i < raw.size && (raw[i].toInt() == 32 || raw[i].toInt() == 9)) {
                    i++
                    continue
                }
                if (++lines > 50000) throw IcsLimit()
                raw[used++] = 10
                line = 0
            } else {
                if (++line > 16384) throw IcsLimit()
                require(c != 0)
                raw[used++] = c.toByte()
            }
        }
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw, 0, used)).toString().removePrefix("\uFEFF")
    }

    private fun parseField(line: String): Field {
        var quoted = false
        var from = 0
        var name = ""
        var type: String? = null
        var zone: String? = null
        for ((index, ch) in line.withIndex()) {
            if (ch == '"') quoted = !quoted
            if (quoted || (ch != ';' && ch != ':')) continue
            val token = line.substring(from, index)
            if (from == 0) {
                require(token.isNotBlank())
                name = token.uppercase()
            } else {
                val parameter = token.substringAfter('=').removeSurrounding("\"")
                when (token.substringBefore('=').uppercase()) {
                    "TZID" -> zone = parameter
                    "VALUE" -> type = parameter.uppercase()
                }
            }
            if (ch == ':') return Field(name, line.substring(index + 1), type, zone)
            from = index + 1
        }
        throw IllegalArgumentException()
    }

    private fun moment(field: Field): Moment? {
        val v = field.value.uppercase()
        return try {
            when {
                field.type == "DATE" && v.length == 8 && field.zone == null ->
                    Moment(LocalDate.parse(v, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(), true, null)
                field.type != null && field.type != "DATE-TIME" -> null
                v.length == 16 && v.endsWith("Z") && field.zone == null ->
                    Moment(LocalDateTime.parse(v.dropLast(1), stamp), false, "UTC")
                v.length == 15 -> Moment(LocalDateTime.parse(v, stamp), false, field.zone)
                else -> null
            }
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun validRule(value: String, start: Moment?): Boolean {
        val parts = mutableMapOf<String, String>()
        for (pair in value.uppercase().split(';')) {
            val key = pair.substringBefore('=')
            val part = pair.substringAfter('=', "")
            if (key.isBlank() || part.isBlank() || parts.put(key, part) != null) return false
        }
        if (parts["FREQ"] !in frequencies) return false
        for (key in listOf("COUNT", "INTERVAL")) {
            if (key in parts && (parts[key]?.toIntOrNull() ?: 0) < 1) return false
        }
        val until = parts["UNTIL"] ?: return true
        if ("COUNT" in parts || start == null) return false
        val end = moment(Field("UNTIL", until, if (start.allDay) "DATE" else null, null)) ?: return false
        return start.floating == end.floating
    }

    fun inspect(stream: InputStream): IcsResult {
        val events = mutableListOf<Map<String, Field>>()
        val stack = mutableListOf<String>()
        var current = mutableMapOf<String, Field>()
        val declaredZones = mutableSetOf<String>()
        var closed = false
        var version = false
        var cancellation = false
        for (line in readCalendar(stream).lineSequence()) {
            if (line.isBlank()) continue
            require(!closed)
            val field = parseField(line)
            when (field.name) {
                "BEGIN" -> {
                    val component = field.value.uppercase()
                    require(component.isNotBlank() && (stack.isEmpty() == (component == "VCALENDAR")))
                    if (stack.size >= 8) throw IcsLimit()
                    if (component == "VEVENT") {
                        require(stack.size == 1)
                        if (events.size >= 5000) throw IcsLimit()
                        current = mutableMapOf()
                    }
                    stack.add(component)
                }
                "END" -> {
                    require(stack.isNotEmpty() && stack.last() == field.value.uppercase())
                    if (stack.removeAt(stack.lastIndex) == "VEVENT") events.add(current)
                    closed = stack.isEmpty()
                }
                else -> when (stack.lastOrNull()) {
                    null -> throw IllegalArgumentException()
                    "VCALENDAR" -> when (field.name) {
                        "VERSION" -> version = field.value == "2.0"
                        "METHOD" -> cancellation = field.value.equals("CANCEL", true)
                    }
                    "VTIMEZONE" -> if (field.name == "TZID") declaredZones.add(field.value)
                    "VEVENT" -> if (field.name in keep) require(current.put(field.name, field) == null)
                }
            }
        }
        require(closed && version)

        val seen = mutableSetOf<Pair<String, Moment?>>()
        val issues = mutableMapOf<IcsFinding, MutableList<Int>>()
        var allDay = 0
        var floating = 0
        var exceptions = 0
        var cancelled = 0
        val known = ZoneId.getAvailableZoneIds()
        events.forEachIndexed { index, event ->
            val flagged = mutableSetOf<IcsFinding>()
            val uid = event["UID"]?.value
            val start = event["DTSTART"]?.let(::moment)
            val end = event["DTEND"]?.let(::moment)
            val occurrence = event["RECURRENCE-ID"]?.let(::moment)
            val cancelledEvent = cancellation || event["STATUS"]?.value.equals("CANCELLED", true)
            if (cancelledEvent) cancelled++
            if (start?.allDay == true) allDay++
            if (start?.floating == true) floating++
            if (occurrence != null) exceptions++
            if (uid.isNullOrBlank()) flagged.add(IcsFinding.MISSING_ID)
            else if (occurrence != null || "RECURRENCE-ID" !in event) {
                if (!seen.add(uid to occurrence)) flagged.add(IcsFinding.DUPLICATE)
            }
            if ((start == null && (!cancelledEvent || "DTSTART" in event)) ||
                (end == null && "DTEND" in event) || (occurrence == null && "RECURRENCE-ID" in event)
            ) flagged.add(IcsFinding.BAD_TIME)
            for (value in listOfNotNull(start, end, occurrence)) {
                val zone = value.zone ?: continue
                if (zone in known) {
                    if (ZoneId.of(zone).rules.getValidOffsets(value.time).size != 1) flagged.add(IcsFinding.CLOCK_CHANGE)
                } else if (zone !in declaredZones) flagged.add(IcsFinding.UNKNOWN_ZONE)
            }
            if (start != null && end != null) {
                val bad = when {
                    start.allDay != end.allDay || start.floating != end.floating -> true
                    start.zone == end.zone -> end.time <= start.time
                    start.zone in known && end.zone in known ->
                        end.time.atZone(ZoneId.of(end.zone)).toInstant() <= start.time.atZone(ZoneId.of(start.zone)).toInstant()
                    else -> false
                }
                if (bad) flagged.add(IcsFinding.BAD_END)
            }
            if ("DTEND" in event && "DURATION" in event) flagged.add(IcsFinding.BAD_END)
            event["RRULE"]?.let { if (!validRule(it.value, start)) flagged.add(IcsFinding.BAD_RULE) }
            for (issue in flagged) issues.getOrPut(issue) { mutableListOf() }.add(index + 1)
        }
        return IcsResult(events.size, allDay, floating, exceptions, cancelled, issues)
    }
}
