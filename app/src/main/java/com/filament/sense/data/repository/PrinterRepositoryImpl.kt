package com.filament.sense.data.repository

import com.filament.sense.data.ble.BleDataParser
import com.filament.sense.data.ble.DeviceLink
import com.filament.sense.data.ble.BleResult
import com.filament.sense.domain.model.CommandOutcome
import com.filament.sense.domain.model.PrinterStatus
import com.filament.sense.domain.repository.PrinterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrinterRepositoryImpl @Inject constructor(
    private val bleManager: DeviceLink,
) : PrinterRepository {

    override val status: StateFlow<PrinterStatus?> = bleManager.printerStatus

    private val _files = MutableStateFlow<List<String>>(emptyList())
    override val files: StateFlow<List<String>> = _files.asStateFlow()

    override suspend fun refresh(): CommandOutcome =
        bleManager.command("get_printer_status").toOutcome("Стан принтера оновлено")

    override suspend fun loadFiles(): CommandOutcome {
        val r = bleManager.command("list_files")
        if (r is BleResult.Ok) _files.value = BleDataParser.parseFilesList(r.res)
        return r.toOutcome("Список файлів оновлено")
    }

    override suspend fun heatBed(targetCelsius: Int): CommandOutcome {
        val r = bleManager.command("heat_bed", JSONObject().put("target", targetCelsius))
        val steps = (r as? BleResult.Ok)?.res?.optInt("steps") ?: 0
        return r.toOutcome("Стіл гріється до $targetCelsius °C ($steps кроків)")
    }

    override suspend fun heatNozzle(targetCelsius: Int): CommandOutcome =
        bleManager.command("heat_nozzle", JSONObject().put("target", targetCelsius))
            .toOutcome("Сопло гріється до $targetCelsius °C")

    override suspend fun cancel(): CommandOutcome =
        bleManager.command("printer_cancel").toOutcome("Операцію скасовано")

    override suspend fun reprint(file: String?, bedCelsius: Int?): CommandOutcome {
        val args = JSONObject()
        file?.trim()?.takeIf { it.isNotEmpty() }?.let { args.put("file", it) }
        bedCelsius?.let { args.put("bed", it) }
        val r = bleManager.command("reprint", args)
        val bed = (r as? BleResult.Ok)?.res?.optInt("bed") ?: bedCelsius
        return r.toOutcome("Стіл гріється до $bed °C, потім почнеться друк")
    }

    override suspend fun loadFilament(targetCelsius: Int?): CommandOutcome {
        val args = JSONObject()
        targetCelsius?.let { args.put("target_temp", it) }
        return bleManager.command("load_filament", args).toOutcome("Завантаження філаменту розпочато")
    }

    override suspend fun unloadFilament(): CommandOutcome =
        bleManager.command("unload_filament").toOutcome("Вивантаження філаменту розпочато")
}
