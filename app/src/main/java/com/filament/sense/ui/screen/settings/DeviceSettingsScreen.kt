package com.filament.sense.ui.screen.settings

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

/** Contract v2 §8 settings, previously only reachable with `cfg set` from the console. */
@Composable
fun DeviceSettingsScreen(
    navController: NavController,
    viewModel: DeviceSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val d = state.draft
    val cfg = state.config

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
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
                Text(
                    "Налаштування пристрою",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (cfg == null) {
                Text(
                    "Читаю налаштування з пристрою…",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            Section("Wi-Fi") {
                Field("Назва мережі (SSID)", d.wifiSsid) { v -> viewModel.edit { copy(wifiSsid = v) } }
                Secret("Пароль", d.wifiPass, cfg.wifiHasPassword) { v -> viewModel.edit { copy(wifiPass = v) } }
            }

            Section("Час") {
                Row(modifier = Modifier.fillMaxWidth()) {
                    TIMEZONE_PRESETS.forEach { (label, tz) ->
                        FilterChip(
                            selected = d.timezone == tz,
                            onClick = { viewModel.edit { copy(timezone = tz) } },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Field("Часовий пояс (POSIX TZ)", d.timezone) { v -> viewModel.edit { copy(timezone = v) } }
            }

            Section("Telegram") {
                Toggle("Надсилати звіти й алерти", d.telegramEnabled) { v -> viewModel.edit { copy(telegramEnabled = v) } }
                Secret("Токен бота", d.telegramToken, cfg.telegramHasToken) { v -> viewModel.edit { copy(telegramToken = v) } }
                Field("Chat ID", d.telegramChat, KeyboardType.Number) { v -> viewModel.edit { copy(telegramChat = v) } }
            }

            Section("Принтер Bambu (LAN)") {
                Toggle("Підключатися до принтера", d.bambuEnabled) { v -> viewModel.edit { copy(bambuEnabled = v) } }
                Field("IP-адреса", d.bambuHost, KeyboardType.Uri) { v -> viewModel.edit { copy(bambuHost = v) } }
                Field("Серійний номер", d.bambuSerial) { v -> viewModel.edit { copy(bambuSerial = v) } }
                Secret("Access code", d.bambuCode, cfg.bambuHasCode) { v -> viewModel.edit { copy(bambuCode = v) } }
            }

            Section("Пороги сповіщень") {
                Field("Попередження, г", d.warn, KeyboardType.Number) { v -> viewModel.edit { copy(warn = v) } }
                Field("Критично мало, г", d.crit, KeyboardType.Number) { v -> viewModel.edit { copy(crit = v) } }
                Field("Вологість — попередження, %", d.humWarn, KeyboardType.Number) { v -> viewModel.edit { copy(humWarn = v) } }
                Field("Вологість — критично, %", d.humCrit, KeyboardType.Number) { v -> viewModel.edit { copy(humCrit = v) } }
            }

            Section("Нагрів і філамент") {
                Field("Стіл перед повторним друком, °C", d.reprintBed, KeyboardType.Number) { v -> viewModel.edit { copy(reprintBed = v) } }
                Field("Крок ступінчастого нагріву, °C", d.bedStepC, KeyboardType.Number) { v -> viewModel.edit { copy(bedStepC = v) } }
                Field("Пауза між кроками, с", d.bedStepS, KeyboardType.Number) { v -> viewModel.edit { copy(bedStepS = v) } }
                Field("Сопло для завантаження філаменту, °C", d.loadTemp, KeyboardType.Number) { v -> viewModel.edit { copy(loadTemp = v) } }
            }

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) { Text(if (state.isSaving) "Зберігаю…" else "Зберегти на пристрої") }

            Spacer(Modifier.height(16.dp))

            Section("Про пристрій") {
                val info = state.info
                val snap = state.snapshot
                InfoRow("Прошивка", info?.firmware ?: "—")
                InfoRow("ESP-IDF", info?.idf ?: "—")
                InfoRow("Працює", snap?.uptimeSeconds?.let(::formatUptime) ?: "—")
                InfoRow("Wi-Fi", if (snap?.wifiUp == true) "підключено, ${info?.wifiRssi ?: 0} dBm" else "не підключено")
                InfoRow("Принтер", if (snap?.printerLink == true) "на зв'язку" else "не на зв'язку")
                InfoRow("Час", if (snap?.timeSynced == true) "синхронізовано" else "не синхронізовано")
                InfoRow("Мінімум вільної пам'яті", info?.heapMin?.let { "${it / 1024} КБ" } ?: "—")
                InfoRow("Причина старту", info?.resetReason ?: "—")
            }

            OutlinedButton(
                onClick = { viewModel.askReset(true) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) { Text("Скинути налаштування пристрою", color = MaterialTheme.colorScheme.error) }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (state.confirmReset) {
        AlertDialog(
            onDismissRequest = { viewModel.askReset(false) },
            title = { Text("Скинути налаштування?") },
            text = {
                Text("Wi-Fi, Telegram, принтер, пороги й нагрів повернуться до заводських. Котушка й калібрування ваг лишаться.")
            },
            confirmButton = { TextButton(onClick = viewModel::resetConfig) { Text("Скинути") } },
            dismissButton = { TextButton(onClick = { viewModel.askReset(false) }) { Text("Скасувати") } },
        )
    }
}

private fun formatUptime(seconds: Long): String {
    val d = seconds / 86_400
    val h = (seconds % 86_400) / 3600
    val m = (seconds % 3600) / 60
    return if (d > 0) "$d д $h год" else "$h год $m хв"
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
        )
        content()
    }
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    )
}

/** Write-only secret: the device never returns it, only whether it is set. */
@Composable
private fun Secret(label: String, value: String, isSet: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(if (isSet) "Задано — введи новий, щоб змінити" else "Не задано") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    )
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
