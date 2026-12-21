package com.smartframelab.wifidoctor

internal data class CheckStats(val replies: Int, val median: Int?) {
    fun encode() = "$replies:${median ?: "-"}"

    companion object {
        fun from(attempts: List<Attempt>): CheckStats {
            require(attempts.size == ProbeResult.count)
            val values = attempts.mapNotNull { it.ms }
            return CheckStats(values.size, ProbeResult.median(values))
        }

        fun decode(row: String): CheckStats? {
            if (row == "0:-") return CheckStats(0, null)
            val count = row.substringBefore(':').toIntOrNull() ?: return null
            val ms = row.substringAfter(':', "").toIntOrNull() ?: return null
            return if (count in 1..ProbeResult.count && ms >= 0) CheckStats(count, ms) else null
        }
    }
}

internal fun appendCheck(previous: String, stats: CheckStats) =
    (listOf(stats.encode()) + previous.lines().takeWhile { CheckStats.decode(it) != null }).take(5).joinToString("\n")

internal data class CheckPair(val older: CheckStats, val newer: CheckStats) {
    val replyDelta get() = newer.replies - older.replies
    val medianDelta get() = if (older.median != null && newer.median != null) newer.median - older.median else null

    fun render(label: (String) -> String): String {
        fun delta(value: Int) = if (value > 0) "+$value" else value.toString()
        fun replies(row: CheckStats) = "${row.replies}/${ProbeResult.count}"
        fun time(row: CheckStats) = row.median?.let { "$it ms" } ?: "—"
        return listOf(
            label("Earlier → Latest selected"),
            label("Verified replies") + "\n${replies(older)} → ${replies(newer)}  (${delta(replyDelta)})",
            label("Median response") + "\n${time(older)} → ${time(newer)}" + (medianDelta?.let { "  (${delta(it)} ms)" } ?: ""),
            label("Only verified replies count. These times measure the phone, not the display.")
        ).joinToString("\n\n")
    }
}
