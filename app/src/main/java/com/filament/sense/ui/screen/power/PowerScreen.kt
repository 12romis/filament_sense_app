package com.filament.sense.ui.screen.power

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.filament.sense.domain.model.Outage
import com.filament.sense.domain.model.PowerMath
import com.filament.sense.domain.model.PowerStatus
import com.filament.sense.domain.model.PrintVerdict
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Power station screen (F8): charge, flows, print vs battery, history with outage bands. */
@Composable
fun PowerScreen(
    navController: NavController,
    viewModel: PowerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Text("Живлення", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }

            val s = state.status
            if (s == null) {
                Card {
                    Text(
                        when {
                            !state.connected -> "Пристрій не підключено — показую збережену історію."
                            state.station?.enabled == false ->
                                "Опитування станції вимкнене. Увімкніть його в «Налаштуваннях пристрою» → «Зарядна станція»."
                            else -> "Чекаю на перші дані станції від пристрою…"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                NowCard(s)
                FlowCard(s)
                state.printRemainingMinutes?.let { PrintCard(it, s, state.verdict) }
            }

            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Заряд", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    PowerRange.entries.forEach { r ->
                        FilterChip(
                            selected = state.range == r,
                            onClick = { viewModel.setRange(r) },
                            label = { Text(r.label, fontSize = 12.sp) },
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                SocChart(
                    history = state.history,
                    outages = state.outages,
                    fromMs = state.nowMs - state.range.ms,
                    toMs = state.nowMs,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Затінено — відключення світла (станція на батареї)",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutagesCard(state.outages, state.week.count, state.week.totalMs, state.nowMs)

            StationCard(state, onSearch = { viewModel.refreshStation(forget = true) })
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun NowCard(s: PowerStatus) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${s.socPercent} %",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = if (s.onBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.padding(start = 12.dp))
            Column {
                Text(
                    when {
                        s.onBattery -> "Світла немає — від батареї"
                        s.charging -> "Заряджається, ${s.inWatts} Вт"
                        s.gridPresent -> "Від мережі"
                        else -> "Мережі немає"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (s.onBattery) {
                    s.runtimeMinutes?.let {
                        Text(
                            "вистачить ≈ ${PowerMath.formatDuration(it * 60_000L)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { s.socPercent / 100f },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (s.onBattery) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        ChipRow(s)
        if (!s.fresh || s.ageMinutes > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                if (!s.fresh) "Немає свіжих даних від станції (останні — ${s.ageMinutes} хв тому)"
                else "оновлено ${s.ageMinutes} хв тому",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = if (s.fresh) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(s: PowerStatus) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AssistChip(onClick = {}, label = { Text(if (s.gridPresent) "⚡ мережа %.0f В".format(s.gridVolts) else "⚡ мережі немає") })
        AssistChip(onClick = {}, label = { Text(if (s.acOn) "AC увімкнено" else "AC вимкнено") })
        AssistChip(onClick = {}, label = { Text(if (s.dcOn) "DC увімкнено" else "DC вимкнено") })
    }
}

@Composable
private fun FlowCard(s: PowerStatus) {
    Card {
        Text("Потоки", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        FlowDiagram(s)
    }
}

@Composable
private fun PrintCard(printLeftMin: Int, s: PowerStatus, verdict: PrintVerdict) {
    Card {
        Text(
            "🖨️ Друк закінчиться через ${PowerMath.formatDuration(printLeftMin * 60_000L)}",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (s.onBattery) {
            Spacer(Modifier.height(4.dp))
            Text(
                when (verdict) {
                    PrintVerdict.FITS -> "Заряду вистачить ✅"
                    PrintVerdict.MAY_NOT_FIT -> "Заряду може не вистачити ⚠️"
                    PrintVerdict.UNKNOWN -> "Не можу оцінити, чи вистачить заряду"
                },
                color = if (verdict == PrintVerdict.MAY_NOT_FIT) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Charge line over time; outages as shaded bands. Hand-drawn: Vico has no background bands. */
@Composable
private fun SocChart(history: List<PowerStatus>, outages: List<Outage>, fromMs: Long, toMs: Long) {
    val line = MaterialTheme.colorScheme.primary
    val band = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    if (history.size < 2) {
        Text(
            "Недостатньо даних (записи накопичуються кожні 5 хв, поки пристрій опитує станцію)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        return
    }
    Row {
        Column(Modifier.height(140.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf("100", "50", "0").forEach { Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.padding(start = 4.dp))
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val span = (toMs - fromMs).coerceAtLeast(1L).toFloat()
            fun x(t: Long) = ((t - fromMs) / span).coerceIn(0f, 1f) * size.width
            fun y(soc: Int) = size.height * (1f - soc / 100f)
            listOf(0, 50, 100).forEach { level ->
                drawLine(grid, Offset(0f, y(level)), Offset(size.width, y(level)), strokeWidth = 1f)
            }
            outages.forEach { o ->
                val x0 = x(o.startMs)
                val x1 = x(o.endMs ?: toMs)
                if (x1 > x0) drawRect(band, topLeft = Offset(x0, 0f), size = Size(x1 - x0, size.height))
            }
            val path = Path()
            history.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(x(p.timestampMs), y(p.socPercent)) else path.lineTo(x(p.timestampMs), y(p.socPercent))
            }
            drawPath(path, line, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun OutagesCard(outages: List<Outage>, weekCount: Int, weekMs: Long, nowMs: Long) {
    Card {
        Text("Відключення світла", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            if (weekCount == 0) "За 7 днів відключень не було"
            else "За 7 днів: $weekCount, разом ${PowerMath.formatDuration(weekMs)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        outages.take(10).forEach { o ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(fmt.format(Date(o.startMs)), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (o.endMs == null) "триває ${PowerMath.formatDuration(o.durationMs(nowMs))}"
                        else PowerMath.formatDuration(o.durationMs(nowMs)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (o.endMs == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("−${o.socUsed} %", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun StationCard(state: PowerUiState, onSearch: () -> Unit) {
    val st = state.station
    Card {
        Text("Станція", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                st == null -> if (state.connected) "Стан станції невідомий" else "Підключіть пристрій, щоб побачити стан станції"
                !st.enabled -> "Опитування вимкнене"
                !st.found -> "Станцію ще не знайдено поруч із пристроєм"
                else -> st.name
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (st != null && st.polls > 0) {
            Text(
                "Опитувань: ${st.polls}, збоїв: ${st.failures}" +
                    (if (st.lastError.isNotEmpty()) " · остання помилка: ${st.lastError}" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "Поки пристрій опитує станцію (кілька секунд раз на хвилину), застосунок BLUETTI не може до неї підключитися.",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.connected) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth()) { Text("Шукати станцію знову") }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) { content() }
}
