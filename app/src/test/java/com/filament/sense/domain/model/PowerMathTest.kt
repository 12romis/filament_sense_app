package com.filament.sense.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PowerMathTest {

    private fun p(minute: Long, soc: Int, onBattery: Boolean) = PowerStatus(
        socPercent = soc, acInWatts = 0, dcInWatts = 0, acOutWatts = 100, dcOutWatts = 0,
        gridVolts = if (onBattery) 1.8f else 211f, runtimeMinutes = null, gridPresent = !onBattery,
        charging = false, acOn = true, dcOn = false, onBattery = onBattery, fresh = true, enabled = true,
        ageMinutes = 0, timestampMs = minute * 60_000L,
    )

    @Test
    fun outagesFromHistoryRuns() {
        val history = listOf(
            p(0, 100, false), p(5, 100, false),
            p(7, 99, true), p(10, 95, true), p(15, 90, true),  // outage 1
            p(16, 90, false), p(20, 92, false),
            p(30, 92, true), p(35, 88, true),                    // outage 2, still going
        )
        val outages = PowerMath.outages(history.shuffled())
        assertEquals(2, outages.size)
        assertEquals(7 * 60_000L, outages[0].startMs)
        assertEquals(16 * 60_000L, outages[0].endMs)
        assertEquals(9, outages[0].socUsed)
        assertEquals(9 * 60_000L, outages[0].durationMs(0))
        assertNull(outages[1].endMs)
        assertEquals(4, outages[1].socUsed)
        assertEquals(10 * 60_000L, outages[1].durationMs(40 * 60_000L))
    }

    @Test
    fun summaryClipsToWindow() {
        val outages = listOf(
            Outage(startMs = 0, endMs = 60 * 60_000L, socStart = 90, socLowest = 70),
            Outage(startMs = 120 * 60_000L, endMs = null, socStart = 80, socLowest = 75),
        )
        val s = PowerMath.summary(outages, sinceMs = 30 * 60_000L, nowMs = 150 * 60_000L)
        assertEquals(2, s.count)
        assertEquals(60 * 60_000L, s.totalMs)  // 30 min of the first + 30 min of the ongoing one
    }

    @Test
    fun printVerdict() {
        assertEquals(PrintVerdict.FITS, PowerMath.printVerdict(80, 370))
        assertEquals(PrintVerdict.MAY_NOT_FIT, PowerMath.printVerdict(70, 40))
        assertEquals(PrintVerdict.UNKNOWN, PowerMath.printVerdict(null, 40))
        assertEquals(PrintVerdict.UNKNOWN, PowerMath.printVerdict(70, null))
    }

    @Test
    fun formatsDurations() {
        assertEquals("< 1 хв", PowerMath.formatDuration(30_000))
        assertEquals("40 хв", PowerMath.formatDuration(40 * 60_000L))
        assertEquals("2 год 14 хв", PowerMath.formatDuration((2 * 60 + 14) * 60_000L))
    }
}
