package com.filament.sense.ui.screen.printer

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.filament.sense.ui.navigation.navigateToTab
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.filament.sense.R
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.domain.model.PrinterStatus
import com.filament.sense.ui.components.BottomNav
import com.filament.sense.ui.navigation.Screen
import com.filament.sense.ui.theme.StatusConnected
import com.filament.sense.ui.util.formatWeight
import kotlin.math.roundToInt

private fun formatSyncTime(timeMs: Long?): String {
    if (timeMs == null) return "Немає даних"
    val diffSec = (System.currentTimeMillis() - timeMs) / 1000
    return when {
        diffSec < 10   -> "Щойно"
        diffSec < 60   -> "${diffSec} сек тому"
        diffSec < 3600 -> "${diffSec / 60} хв тому"
        else           -> "${diffSec / 3600} год тому"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrinterScreen(
    navController: NavController,
    viewModel: PrinterViewModel = hiltViewModel(),
) {
    val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
    val status by viewModel.printerStatus.collectAsStateWithLifecycle()
    val lastSyncTime by viewModel.lastSyncTime.collectAsStateWithLifecycle()
    val filesList by viewModel.filesList.collectAsStateWithLifecycle()
    val activeSpool by viewModel.activeSpool.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val isConnected = deviceState == DeviceState.CONNECTED
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    var showHeatSheet by remember { mutableStateOf(false) }
    var showNozzleHeatSheet by remember { mutableStateOf(false) }
    var showReprintSheet by remember { mutableStateOf(false) }
    // null = приховано, true = запит на завантаження, false = запит на вивантаження
    var filamentSheetAction by remember { mutableStateOf<Boolean?>(null) }

    // Request fresh data whenever connection is established
    LaunchedEffect(isConnected) {
        if (isConnected) viewModel.refresh()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            BottomNav(
                currentRoute = "printer",
                onItemClick = { route ->
                    if (route != "printer") navController.navigateToTab(route)
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            // ── Header ──────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "Принтер",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // ── Disconnection warning ────────────────────────────────────────
            if (!isConnected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .background(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚠️",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Пристрій FilamentSense не підключений. З'єднайтесь для керування принтером.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            // ── Print error banner ───────────────────────────────────────────
            val printError = if (isConnected) status?.printError else null
            if (printError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .background(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🚨", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Помилка принтера",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "Код: 0x%08X".format(printError),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // ── Printer identity card ────────────────────────────────────────
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.p1s_printer),
                        contentDescription = "Bambu P1S",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(160.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Bambu P1S",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (isConnected && status != null) {
                            GcodeStateBadge(status!!.gcodeState)
                        }
                        Spacer(Modifier.height(4.dp))
                        DeviceConnectionRow(deviceState = deviceState)
                        // LastSyncRow(lastSyncMs = lastSyncTime)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Print status card ────────────────────────────────────────────
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Файл",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(
                            onClick = { showReprintSheet = true },
                            enabled = isConnected,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Повторити друк",
                                tint = if (isConnected) MaterialTheme.colorScheme.secondary
                                       else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val fileName = if (isConnected) status?.fileName?.ifEmpty { "—" } ?: "—" else "—"
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(Modifier.height(14.dp))

                    // Progress bar
                    val progress = if (isConnected && status != null) status!!.progress / 100f else 0f
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp),
                            // color = StatusConnected,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        val pctText = if (isConnected && status != null) "${status!!.progress}%" else "—"
                        Text(
                            text = pctText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(48.dp),
                            textAlign = TextAlign.End,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Layers and time
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Layers
                        Column {
                            Text(
                                text = "Шари",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val layerText = if (isConnected && status != null)
                                "${status!!.layerNum} / ${status!!.totalLayers}" else "—"
                            Text(
                                text = layerText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        // Remaining time
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Залишилось",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val timeText = if (isConnected && status != null)
                                formatRemainingTime(status!!.remainingMinutes) else "—"
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Temperature card ─────────────────────────────────────────────
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TempRow(
                        label = "Сопло",
                        current = if (isConnected) status?.nozzleTemp else null,
                        target = if (isConnected) status?.nozzleTarget else null,
                        onAdjust = { showNozzleHeatSheet = true },
                        adjustEnabled = isConnected,
                    )
                    TempRow(
                        label = "Стіл",
                        current = if (isConnected) status?.bedTemp else null,
                        target = if (isConnected) status?.bedTarget else null,
                        onAdjust = { showHeatSheet = true },
                        adjustEnabled = isConnected,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // ── Filament card ─────────────────────────────────────────────────
            val filamentInExtruder = if (isConnected) status?.filamentInExtruder else null
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    // Рядок 1 — заголовок блоку (як "Файл")
                    Text(
                        text = "Філамент",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(4.dp))

                    // Рядок 2 — колір + назва активної котушки, тап веде на її екран
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = activeSpool != null) {
                                activeSpool?.let {
                                    navController.navigate(Screen.SpoolDetail.createRoute(it.id))
                                }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    .background(
                                        activeSpool?.let { Color(it.colorArgb) }
                                            ?: MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                            )
                            Spacer(Modifier.width(8.dp))
                            val spoolName = activeSpool?.let { it.name.ifEmpty { "Котушка #${it.id}" } }
                                ?: "Немає активної котушки"
                            Text(
                                text = spoolName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val pctText = activeSpool?.let { "${(it.remainingPercent * 100).toInt()}%" } ?: "—"
                            Text(
                                text = pctText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val weightText = activeSpool?.let { "${it.remainingGrams.roundToInt().formatWeight()} г" } ?: "—"
                            Text(
                                text = weightText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Рядок 3 — статус датчика + завжди обидві дії (датчик лише фіксує
                    // притиснутий впритул пруток, а не факт проходження через екструдер,
                    // тож не можна ховати одну з дій залежно від його показань)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = filamentStateLabel(filamentInExtruder),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { filamentSheetAction = false },
                                enabled = isConnected,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardDoubleArrowUp,
                                    contentDescription = "Завантажити філамент",
                                    tint = if (isConnected) MaterialTheme.colorScheme.onSurfaceVariant
                                           else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { filamentSheetAction = true },
                                enabled = isConnected,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardDoubleArrowDown,
                                    contentDescription = "Вивантажити філамент",
                                    tint = if (isConnected) MaterialTheme.colorScheme.onSurfaceVariant
                                           else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    // ── Heat bed bottom sheet ────────────────────────────────────────────────
    if (showHeatSheet) {
        HeatBedBottomSheet(
            isPrinting = status?.gcodeState?.uppercase() == "RUNNING",
            currentBedTemp = status?.bedTemp?.roundToInt(),
            onConfirm = { target ->
                viewModel.heatBed(target)
                showHeatSheet = false
            },
            onDismiss = { showHeatSheet = false },
        )
    }

    // ── Heat nozzle bottom sheet ─────────────────────────────────────────────
    if (showNozzleHeatSheet) {
        HeatNozzleBottomSheet(
            isPrinting = status?.gcodeState?.uppercase() == "RUNNING",
            currentNozzleTemp = status?.nozzleTemp?.roundToInt(),
            onConfirm = { target ->
                viewModel.heatNozzle(target)
                showNozzleHeatSheet = false
            },
            onDismiss = { showNozzleHeatSheet = false },
        )
    }

    // ── Reprint confirmation bottom sheet ────────────────────────────────────
    if (showReprintSheet) {
        ReprintBottomSheet(
            fileName = status?.fileName ?: "",
            isPrinting = status?.gcodeState?.uppercase() == "RUNNING",
            filesList = filesList,
            defaultBedCelsius = config?.reprintBedCelsius ?: 55,
            onOpen = { viewModel.requestFilesList() },
            onConfirm = { fileOverride, bed ->
                viewModel.reprint(fileOverride, bed)
                showReprintSheet = false
            },
            onDismiss = { showReprintSheet = false },
        )
    }

    // ── Load/unload filament confirmation sheet ──────────────────────────────
    filamentSheetAction?.let { isLoadAction ->
        FilamentActionBottomSheet(
            isLoad = isLoadAction,
            isPrinting = status?.gcodeState?.uppercase() == "RUNNING",
            defaultTempCelsius = config?.loadTempCelsius ?: 220,
            onConfirm = { temp ->
                if (isLoadAction) viewModel.loadFilament(temp) else viewModel.unloadFilament()
                filamentSheetAction = null
            },
            onDismiss = { filamentSheetAction = null },
        )
    }
}

// ── Sub-composables ──────────────────────────────────────────────────────────

@Composable
private fun GcodeStateBadge(gcodeState: String) {
    val (label, color) = when (gcodeState.uppercase()) {
        "RUNNING" -> "Друкується" to MaterialTheme.colorScheme.primary
        "FINISH", "FINISHED" -> "Завершено" to StatusConnected
        "PAUSE", "PAUSED" -> "Пауза" to MaterialTheme.colorScheme.secondary
        "FAILED", "ERROR", "STOPPED" -> "Помилка" to MaterialTheme.colorScheme.error
        "IDLE" -> "Очікує" to MaterialTheme.colorScheme.onSurfaceVariant
        else -> return
    }
    Box(
        modifier = Modifier
            .background(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun filamentStateLabel(state: Boolean?) = when (state) {
    true -> "Завантажено в екструдер"
    false -> "Не завантажено в екструдер"
    null -> "Не відомо чи завантажено"
}

@Composable
private fun DeviceConnectionRow(deviceState: DeviceState) {
    val (stateLabel, dotColor) = when (deviceState) {
        DeviceState.CONNECTED    -> "Підключено"    to StatusConnected
        DeviceState.CONNECTING   -> "Підключення…"  to MaterialTheme.colorScheme.secondary
        DeviceState.SCANNING     -> "Пошук…"        to MaterialTheme.colorScheme.secondary
        DeviceState.DISCONNECTED -> "Не підключено" to MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = dotColor, shape = CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = "FilamentSense",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.bodySmall,
                color = dotColor,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun LastSyncRow(lastSyncMs: Long?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "⏱",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = "Синхронізація",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatSyncTime(lastSyncMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TempRow(
    label: String,
    current: Float?,
    target: Int?,
    onAdjust: (() -> Unit)? = null,
    adjustEnabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        val currentStr = current?.let { "%.1f°C".format(it) } ?: "—"
        val targetStr = target?.let { "${it}°C" } ?: "—"
        Text(
            text = currentStr,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "→ $targetStr",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onAdjust != null) {
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onAdjust,
                    enabled = adjustEnabled,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Змінити цільову температуру",
                        tint = if (adjustEnabled) MaterialTheme.colorScheme.onSurfaceVariant
                               else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeatBedBottomSheet(
    isPrinting: Boolean,
    currentBedTemp: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderValue by remember { mutableFloatStateOf(55f) }
    val target = sliderValue.roundToInt()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Температура столу",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            val stepHint = if (currentBedTemp != null)
                "Нагрів від поточних ${currentBedTemp}°C по 9°C кожні 15 сек"
            else
                "Нагрів від поточної температури по 9°C кожні 15 сек"
            Text(
                text = stepHint,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            // Warning when printer is actively printing
            if (isPrinting) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ℹ️", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Принтер зараз друкує. Зміна температури може вплинути на поточний друк.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "$target°C",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 0f..110f,
                steps = 0,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("0°C", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("110°C", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onConfirm(target) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Нагріти до $target°C")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Скасувати")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeatNozzleBottomSheet(
    isPrinting: Boolean,
    currentNozzleTemp: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderValue by remember { mutableFloatStateOf(220f) }
    val target = sliderValue.roundToInt()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Температура сопла",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            val stepHint = if (currentNozzleTemp != null)
                "Сопло нагріється безпосередньо від поточних ${currentNozzleTemp}°C до вказаної температури"
            else
                "Сопло нагріється безпосередньо до вказаної температури"
            Text(
                text = stepHint,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            // Warning when printer is actively printing
            if (isPrinting) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ℹ️", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Принтер зараз друкує. Зміна температури сопла може вплинути на поточний друк.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "$target°C",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 0f..300f,
                steps = 0,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("0°C", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("300°C", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onConfirm(target) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Нагріти до $target°C")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Скасувати")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReprintBottomSheet(
    fileName: String,
    isPrinting: Boolean,
    filesList: List<String>,
    defaultBedCelsius: Int,
    onOpen: () -> Unit,
    onConfirm: (file: String, bedCelsius: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fileOverride by remember { mutableStateOf("") }
    var bedText by remember(defaultBedCelsius) { mutableStateOf(defaultBedCelsius.toString()) }
    val bed = bedText.toIntOrNull()
    val bedValid = bed != null && bed in 0..110
    var dropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onOpen() }
    LaunchedEffect(filesList) {
        if (fileOverride.isEmpty() && filesList.isNotEmpty()) {
            fileOverride = filesList.first()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isPrinting) {
                // ── Blocked state: printer is currently printing ──────────────
                Text(
                    text = "Повторний друк недоступний",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("🚫", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Принтер зараз друкує",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Зупиніть або дочекайтесь завершення поточного друку, після чого повторний друк буде доступний.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Зрозуміло")
                }
            } else {
                // ── Normal confirmation state ─────────────────────────────────
                Text(
                    text = "Повторити друк",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                if (fileName.isNotEmpty()) {
                    Text(
                        text = "Файл:",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = "Перед друком стіл поступово прогріється до вказаної температури.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                TemperatureField(
                    value = bedText,
                    onValueChange = { bedText = it },
                    label = "Температура столу, °C",
                    isError = !bedValid,
                    supporting = "0…110 °C; за замовчуванням — з налаштувань пристрою",
                )
                Spacer(Modifier.height(16.dp))
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded && filesList.isNotEmpty(),
                    onExpandedChange = { if (filesList.isNotEmpty()) dropdownExpanded = it },
                ) {
                    OutlinedTextField(
                        value = fileOverride,
                        onValueChange = { fileOverride = it; dropdownExpanded = false },
                        label = { Text("Файл для друку") },
                        placeholder = { Text("myfile_plate_2.gcode") },
                        maxLines = 2,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        trailingIcon = {
                            if (filesList.isNotEmpty())
                                ExposedDropdownMenuDefaults.TrailingIcon(dropdownExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                    )
                    if (filesList.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false },
                        ) {
                            filesList.forEach { file ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = file,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    },
                                    onClick = {
                                        fileOverride = file
                                        dropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onConfirm(fileOverride.trim(), bed) },
                    enabled = bedValid,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Підтвердити")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Скасувати")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilamentActionBottomSheet(
    isLoad: Boolean,
    isPrinting: Boolean,
    defaultTempCelsius: Int,
    onConfirm: (tempCelsius: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tempText by remember(defaultTempCelsius) { mutableStateOf(defaultTempCelsius.toString()) }
    val temp = tempText.toIntOrNull()
    val tempValid = !isLoad || (temp != null && temp in 150..300)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isPrinting) {
                // ── Blocked state: printer is currently printing ──────────────
                Text(
                    text = "Дія недоступна",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("🚫", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Принтер зараз друкує",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Зупиніть або дочекайтесь завершення поточного друку, після чого завантаження/вивантаження філаменту буде доступне.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Зрозуміло")
                }
            } else {
                // ── Normal confirmation state ─────────────────────────────────
                Text(
                    text = if (isLoad) "Завантажити філамент" else "Вивантажити філамент",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isLoad)
                        "Екструдер нагріється до вказаної температури і почне заряджання прутка. Переконайтесь, що філамент заведений у трубку подачі."
                    else
                        "Екструдер нагріється і вивантажить поточний пруток філаменту. Будьте готові вийняти пруток біля подавача.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (isLoad) {
                    Spacer(Modifier.height(12.dp))
                    TemperatureField(
                        value = tempText,
                        onValueChange = { tempText = it },
                        label = "Температура сопла, °C",
                        isError = !tempValid,
                        supporting = "150…300 °C",
                    )
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { onConfirm(if (isLoad) temp else null) },
                    enabled = tempValid,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Підтвердити")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Скасувати")
                }
            }
        }
    }
}

// ── Helpers ──────────────────────────────────────────────────────────────────

private fun formatRemainingTime(minutes: Int): String {
    if (minutes <= 0) return "0 хв"
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h} год ${m} хв"
        h > 0 -> "${h} год"
        else -> "${m} хв"
    }
}

@Composable
private fun TemperatureField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    supporting: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter(Char::isDigit).take(3)) },
        label = { Text(label) },
        isError = isError,
        supportingText = { Text(supporting) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
