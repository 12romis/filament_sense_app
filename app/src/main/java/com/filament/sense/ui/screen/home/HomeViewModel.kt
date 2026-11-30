package com.filament.sense.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.ConnectionPhase
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.EnvData
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.LinkIssue
import com.filament.sense.domain.model.Measurement
import com.filament.sense.domain.model.SpoolSlot
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.model.PrinterStatus
import com.filament.sense.domain.model.PrinterUiState
import com.filament.sense.domain.repository.PrinterRepository
import com.filament.sense.domain.repository.SpoolRepository
import com.filament.sense.domain.usecase.GetMeasurementsUseCase
import com.filament.sense.domain.usecase.GetSpoolsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val deviceState: DeviceState = DeviceState.DISCONNECTED,
    val deviceName: String = "",
    val spools: List<SpoolSlot> = emptyList(),
    val activeSpool: SpoolSlot? = null,
    val envData: EnvData? = null,
    /** F8: power station snapshot; null = no station data from the device. */
    val power: PowerStatus? = null,
    val printerState: PrinterUiState = PrinterUiState.NO_DEVICE,
    val printer: PrinterStatus? = null,
    val activeMeasurements: List<Measurement> = emptyList(),
    /** true = тихий auto-reconnect не вдався, показати CTA "Шукати пристрій" */
    val showReconnectCta: Boolean = false,
    /** true = є збережений MAC для прямого підключення */
    val hasLastMac: Boolean = false,
    /** Connection works at radio level but cannot be used (pairing / old firmware). */
    val linkIssue: LinkIssue = LinkIssue.NONE,
    val connectionPhase: ConnectionPhase = ConnectionPhase.IDLE,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getSpools: GetSpoolsUseCase,
    private val getMeasurements: GetMeasurementsUseCase,
    private val deviceRepo: DeviceRepository,
    private val spoolRepo: SpoolRepository,
    private val printerRepo: PrinterRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        // Connecting, retries and the background pause live in ConnectionManager (A1, R11).
        viewModelScope.launch {
            deviceRepo.connectionPhase.collect { phase ->
                _state.value = _state.value.copy(
                    connectionPhase = phase,
                    showReconnectCta = phase == ConnectionPhase.FAILED,
                )
            }
        }
        viewModelScope.launch {
            deviceRepo.linkIssue.collect { issue ->
                _state.value = _state.value.copy(linkIssue = issue)
            }
        }
        viewModelScope.launch {
            spoolRepo.envData.collect { env ->
                _state.value = _state.value.copy(envData = env)
            }
        }
        viewModelScope.launch {
            deviceRepo.powerStatus.collect { p -> _state.value = _state.value.copy(power = p) }
        }
        viewModelScope.launch {
            combine(deviceRepo.deviceState, deviceRepo.snapshot, printerRepo.status) { device, snap, status ->
                PrinterUiState.of(device, snap, status) to status
            }.distinctUntilChanged().collect { (ui, status) ->
                _state.value = _state.value.copy(printerState = ui, printer = status)
            }
        }
        viewModelScope.launch {
            combine(
                deviceRepo.deviceState,
                deviceRepo.deviceName,
                getSpools(),
            ) { deviceState, deviceName, spools ->
                Triple(deviceState, deviceName, spools)
            }.collect { (deviceState, deviceName, spools) ->
                val current = _state.value
                // Читаємо щоразу: MAC з'являється після першого підключення через пошук.
                val hasMac = deviceRepo.lastConnectedMac != null

                _state.value = current.copy(
                    deviceState = deviceState,
                    deviceName = deviceName,
                    spools = spools,
                    activeSpool = spools.firstOrNull { it.isActive },
                    hasLastMac = hasMac,
                )
            }
        }

        // Відстежуємо активну котушку; при зміні перепідписуємось на її bucketed measurements
        viewModelScope.launch {
            @Suppress("OPT_IN_USAGE")
            getSpools()
                .map { spools -> spools.firstOrNull { it.isActive }?.id }
                .distinctUntilChanged()
                .flatMapLatest { spoolId ->
                    if (spoolId == null) flowOf(emptyList())
                    else getMeasurements(spoolId)
                }
                .collect { measurements ->
                    _state.value = _state.value.copy(activeMeasurements = measurements)
                }
        }
    }

    fun triggerReconnect() = deviceRepo.retryConnection()
}
