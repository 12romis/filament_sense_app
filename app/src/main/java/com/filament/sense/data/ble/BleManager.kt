package com.filament.sense.data.ble

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.filament.sense.data.ble.protocol.CommandJson
import com.filament.sense.data.ble.protocol.DeviceMessage
import com.filament.sense.data.ble.protocol.EvtReassembler
import com.filament.sense.data.ble.protocol.PowerCodec
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.data.ble.protocol.HistoryCodec
import com.filament.sense.data.ble.protocol.HistoryFrame
import com.filament.sense.data.ble.protocol.HistoryRecordDto
import com.filament.sense.data.ble.protocol.StateCodec
import com.filament.sense.domain.model.DeviceEvent
import com.filament.sense.domain.model.DeviceSnapshot
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.LinkIssue
import com.filament.sense.domain.model.PrinterStatus
import com.welie.blessed.BluetoothCentralManager
import com.welie.blessed.BluetoothCentralManagerCallback
import com.welie.blessed.BluetoothPeripheral
import com.welie.blessed.BluetoothPeripheralCallback
import com.welie.blessed.BondState
import com.welie.blessed.ConnectionPriority
import com.welie.blessed.GattStatus
import com.welie.blessed.HciStatus
import com.welie.blessed.ScanFailure
import com.welie.blessed.WriteType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BleManager"
private const val PREF_LAST_MAC = "last_connected_mac"
private const val PREF_LAST_NAME = "last_connected_name"
private const val REQUESTED_MTU = 247

/** Raw command answer; repositories translate it into [com.filament.sense.domain.model.CommandOutcome]. */
sealed interface BleResult {
    data class Ok(val res: JSONObject) : BleResult
    data class Error(val code: String, val message: String) : BleResult
}

internal const val STALE_GATT = "stale_gatt"

/** Only a full queue means "busy"; CMD itself never answers with the handle errors below. */
internal fun cmdWriteError(status: GattStatus): BleResult.Error = when (status) {
    GattStatus.PREPARE_QUEUE_FULL -> BleResult.Error("queue_full", "пристрій зайнятий")
    GattStatus.WRITE_NOT_PERMITTED, GattStatus.INVALID_HANDLE, GattStatus.ATTRIBUTE_NOT_FOUND,
    GattStatus.REQUEST_NOT_SUPPORTED -> BleResult.Error(STALE_GATT, "застарілий кеш BLE")
    else -> BleResult.Error("write_failed", "запис відхилено: $status")
}

/**
 * BLE central for contract v2 (filament_sense/docs/shared/02_ble_contract_v2.md).
 *
 * Session setup after connect: v2 service check → MTU 247 → bond (LE Secure Connections;
 * the device accepts new bonds only inside its pairing window) → notifications EVT, STATE,
 * PRINTER → STATE read (proves encryption) → [DeviceState.CONNECTED].
 */
