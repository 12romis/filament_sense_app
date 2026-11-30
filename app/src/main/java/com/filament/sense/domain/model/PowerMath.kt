package com.filament.sense.domain.model

/** One power outage reconstructed from the power history (records with on_battery). */
data class Outage(
    val startMs: Long,
    /** null = still going on (the last record is on battery). */
    val endMs: Long?,
    val socStart: Int,
    val socLowest: Int,
) {
    val socUsed: Int get() = (socStart - socLowest).coerceAtLeast(0)
    fun durationMs(nowMs: Long): Long = (endMs ?: nowMs) - startMs
}

data class OutageSummary(val count: Int, val totalMs: Long)

enum class PrintVerdict { FITS, MAY_NOT_FIT, UNKNOWN }

/** Pure helpers for the power screen (F8); unit-tested without Android. */
object PowerMath {

    /**
     * Outages from history ordered by time: a run of on_battery records. The device writes one
     * record at the start and one at the end of every outage, plus one per history period.
     */
    fun outages(history: List<PowerStatus>): List<Outage> {
        val result = mutableListOf<Outage>()
        var start: PowerStatus? = null
        var lowest = 100
        for (p in history.sortedBy { it.timestampMs }) {
            if (p.onBattery) {
                if (start == null) {
                    start = p
                    lowest = p.socPercent
                } else {
                    lowest = minOf(lowest, p.socPercent)
                }
            } else if (start != null) {
                result += Outage(start.timestampMs, p.timestampMs, start.socPercent, minOf(lowest, p.socPercent))
                start = null
            }
        }
        start?.let { result += Outage(it.timestampMs, null, it.socPercent, lowest) }
        return result
    }

    fun summary(outages: List<Outage>, sinceMs: Long, nowMs: Long): OutageSummary {
        val recent = outages.filter { (it.endMs ?: nowMs) >= sinceMs }
        val total = recent.sumOf { o -> (o.endMs ?: nowMs) - maxOf(o.startMs, sinceMs) }
        return OutageSummary(recent.size, total.coerceAtLeast(0))
    }

    /** Will the station carry the rest of the print at the current load? */
    fun printVerdict(printRemainingMinutes: Int?, runtimeMinutes: Int?): PrintVerdict = when {
        printRemainingMinutes == null || runtimeMinutes == null || runtimeMinutes <= 0 -> PrintVerdict.UNKNOWN
        printRemainingMinutes <= runtimeMinutes -> PrintVerdict.FITS
        else -> PrintVerdict.MAY_NOT_FIT
    }

    /** "2 год 14 хв" / "40 хв" / "< 1 хв". */
    fun formatDuration(ms: Long): String {
        val minutes = ms / 60_000L
        return when {
            minutes < 1 -> "< 1 хв"
            minutes < 60 -> "$minutes хв"
            else -> "${minutes / 60} год ${minutes % 60} хв"
        }
    }
}
