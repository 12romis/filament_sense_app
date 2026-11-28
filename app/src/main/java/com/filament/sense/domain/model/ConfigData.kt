package com.filament.sense.domain.model

/** Device settings the app shows today (subset of contract v2 §8; A3 adds the rest). */
data class ConfigData(
    val mqttHost: String,
    val warnGrams: Int,
    val critGrams: Int,
    val reprintBedCelsius: Int,
    val loadTempCelsius: Int,
    val wifiSsid: String,
    val telegramEnabled: Boolean,
    val bambuEnabled: Boolean,
)
