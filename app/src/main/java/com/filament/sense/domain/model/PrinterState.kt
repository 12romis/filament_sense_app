package com.filament.sense.domain.model

/** What the UI says about the printer; always has a value, also without a link or data. */
enum class PrinterUiState(val label: String) {
    NO_DEVICE("Немає зв'язку"),
    CONNECTING("Підключення…"),
    OFFLINE("Не в мережі"),
    NO_DATA("Немає даних"),
    IDLE("Очікує"),
    PREPARING("Підготовка"),
    HEATING("Нагрів столу"),
    PRINTING("Друкується"),
    PAUSED("Пауза"),
    FINISHED("Завершено"),
    ERROR("Помилка");

    /** Progress and time left describe a running job. */
    val jobActive: Boolean get() = this == PRINTING || this == PAUSED || this == PREPARING

    companion object {
        fun of(device: DeviceState, snapshot: DeviceSnapshot?, status: PrinterStatus?): PrinterUiState = when {
            device == DeviceState.CONNECTING -> CONNECTING
            device != DeviceState.CONNECTED -> NO_DEVICE
            snapshot != null && !snapshot.printerLink -> OFFLINE
            status == null -> NO_DATA
            else -> when (status.gcodeState.uppercase()) {
                "RUNNING" -> PRINTING
                "PAUSE", "PAUSED" -> PAUSED
                "PREPARE", "SLICING" -> PREPARING
                "FAILED", "ERROR", "STOPPED" -> if (snapshot?.printerBusy == true) HEATING else ERROR
                "FINISH", "FINISHED" -> if (snapshot?.printerBusy == true) HEATING else FINISHED
                "IDLE" -> if (snapshot?.printerBusy == true) HEATING else IDLE
                else -> NO_DATA
            }
        }
    }
}
