package com.filament.sense.ui.screen.environment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.filament.sense.domain.model.EnvMath
import com.filament.sense.ui.components.EnvHistoryChart

/** Storage conditions in the box — independent of any spool (contract v2 STATE). */
@Composable
fun EnvironmentScreen(
    navController: NavController,
    viewModel: EnvironmentViewModel = hiltViewModel(),
) {
    val env by viewModel.env.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val sync by viewModel.syncState.collectAsStateWithLifecycle()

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
                Text("Умови в боксі", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }

            val e = env
            if (e == null) {
                Text(
                    "Немає даних BME280 — підключись до пристрою або перевір датчик.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Card {
                    Big("🌡️", "%.1f °C".format(e.temperature), "температура")
                    Big("💧", "%.0f %%".format(e.humidity), EnvMath.dryness(e.humidity).label)
                    Big("🧭", "%.0f гПа".format(e.pressure), "атмосферний тиск")
                }
                Card {
                    Row(Modifier.fillMaxWidth()) {
                        Text("Абсолютна вологість", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("%.1f г/м³".format(EnvMath.absoluteHumidity(e.temperature, e.humidity)))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text("Точка роси", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("%.1f °C".format(EnvMath.dewPoint(e.temperature, e.humidity)))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Абсолютна вологість не залежить від температури: якщо вона росте день у день — силікагель насичується.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            EnvHistoryChart(
                measurements = history,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Text(
                historySyncText(sync),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(24.dp))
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

@Composable
private fun Big(icon: String, value: String, caption: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.padding(start = 12.dp))
        Column {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Short line about the device history sync, shared by Home and Environment. */
fun historySyncText(state: com.filament.sense.domain.repository.HistorySyncState): String = when (state) {
    com.filament.sense.domain.repository.HistorySyncState.Idle -> "Історія з пристрою синхронізується при підключенні"
    is com.filament.sense.domain.repository.HistorySyncState.Syncing -> "Синхронізую історію… ${state.received} записів"
    is com.filament.sense.domain.repository.HistorySyncState.Done ->
        if (state.newRecords > 0) "Історію оновлено: +${state.newRecords} записів" else "Історія актуальна"
    is com.filament.sense.domain.repository.HistorySyncState.Failed -> "Історію не синхронізовано: ${state.message}"
}
