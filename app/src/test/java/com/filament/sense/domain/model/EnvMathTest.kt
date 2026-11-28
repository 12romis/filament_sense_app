package com.filament.sense.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EnvMathTest {
    @Test
    fun absoluteHumidityAndDewPointMatchReferenceValues() {
        // 20 °C, 50 %: ~8.6 g/m³, dew point ~9.3 °C (standard psychrometric tables)
        assertEquals(8.6f, EnvMath.absoluteHumidity(20f, 50f), 0.2f)
        assertEquals(9.3f, EnvMath.dewPoint(20f, 50f), 0.2f)
        // 25 °C, 100 %: dew point equals the temperature
        assertEquals(25f, EnvMath.dewPoint(25f, 100f), 0.05f)
    }

    @Test
    fun drynessBands() {
        assertEquals(EnvMath.Dryness.DRY, EnvMath.dryness(20f))
        assertEquals(EnvMath.Dryness.OK, EnvMath.dryness(35f))
        assertEquals(EnvMath.Dryness.ELEVATED, EnvMath.dryness(45f))
        assertEquals(EnvMath.Dryness.HIGH, EnvMath.dryness(60f))
    }
}
