package com.filament.sense.domain.model

/**
 * BLUETTI power station as the device last read it (POWER characteristic, contract v2 §3a)
 * or as one power history record (§7, flags bit 7).
 */
data class PowerStatus(
    val socPercent: Int,
    val acInWatts: Int,
    val dcInWatts: Int,
    val acOutWatts: Int,
    val dcOutWatts: Int,
    val gridVolts: Float,
    /** On battery at the smoothed load; null = unknown / nothing drawn. */
    val runtimeMinutes: Int?,
    val gridPresent: Boolean,
    val charging: Boolean,
    val acOn: Boolean,
    val dcOn: Boolean,
    /** Outage confirmed by the device (grid gone longer than power.outage_delay_s). */
    val onBattery: Boolean,
    /** The device polled the station recently; false = data is stale or the link is lost. */
    val fresh: Boolean,
    /** bluetti.enabled on the device. */
    val enabled: Boolean,
    val ageMinutes: Int,
    val timestampMs: Long,
) {
    val inWatts: Int get() = acInWatts + dcInWatts
    val outWatts: Int get() = acOutWatts + dcOutWatts
}

/** bluetti_status (contract v2 §4). */
data class BluettiStatus(
    val enabled: Boolean,
    val found: Boolean,
    val name: String,
    val polls: Long,
    val failures: Long,
    val lastError: String,
    val lastPollMs: Long,
    val fresh: Boolean,
)
