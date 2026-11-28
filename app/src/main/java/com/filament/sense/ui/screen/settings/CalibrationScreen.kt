package com.filament.sense.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

@Composable
fun CalibrationScreen(
    navController: NavController,
    viewModel: CalibrationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    DisposableEffect(Unit) { onDispose { viewModel.stopStream() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // Edge-to-edge (targetSdk 36) ignores adjustResize: keep fields above the keyboard.
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Text("Калібрування ваг", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }

            // Live reading: lets the user see the platform settle before each step.
            Card {
                Text("Зараз на вагах", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.grams?.let { "%.1f г".format(it) } ?: "—",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = buildString {
                        append(if (state.stable) "стабільно" else "чекаю стабільності")
                        state.raw?.let { append(" · raw $it") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.stable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.info?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (it.calibrated) "Збережене калібрування: нуль ${it.offset}, %.4f од./г".format(it.unitsPerGram)
                               else "Ваги ще не відкалібровані",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when (state.step) {
                CalibrationStep.ZERO -> Card {
                    StepTitle("Крок 1 з 2 — нуль")
                    Text("Зніми все з платформи (і котушку теж), не торкайся боксу і натисни «Обнулити».")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = viewModel::zero, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.busy) "Обнуляю…" else "Обнулити")
                    }
                    if (state.info?.calibrated == true) {
                        OutlinedButton(onClick = viewModel::skipZero, modifier = Modifier.fillMaxWidth()) {
                            Text("Пропустити — лишити поточний нуль")
                        }
                    }
                }
                CalibrationStep.KNOWN -> Card {
                    StepTitle("Крок 2 з 2 — відома вага")
                    Text("Поклади на платформу предмет із точно відомою вагою (від 500 г, напр. гирю чи повну пляшку води) і введи її.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.knownGrams,
                        onValueChange = viewModel::onKnownChange,
                        label = { Text("Вага еталона, г") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = viewModel::known, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.busy) "Рахую…" else "Розрахувати і зберегти")
                    }
                }
                CalibrationStep.DONE -> Card {
                    StepTitle("Готово")
                    Text(state.result ?: "Калібрування збережено")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Зніми еталон і перевір: порожня платформа має показувати близько 0 г.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { navController.popBackStack() }, modifier = Modifier.fillMaxWidth()) { Text("Закрити") }
                }
            }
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
private fun StepTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(6.dp))
}
