package com.filament.sense.domain.model

private const val COLOR_WHITE_ARGB = -1

data class SpoolSlot(
    val id: Int = 0,
    val name: String = "",
    val material: String = "",
    val colorArgb: Int = COLOR_WHITE_ARGB,
    val nominalWeightGrams: Int = 1000,
    /**
     * Snapshot повної (брутто) ваги котушка+філамент на момент натискання baseline;
     * знімається з ESP32. Для активної підключеної котушки перезаписується live BLE-даними.
     */
    val baselineWeight: Float = 0f,
    val remainingGrams: Float = 0f,
    val grossWeightGrams: Float = 0f,
    val hasFilament: Boolean = false,
    val isActive: Boolean = false,
    val startDate: Long? = null,
    /** Unix ms; live з BLE NOTIFY. Null = baseline ще не знімався. */
    val baselineTimestamp: Long? = null,
    /** Unix ms; час останнього отримання даних від пристрою. Null = ще не синхронізовано. */
    val syncTimestamp: Long? = null,
    /** Вага порожньої котушки, якщо відома; null — залишок рахується від номіналу. */
    val coreWeightGrams: Int? = null,
    /** Оцінка залишку на момент реєстрації для вже початої котушки; null — повна. */
    val startNetGrams: Int? = null,
    /** ± похибка залишку від пристрою (етикетка проти реальної ваги), 0 — невідомо. */
    val remainingToleranceGrams: Int = 0,
    /** Стан котушки на пристрої; null — котушка не прив'язана до пристрою або немає зв'язку. */
    val deviceState: DeviceSpoolState? = null,
) {
    /** Near the end the label inaccuracy matters: show "≈ 60 г (±30)". */
    val remainingIsApproximate: Boolean
        get() = remainingToleranceGrams > 0 && remainingGrams < 100f

    val remainingPercent: Float
        get() = if (nominalWeightGrams > 0) {
            (remainingGrams / nominalWeightGrams).coerceIn(0f, 1f)
        } else 0f
}
