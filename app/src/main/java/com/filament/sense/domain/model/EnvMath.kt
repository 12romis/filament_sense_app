package com.filament.sense.domain.model

import kotlin.math.exp
import kotlin.math.ln

/** Derived humidity values (Magnus formula, valid roughly −45…60 °C). */
object EnvMath {
    /** Grams of water per cubic metre of air. */
    fun absoluteHumidity(tempC: Float, relHumidityPct: Float): Float {
        val saturation = 6.112 * exp(17.67 * tempC / (tempC + 243.5))
        return (saturation * relHumidityPct * 2.1674 / (273.15 + tempC)).toFloat()
    }

    /** Temperature at which the air in the box would start to condense, °C. */
    fun dewPoint(tempC: Float, relHumidityPct: Float): Float {
        val rh = relHumidityPct.coerceIn(0.1f, 100f)
        val gamma = ln(rh / 100.0) + 17.62 * tempC / (243.12 + tempC)
        return (243.12 * gamma / (17.62 - gamma)).toFloat()
    }

    enum class Dryness(val label: String) {
        DRY("сухо — ідеально для філаменту"),
        OK("нормально"),
        ELEVATED("підвищена — варто перевірити силікагель"),
        HIGH("висока — PLA/PETG/нейлон вбирають вологу"),
    }

    fun dryness(relHumidityPct: Float): Dryness = when {
        relHumidityPct < 30f -> Dryness.DRY
        relHumidityPct < 40f -> Dryness.OK
        relHumidityPct < 50f -> Dryness.ELEVATED
        else -> Dryness.HIGH
    }
}
