package com.filament.sense.data.connection

import android.util.Log
import com.filament.sense.data.ble.DeviceConnector
import com.filament.sense.domain.model.ConnectionPhase
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.LinkIssue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "ConnectionManager"


data class ConnectionPolicy(
    /** Direct connect normally takes < 1 s with the device advertising every 30 ms. */
    val attemptTimeoutMs: Long = 12_000,
    /** Pauses before attempts 2, 3, … ; attempts = size + 1. */
    val retryDelaysMs: List<Long> = listOf(1_000, 3_000),
    /** Short app switches keep the link; longer background drops it. */
    val backgroundGraceMs: Long = 30_000,
    /** Extra time for the user to answer the system pairing dialog. */
    val pairingTimeoutMs: Long = 60_000,
)

/**
 * Owns the connection lifecycle (A1, R11): connects while the app is visible, drops the link
 * after [ConnectionPolicy.backgroundGraceMs] in background and reconnects on return.
 * Screen ViewModels only read [phase] and call [retry] / [disconnectByUser].
 */
class ConnectionManager(
    private val connector: DeviceConnector,
    private val foreground: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val policy: ConnectionPolicy = ConnectionPolicy(),
) {
    private val _phase = MutableStateFlow(ConnectionPhase.IDLE)
    val phase: StateFlow<ConnectionPhase> = _phase.asStateFlow()

    private var connectJob: Job? = null
    private var pauseJob: Job? = null
    private var started = false

    private val wanted: Boolean
        get() = connector.lastConnectedMac != null && !connector.wasManualDisconnect

    fun start() {
        if (started) return
        started = true
        scope.launch { foreground.collect { visible -> onVisibility(visible) } }
        scope.launch { connector.deviceState.collect { state -> onDeviceState(state) } }
    }

    /** "Connect" button: forget earlier failures and try again now. */
    fun retry() {
        if (connector.lastConnectedMac == null) return
        pauseJob?.cancel()
        startConnecting(force = true)
    }

    fun disconnectByUser() {
        connectJob?.cancel()
        pauseJob?.cancel()
        connector.disconnect()
        _phase.value = ConnectionPhase.IDLE
    }

    private fun onVisibility(visible: Boolean) {
        if (visible) {
            pauseJob?.cancel()
            pauseJob = null
            if (connector.deviceState.value == DeviceState.CONNECTED) {
                _phase.value = ConnectionPhase.CONNECTED
            } else if (wanted) {
                startConnecting(force = false)
            }
            return
        }
        if (connector.deviceState.value == DeviceState.DISCONNECTED && connectJob?.isActive != true) return
        pauseJob?.cancel()
        pauseJob = scope.launch {
            delay(policy.backgroundGraceMs)
            Log.d(TAG, "background for ${policy.backgroundGraceMs} ms: pausing the link")
            connectJob?.cancel()
            _phase.value = ConnectionPhase.PAUSED
            connector.cancelConnection()
        }
    }

    private fun onDeviceState(state: DeviceState) {
        when (state) {
            DeviceState.CONNECTED -> {
                connectJob?.cancel()
                _phase.value = ConnectionPhase.CONNECTED
            }
            DeviceState.DISCONNECTED -> {
                val wasConnected = _phase.value == ConnectionPhase.CONNECTED
                if (wasConnected && foreground.value && wanted) {
                    // Unexpected drop while the user is looking: reconnect right away.
                    startConnecting(force = true)
                } else if (wasConnected) {
                    _phase.value = if (wanted) ConnectionPhase.PAUSED else ConnectionPhase.IDLE
                }
            }
            DeviceState.SCANNING -> {
                // The scan screen takes over; it connects to whatever the user picks.
                connectJob?.cancel()
                _phase.value = ConnectionPhase.IDLE
            }
            DeviceState.CONNECTING -> Unit
        }
    }

    private fun startConnecting(force: Boolean) {
        if (!force && connectJob?.isActive == true) return
        connectJob?.cancel()
        connectJob = scope.launch {
            val mac = connector.lastConnectedMac ?: return@launch
            val attempts = policy.retryDelaysMs.size + 1
            for (attempt in 0 until attempts) {
                if (attempt > 0) {
                    _phase.value = ConnectionPhase.RETRY_WAIT
                    delay(policy.retryDelaysMs[attempt - 1])
                }
                _phase.value = ConnectionPhase.CONNECTING
                connector.connectByAddress(mac)
                val settled: suspend () -> DeviceState = {
                    connector.deviceState.first { it == DeviceState.CONNECTED || it == DeviceState.DISCONNECTED || it == DeviceState.SCANNING }
                }
                var result = withTimeoutOrNull(policy.attemptTimeoutMs) { settled() }
                if (result == null && connector.isBonding) {
                    // The system "Pair" dialog is waiting for the user: cancelling now aborted
                    // the pairing every time someone took longer than the attempt timeout.
                    Log.d(TAG, "attempt ${attempt + 1}: waiting for the user to confirm pairing")
                    result = withTimeoutOrNull(policy.pairingTimeoutMs) { settled() }
                }
                when (result) {
                    DeviceState.CONNECTED -> return@launch  // onDeviceState sets CONNECTED
                    DeviceState.SCANNING -> return@launch
                    null -> {
                        Log.d(TAG, "attempt ${attempt + 1} timed out")
                        connector.cancelConnection()
                    }
                    else -> Log.d(TAG, "attempt ${attempt + 1} failed")
                }
                if (connector.linkIssue.value != LinkIssue.NONE) {
                    // Pairing rejected or wrong firmware: repeating would only pop up pairing
                    // requests. The banner explains what to do; the "Connect" button retries.
                    break
                }
            }
            _phase.value = ConnectionPhase.FAILED
        }
    }
}
