package com.filament.sense.domain.model

/** Asynchronous EVT events (contract v2 §5.3). */
sealed interface DeviceEvent {
    data class SpoolRemoved(val grossGrams: Float) : DeviceEvent
    data class SpoolReturned(val grossGrams: Float, val spoolId: Long) : DeviceEvent
    data class SuspectNewSpool(val grossGrams: Float, val deltaGrams: Float) : DeviceEvent
    data class SpoolFinished(val spoolId: Long) : DeviceEvent
    data class Threshold(val critical: Boolean, val remainingGrams: Float) : DeviceEvent
    data class Humidity(val level: String, val humidity: Float) : DeviceEvent
    data class Print(val type: String, val file: String, val reason: String) : DeviceEvent
    data class ConfigChanged(val keys: List<String>) : DeviceEvent
    /** calib_stream sample, 5 Hz. */
    data class CalibRaw(val raw: Long, val grams: Float, val stable: Boolean) : DeviceEvent
    data class Other(val name: String) : DeviceEvent
}
