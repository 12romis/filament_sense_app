package com.filament.sense.ui.screen.printer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.PrinterStatus
import com.filament.sense.domain.model.SpoolSlot
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.repository.PrinterRepository
import com.filament.sense.domain.usecase.GetSpoolsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PrinterViewModel @Inject constructor(
    deviceRepository: DeviceRepository,
    private val printer: PrinterRepository,
    getSpools: GetSpoolsUseCase,
) : ViewModel() {

    val deviceState: StateFlow<DeviceState> = deviceRepository.deviceState
    /** Defaults for the reprint bed temperature and filament load temperature. */
    val config: StateFlow<ConfigData?> = deviceRepository.config
    val printerStatus: StateFlow<PrinterStatus?> = printer.status
    val filesList: StateFlow<List<String>> = printer.files

    val activeSpool: StateFlow<SpoolSlot?> = getSpools()
        .map { spools -> spools.firstOrNull { it.isActive } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _lastSyncTime = MutableStateFlow<Long?>(null)
    val lastSyncTime: StateFlow<Long?> = _lastSyncTime.asStateFlow()

    /** Result of the last command; the screen shows it in a snackbar and calls [clearMessage]. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            printer.status.collect { status ->
                if (status != null) _lastSyncTime.value = System.currentTimeMillis()
            }
        }
    }

    private fun run(showSuccess: Boolean = true, block: suspend () -> CommandOutcome) {
        viewModelScope.launch {
            val outcome = block()
            if (showSuccess || !outcome.isSuccess) _message.value = outcome.text
        }
    }

    fun clearMessage() { _message.value = null }

    fun refresh() = run(showSuccess = false) { printer.refresh() }
    fun heatBed(targetCelsius: Int) = run { printer.heatBed(targetCelsius) }
    fun heatNozzle(targetCelsius: Int) = run { printer.heatNozzle(targetCelsius) }
    fun cancel() = run { printer.cancel() }

    /** [bedCelsius] null — device default (printer.reprint_bed_c). */
    fun reprint(fileOverride: String = "", bedCelsius: Int? = null) =
        run { printer.reprint(fileOverride.ifBlank { null }, bedCelsius) }

    /** [targetCelsius] null — device default (printer.load_temp_c), fixes the fixed 250 °C (R15). */
    fun loadFilament(targetCelsius: Int? = null) = run { printer.loadFilament(targetCelsius) }
    fun unloadFilament() = run { printer.unloadFilament() }
    fun requestFilesList() = run(showSuccess = false) { printer.loadFiles() }
}
