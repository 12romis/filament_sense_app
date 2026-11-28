package com.filament.sense.domain.model

/** get_info response. */
data class DeviceInfo(
    val firmware: String,
    val idf: String,
    val protocol: Int,
    val mac: String,
    val uptimeSeconds: Long,
    val heapMin: Long,
    val wifiRssi: Int,
    val resetReason: String,
)
