package com.filament.sense.domain.repository

import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.PrinterStatus
import kotlinx.coroutines.flow.StateFlow

/** Bambu printer through FilamentSense (contract v2 §4.5). */
interface PrinterRepository {
    val status: StateFlow<PrinterStatus?>
    /** Recent printable files, most recent first. */
    val files: StateFlow<List<String>>

    suspend fun refresh(): CommandOutcome
    suspend fun loadFiles(): CommandOutcome
    suspend fun heatBed(targetCelsius: Int): CommandOutcome
    suspend fun heatNozzle(targetCelsius: Int): CommandOutcome
    suspend fun cancel(): CommandOutcome
    /** [file] null = last printed file; [bedCelsius] null = device default printer.reprint_bed_c. */
    suspend fun reprint(file: String?, bedCelsius: Int?): CommandOutcome
    /** [targetCelsius] null = device default printer.load_temp_c. */
    suspend fun loadFilament(targetCelsius: Int?): CommandOutcome
    suspend fun unloadFilament(): CommandOutcome
}