@Singleton
class BleManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: SharedPreferences,
) : DeviceLink, DeviceConnector {

    // ── Public state ────────────────────────────────────────────────────────

    private val _deviceState = MutableStateFlow(DeviceState.DISCONNECTED)
    override val deviceState: StateFlow<DeviceState> = _deviceState.asStateFlow()

    private val _deviceName = MutableStateFlow("")
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    private val _snapshot = MutableStateFlow<DeviceSnapshot?>(null)
    override val snapshot: StateFlow<DeviceSnapshot?> = _snapshot.asStateFlow()

    private val _printerStatus = MutableStateFlow<PrinterStatus?>(null)
    override val printerStatus: StateFlow<PrinterStatus?> = _printerStatus.asStateFlow()

    private val _powerStatus = MutableStateFlow<PowerStatus?>(null)
    override val powerStatus: StateFlow<PowerStatus?> = _powerStatus.asStateFlow()

    private val _events = MutableSharedFlow<DeviceEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<DeviceEvent> = _events.asSharedFlow()

    private val _linkIssue = MutableStateFlow(LinkIssue.NONE)
    override val linkIssue: StateFlow<LinkIssue> = _linkIssue.asStateFlow()

    private val _firmwareVersion = MutableStateFlow<String?>(null)
    val firmwareVersion: StateFlow<String?> = _firmwareVersion.asStateFlow()

    data class ScanEvent(val peripheral: BluetoothPeripheral, val isFilamentSense: Boolean)

    private val _scanResults = MutableSharedFlow<ScanEvent>(replay = 0, extraBufferCapacity = 64)
    val scanResults: SharedFlow<ScanEvent> = _scanResults.asSharedFlow()

    private val _scanFailure = MutableStateFlow<String?>(null)
    val scanFailure: StateFlow<String?> = _scanFailure.asStateFlow()

    private val _debugInfo = MutableStateFlow("idle")
    val debugInfo: StateFlow<String> = _debugInfo.asStateFlow()

    override val lastConnectedMac: String?
        get() = prefs.getString(PREF_LAST_MAC, null)

    /** true якщо disconnect() був викликаний явно (не обрив зв'язку) */
    override var wasManualDisconnect: Boolean = false
        private set

    // ── Internals ────────────────────────────────────────────────────────────

    private var connectedPeripheral: BluetoothPeripheral? = null
    private var connectingPeripheral: BluetoothPeripheral? = null
    private val reassembler = EvtReassembler()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<BleResult>>()
    private val seq = AtomicInteger(0)

    /** HISTORY frames of the running sync; null when no sync is waiting for them. */
    @Volatile private var historyFrames: Channel<ByteArray>? = null
    private val historyMutex = Mutex()

    /** One GATT cache refresh until a command gets through, so a real refusal cannot loop. */
    private var cacheRefreshed = false

    /** Set when a bond was just created in this connection: an immediate drop means rejection. */
    private var bondedThisSession = false

    @Volatile private var bonding = false
    override val isBonding: Boolean get() = bonding

    private val peripheralCallback = object : BluetoothPeripheralCallback() {

        override fun onServicesDiscovered(peripheral: BluetoothPeripheral) {
            if (peripheral.getService(GattConstants.SERVICE_UUID) == null) {
                Log.w(TAG, "no contract v2 service: old firmware or another device")
                _linkIssue.value = LinkIssue.PROTOCOL_MISMATCH
                central.cancelConnection(peripheral)
                return
            }
            peripheral.requestConnectionPriority(ConnectionPriority.HIGH)
            peripheral.requestMtu(REQUESTED_MTU)
            if (peripheral.bondState == BondState.BONDED) {
                startSession(peripheral)
            } else {
                Log.d(TAG, "not bonded yet, creating bond")
                bonding = true
                peripheral.createBond()
            }
        }

        override fun onBondingSucceeded(peripheral: BluetoothPeripheral) {
            Log.d(TAG, "bonding succeeded")
            bonding = false
            bondedThisSession = true
            startSession(peripheral)
        }

        override fun onBondingFailed(peripheral: BluetoothPeripheral) {
            Log.w(TAG, "bonding failed")
            bonding = false
            _linkIssue.value = LinkIssue.PAIRING_REQUIRED
            central.cancelConnection(peripheral)
        }

        override fun onBondLost(peripheral: BluetoothPeripheral) {
            // Device was factory-reset or replaced the bond: pair again inside the window.
            Log.w(TAG, "bond lost")
            _linkIssue.value = LinkIssue.PAIRING_REQUIRED
        }

        override fun onCharacteristicUpdate(
            peripheral: BluetoothPeripheral,
            value: ByteArray,
            characteristic: BluetoothGattCharacteristic,
            status: GattStatus,
        ) {
            if (status != GattStatus.SUCCESS) {
                if (status == GattStatus.INSUFFICIENT_AUTHENTICATION || status == GattStatus.INSUFFICIENT_ENCRYPTION) {
                    _linkIssue.value = LinkIssue.PAIRING_REQUIRED
                }
                Log.w(TAG, "read ${characteristic.uuid} failed: $status")
                return
            }
            when (characteristic.uuid) {
                GattConstants.STATE_UUID -> StateCodec.decode(value)?.let { snap ->
                    _snapshot.value = snap
                    if (_deviceState.value == DeviceState.CONNECTING) {
                        // Encrypted read succeeded: the session is usable.
                        _linkIssue.value = LinkIssue.NONE
                        _deviceState.value = DeviceState.CONNECTED
                        // Setup is done: STATE comes at most twice a second, LOW_POWER is enough.
                        peripheral.requestConnectionPriority(ConnectionPriority.LOW_POWER)
                    }
                }
                GattConstants.PRINTER_UUID -> BleDataParser.parsePrinterStatus(value)?.let { _printerStatus.value = it }
                GattConstants.POWER_UUID -> PowerCodec.decode(value)?.let {
                    Log.d(TAG, "POWER soc=${it.socPercent} in=${it.inWatts} out=${it.outWatts} grid=${it.gridVolts} " +
                        "battery=${it.onBattery} fresh=${it.fresh}")
                    _powerStatus.value = it
                }
                GattConstants.EVT_UUID -> reassembler.push(value)?.let(::onMessage)
                GattConstants.HISTORY_UUID -> historyFrames?.trySend(value)
                GattConstants.DIS_FIRMWARE_REV_UUID -> _firmwareVersion.value = value.toString(Charsets.UTF_8)
                GattConstants.DIS_SOFTWARE_REV_UUID -> {
                    val rev = value.toString(Charsets.UTF_8)
                    if (!rev.contains("proto=${GattConstants.PROTOCOL_VERSION}")) {
                        Log.w(TAG, "unsupported protocol: $rev")
                        _linkIssue.value = LinkIssue.PROTOCOL_MISMATCH
                        central.cancelConnection(peripheral)
                    }
                }
            }
        }

        override fun onCharacteristicWrite(
            peripheral: BluetoothPeripheral,
            value: ByteArray,
            characteristic: BluetoothGattCharacteristic,
            status: GattStatus,
        ) {
            if (characteristic.uuid != GattConstants.CMD_UUID) return
            if (status == GattStatus.SUCCESS) {
                cacheRefreshed = false
                return
            }
            val seq = runCatching { JSONObject(value.toString(Charsets.UTF_8)).optInt("seq", -1) }.getOrDefault(-1)
            Log.w(TAG, "CMD write failed: $status (seq=$seq)")
            val error = cmdWriteError(status)
            pending.remove(seq)?.complete(error)
            // A bonded phone keeps the attribute table; a firmware update that moved the handles
            // sends CMD to another characteristic. Drop the cache, ConnectionManager reconnects.
            if (error.code == STALE_GATT && !cacheRefreshed) {
                cacheRefreshed = true
                Log.w(TAG, "stale GATT cache: cleared=${peripheral.clearServicesCache()}, reconnecting")
                central.cancelConnection(peripheral)
            }
        }

        override fun onMtuChanged(peripheral: BluetoothPeripheral, mtu: Int, status: GattStatus) {
            Log.d(TAG, "MTU changed: mtu=$mtu status=$status")
        }
    }

    private fun startSession(peripheral: BluetoothPeripheral) {
        // EVT first so that no command answer can be missed (contract v2 §9).
        peripheral.setNotify(GattConstants.SERVICE_UUID, GattConstants.EVT_UUID, true)
        peripheral.setNotify(GattConstants.SERVICE_UUID, GattConstants.STATE_UUID, true)
        peripheral.setNotify(GattConstants.SERVICE_UUID, GattConstants.PRINTER_UUID, true)
        // Firmware before F8 has no POWER characteristic; blessed then just returns false.
        if (peripheral.getCharacteristic(GattConstants.SERVICE_UUID, GattConstants.POWER_UUID) != null) {
            peripheral.setNotify(GattConstants.SERVICE_UUID, GattConstants.POWER_UUID, true)
        }
        peripheral.setNotify(GattConstants.SERVICE_UUID, GattConstants.HISTORY_UUID, true)
        peripheral.readCharacteristic(GattConstants.DIS_SERVICE_UUID, GattConstants.DIS_SOFTWARE_REV_UUID)
        peripheral.readCharacteristic(GattConstants.DIS_SERVICE_UUID, GattConstants.DIS_FIRMWARE_REV_UUID)
        // Encrypted read: triggers pairing if the phone is not bonded and moves us to CONNECTED.
        peripheral.readCharacteristic(GattConstants.SERVICE_UUID, GattConstants.STATE_UUID)
        peripheral.readCharacteristic(GattConstants.SERVICE_UUID, GattConstants.PRINTER_UUID)
        if (peripheral.getCharacteristic(GattConstants.SERVICE_UUID, GattConstants.POWER_UUID) != null) {
            peripheral.readCharacteristic(GattConstants.SERVICE_UUID, GattConstants.POWER_UUID)
        }
    }

    private fun onMessage(text: String) {
        when (val msg = DeviceMessage.parse(text)) {
            is DeviceMessage.Response -> pending.remove(msg.seq)?.complete(
                if (msg.ok) BleResult.Ok(msg.res) else BleResult.Error(msg.err, msg.msg)
            ) ?: Log.d(TAG, "late or unknown response seq=${msg.seq}")
            is DeviceMessage.Event -> _events.tryEmit(BleDataParser.parseEvent(msg))
            null -> Log.w(TAG, "unparsable EVT message: $text")
        }
    }

    private val centralCallback = object : BluetoothCentralManagerCallback() {

        override fun onConnectedPeripheral(peripheral: BluetoothPeripheral) {
            wasManualDisconnect = false
            bondedThisSession = false
            connectingPeripheral = null
            connectedPeripheral = peripheral
            val peripheralName = peripheral.name
            val name = if (!peripheralName.isNullOrEmpty()) {
                prefs.edit().putString(PREF_LAST_NAME, peripheralName).apply()
                peripheralName
            } else {
                prefs.getString(PREF_LAST_NAME, null) ?: GattConstants.DEVICE_NAME
            }
            _deviceName.value = name
            _deviceState.value = DeviceState.CONNECTING
            prefs.edit().putString(PREF_LAST_MAC, peripheral.address).apply()
        }

        override fun onConnectionFailed(peripheral: BluetoothPeripheral, status: HciStatus) {
            // Without this the state stayed CONNECTING until a 15 s timeout elsewhere.
            Log.w(TAG, "connection failed: $status")
            connectingPeripheral = null
            if (_deviceState.value == DeviceState.CONNECTING) _deviceState.value = DeviceState.DISCONNECTED
        }

        override fun onDisconnectedPeripheral(peripheral: BluetoothPeripheral, status: HciStatus) {
            Log.d(TAG, "disconnected: $status")
            bonding = false
            // The device rejects a new pairing outside its pairing window (AUTHENTICATION_FAILURE)
            // or no longer knows our keys (PIN_OR_KEY_MISSING): forget the phone-side bond so the
            // next attempt pairs from scratch. Any other drop (timeout, range, reboot) keeps the
            // bond: removing it there turned every ordinary reconnect into a new pairing.
            if (status == HciStatus.AUTHENTICATION_FAILURE || status == HciStatus.PIN_OR_KEY_MISSING) {
                _linkIssue.value = LinkIssue.PAIRING_REQUIRED
                central.removeBond(peripheral.address)
            }
            connectingPeripheral = null
            connectedPeripheral = null
            if (_deviceState.value != DeviceState.SCANNING) {
                _deviceState.value = DeviceState.DISCONNECTED
            }
            _snapshot.value = null
            _printerStatus.value = null
            _powerStatus.value = null
            failPending("not_connected", "з'єднання розірвано")
            historyFrames?.close()
        }

        override fun onDiscoveredPeripheral(
            peripheral: BluetoothPeripheral,
            scanResult: android.bluetooth.le.ScanResult,
        ) {
            val count = _debugInfo.value.substringAfter("callbacks=").substringBefore(" ").toIntOrNull() ?: 0
            _debugInfo.value = "callbacks=${count + 1} last=${peripheral.address}"
            val advertisedUuids = scanResult.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
            val isFilamentSense = advertisedUuids.contains(GattConstants.SERVICE_UUID)
                    || peripheral.name == GattConstants.DEVICE_NAME
            _scanResults.tryEmit(ScanEvent(peripheral, isFilamentSense))
        }

        override fun onScanFailed(scanFailure: ScanFailure) {
            _deviceState.value = DeviceState.DISCONNECTED
            _scanFailure.value = scanFailure.name
        }
    }

    private val central: BluetoothCentralManager by lazy {
        BluetoothCentralManager(context, centralCallback, Handler(Looper.getMainLooper()))
    }

    private fun failPending(code: String, message: String) {
        val all = pending.keys.toList()
        all.forEach { pending.remove(it)?.complete(BleResult.Error(code, message)) }
    }

    // ── Public API ───────────────────────────────────────────────────────────

    fun startScan() {
        _scanFailure.value = null
        _debugInfo.value = "starting…"
        connectingPeripheral?.let { central.cancelConnection(it) }
        connectingPeripheral = null

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = btManager.adapter?.bluetoothLeScanner
        if (scanner == null) {
            _debugInfo.value = "ERR: scanner=null (BT off?)"
            _deviceState.value = DeviceState.DISCONNECTED
            return
        }
        _debugInfo.value = "scanner=ok isScanning=${central.isScanning} callbacks=0"
        _deviceState.value = DeviceState.SCANNING
        central.scanForPeripherals()
    }

    fun stopScan() {
        central.stopScan()
        if (_deviceState.value == DeviceState.SCANNING) {
            _deviceState.value = DeviceState.DISCONNECTED
        }
    }

    fun connect(peripheral: BluetoothPeripheral) {
        connectingPeripheral = peripheral
        _linkIssue.value = LinkIssue.NONE
        _deviceState.value = DeviceState.CONNECTING
        central.connectPeripheral(peripheral, peripheralCallback)
    }

    override fun connectByAddress(address: String) {
        wasManualDisconnect = false
        connect(central.getPeripheral(address))
    }

    /** Швидке пряме підключення до останнього відомого MAC (без сканування). */
    fun autoConnect() {
        val mac = lastConnectedMac ?: return
        connectingPeripheral?.let { central.cancelConnection(it) }
        connectByAddress(mac)
    }

    /**
     * Скасовує поточну спробу підключення без виставлення [wasManualDisconnect].
     * Використовується для timeout-скасування з HomeViewModel.
     */
    override fun cancelConnection() {
        connectingPeripheral?.let { central.cancelConnection(it) }
        connectedPeripheral?.let { central.cancelConnection(it) }
    }

    override fun disconnect() {
        wasManualDisconnect = true
        connectedPeripheral?.let { central.cancelConnection(it) }
    }

    /**
     * Sends a contract v2 command and waits for its answer in EVT.
     * Never throws: transport problems come back as [BleResult.Error] with codes
     * `not_connected`, `timeout`, `too_long` or `write_failed`.
     */
    override suspend fun command(cmd: String, args: JSONObject, timeoutMs: Long): BleResult {
        val peripheral = connectedPeripheral
        if (peripheral == null || _deviceState.value != DeviceState.CONNECTED) {
            return BleResult.Error("not_connected", "немає підключення")
        }
        val s = seq.updateAndGet { if (it >= 65_535) 1 else it + 1 }
        val bytes = CommandJson.build(s, cmd, args).toByteArray(Charsets.UTF_8)
        if (bytes.size > CommandJson.MAX_BYTES) return BleResult.Error("too_long", "команда завелика")

        val answer = CompletableDeferred<BleResult>()
        pending[s] = answer
        val written = try {
            peripheral.writeCharacteristic(
                GattConstants.SERVICE_UUID,
                GattConstants.CMD_UUID,
                bytes,
                WriteType.WITH_RESPONSE,
            )
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "write rejected", e)
            false
        }
        if (!written) {
            pending.remove(s)
            return BleResult.Error("write_failed", "не вдалося надіслати команду")
        }
        Log.d(TAG, "cmd $cmd seq=$s")
        return withTimeoutOrNull(timeoutMs) { answer.await() } ?: run {
            pending.remove(s)
            BleResult.Error("timeout", "пристрій не відповів")
        }
    }

    /**
     * history_sync (contract v2 §7): streams device records with ts >= [sinceSeconds] into
     * [onBatch] until the end frame. One sync at a time; stops after 15 s without frames.
     */
    override suspend fun syncHistory(
        sinceSeconds: Long,
        limit: Int,
        kind: String?,
        onBatch: suspend (List<HistoryRecordDto>) -> Unit,
    ): BleResult = historyMutex.withLock {
        val frames = Channel<ByteArray>(Channel.UNLIMITED)
        historyFrames = frames
        try {
            val args = JSONObject().put("since", sinceSeconds).put("limit", limit)
            if (kind != null) args.put("kind", kind)
            val start = command("history_sync", args)
            if (start !is BleResult.Ok) return@withLock start
            val expected = start.res.optLong("count")
            var received = 0L
            while (true) {
                val bytes = withTimeoutOrNull(15_000) { frames.receiveCatching().getOrNull() }
                    ?: return@withLock BleResult.Error("timeout", "синхронізацію історії перервано ($received з $expected)")
                when (val frame = HistoryCodec.decode(bytes)) {
                    is HistoryFrame.Data -> {
                        received += frame.records.size
                        onBatch(frame.records)
                    }
                    is HistoryFrame.End -> return@withLock BleResult.Ok(JSONObject().put("count", received))
                    null -> Log.w(TAG, "bad history frame (${bytes.size} bytes)")
                }
            }
            @Suppress("UNREACHABLE_CODE")  // the loop only exits through return
            BleResult.Error("internal", "")
        } finally {
            historyFrames = null
            frames.close()
        }
    }
}
