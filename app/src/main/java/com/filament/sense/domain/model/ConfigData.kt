package com.filament.sense.domain.model

/** Device settings (get_config, contract v2 §8). Secrets are never returned — only has* flags. */
data class ConfigData(
    val wifiSsid: String = "",
    val wifiHasPassword: Boolean = false,
    val timezone: String = "",
    val telegramEnabled: Boolean = false,
    val telegramHasToken: Boolean = false,
    val telegramChat: String = "",
    val bambuEnabled: Boolean = false,
    val mqttHost: String = "",
    val bambuSerial: String = "",
    val bambuHasCode: Boolean = false,
    val warnGrams: Int = 300,
    val critGrams: Int = 100,
    val humWarnPct: Int = 40,
    val humCritPct: Int = 50,
    val bedStepCelsius: Int = 9,
    val bedStepSeconds: Int = 15,
    val reprintBedCelsius: Int = 55,
    val loadTempCelsius: Int = 220,
    val bleName: String = "FilamentSense",
    // F8: power station (contract v2 §8, config schema v2)
    val bluettiEnabled: Boolean = false,
    val bluettiPollSeconds: Int = 60,
    val powerCapacityWh: Int = 512,
    val powerSocWarn: Int = 30,
    val powerSocCrit: Int = 15,
    val powerOutageDelaySeconds: Int = 60,
    val powerPausePrintSoc: Int = 0,
)

/** calib_get. */
data class CalibrationInfo(val offset: Long, val unitsPerGram: Double, val calibrated: Boolean)
