package com.filament.sense.data.repository

import com.filament.sense.data.ble.BleResult
import com.filament.sense.domain.model.CommandOutcome

/** Contract v2 §5.2 error codes → user-facing Ukrainian text. */
fun errorText(code: String, deviceMessage: String): String = when (code) {
    "not_connected" -> "Немає підключення до FilamentSense"
    "timeout" -> "Пристрій не відповів — спробуй ще раз"
    "write_failed", "too_long" -> "Не вдалося надіслати команду"
    "busy" -> "Принтер зайнятий іншою операцією"
    "printing" -> "Недоступно під час друку"
    "not_stable" -> "Вага не стабілізувалась — не торкайся котушки і спробуй ще раз"
    "not_calibrated" -> "Ваги не відкалібровані"
    "no_spool" -> "На пристрої немає активної котушки"
    "spool_mismatch" -> "На пристрої активна інша котушка"
    "printer_offline" -> "Немає зв'язку з принтером"
    "no_file" -> "Немає файлу для повторного друку"
    "queue_full" -> "Пристрій зайнятий — спробуй за мить"
    "stale_gatt" -> "Прошивка змінилась — перепідключаюсь, спробуй за кілька секунд"
    "invalid_args" -> "Некоректні дані: $deviceMessage"
    else -> if (deviceMessage.isNotBlank()) "Помилка пристрою: $deviceMessage" else "Помилка пристрою ($code)"
}

fun BleResult.toOutcome(successMessage: String): CommandOutcome = when (this) {
    is BleResult.Ok -> CommandOutcome.Success(successMessage)
    is BleResult.Error -> CommandOutcome.Failure(code, errorText(code, message))
}
