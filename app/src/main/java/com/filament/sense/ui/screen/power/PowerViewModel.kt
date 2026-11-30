package com.filament.sense.ui.screen.power

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.filament.sense.domain.model.BluettiStatus
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.Outage
import com.filament.sense.domain.model.OutageSummary
import com.filament.sense.domain.model.PowerMath
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.PrintVerdict
import com.filament.sense.domain.repository.DeviceRepository
import com.filament.sense.domain.repository.HistoryRepository
import com.filament.sense.domain.repository.PrinterRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000L

enum class PowerRange(val label: String, val ms: Long) {
    DAY("24 год", 24L * 60 * 60 * 1000L),
    WEEK("7 днів", WEEK_MS),
}

data class PowerUiState(
    val status: PowerStatus? = null,
    val connected: Boolean = false,
    val range: PowerRange = PowerRange.DAY,
    /** History in the selected range, oldest first. */
    val history: List<PowerStatus> = emptyList(),
    /** Outages of the last 7 days, newest first. */
    val outages: List<Outage> = emptyList(),
    val week: OutageSummary = OutageSummary(0, 0),
    /** Minutes left of the running print; null when nothing prints. */
    val printRemainingMinutes: Int? = null,
    val verdict: PrintVerdict = PrintVerdict.UNKNOWN,
    val station: BluettiStatus? = null,
    val nowMs: Long = System.currentTimeMillis(),
)

/** Power station screen (F8, docs/bluetti-plan.md P2). */
@HiltViewModel
class PowerViewModel @Inject constructor(
    private val deviceRepository: DeviceRepository,
    historyRepository: HistoryRepository,
    printerRepository: PrinterRepository,
) : ViewModel() {

    private val range = MutableStateFlow(PowerRange.DAY)
    private val station = MutableStateFlow<BluettiStatus?>(null)

    val state: StateFlow<PowerUiState> = combine(
        deviceRepository.powerStatus,
        deviceRepository.deviceState,
        historyRepository.powerHistory(System.currentTimeMillis() - WEEK_MS),
        printerRepository.status,
        combine(range, station) { r, s -> r to s },
    ) { status, deviceState, week, printer, (r, s) ->
        val now = System.currentTimeMillis()
        val printing = printer?.gcodeState in PRINTING_STATES
        val printLeft = if (printing) printer?.remainingMinutes else null
        val outages = PowerMath.outages(week)
        PowerUiState(
            status = status,
            connected = deviceState == DeviceState.CONNECTED,
            range = r,
            history = week.filter { it.timestampMs >= now - r.ms },
            outages = outages.sortedByDescending { it.startMs },
            week = PowerMath.summary(outages, now - WEEK_MS, now),
            printRemainingMinutes = printLeft,
            verdict = if (status?.onBattery == true) PowerMath.printVerdict(printLeft, status.runtimeMinutes)
                      else PrintVerdict.UNKNOWN,
            station = s,
            nowMs = now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PowerUiState())

    init {
        refreshStation()
    }

    fun setRange(r: PowerRange) { range.value = r }

    fun refreshStation(forget: Boolean = false) {
        viewModelScope.launch { station.value = deviceRepository.bluettiStatus(forget) ?: station.value }
    }

    private companion object {
        val PRINTING_STATES = setOf("RUNNING", "PAUSE", "PREPARE")
    }
}
