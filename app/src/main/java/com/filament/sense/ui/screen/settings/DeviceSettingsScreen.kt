package com.filament.sense.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.filament.sense.domain.model.ConfigData
import com.filament.sense.ui.navigation.Screen
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSettingsScreen(
    navController: NavController,
    /** null = the list of sections. */
    page: DeviceSettingsPage? = null,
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
                Text(
                    page?.title ?: "Налаштування пристрою",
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

            if (page == null) {
                Section("Розділи") {
                    DeviceSettingsPage.entries.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        PageRow(p.title, p.summary(cfg)) { navController.navigate(Screen.DeviceSettings.pageRoute(p)) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { viewModel.askReset(true) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) { Text("Скинути налаштування пристрою", color = MaterialTheme.colorScheme.error) }
            } else {
                when (page) {
                    DeviceSettingsPage.NETWORK -> {
                    Section("Wi-Fi") {
                        Field("Назва мережі (SSID)", d.wifiSsid) { v -> viewModel.edit { copy(wifiSsid = v) } }
                        Secret("Пароль", d.wifiPass, cfg.wifiHasPassword) { v -> viewModel.edit { copy(wifiPass = v) } }
                    }
                    Section("Час") {
                        // FlowRow: in a Row the last chip got squeezed into one letter per line.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TIMEZONE_PRESETS.forEach { (label, tz) ->
                                FilterChip(
                                    selected = d.timezone == tz,
                                    onClick = { viewModel.edit { copy(timezone = tz) } },
                                    label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                                )
                            }
                        }
                        Field("Часовий пояс (POSIX TZ)", d.timezone) { v -> viewModel.edit { copy(timezone = v) } }
                    }
                    }
                    DeviceSettingsPage.TELEGRAM -> {
                    Section("Telegram") {
                        Toggle("Надсилати звіти й алерти", d.telegramEnabled) { v -> viewModel.edit { copy(telegramEnabled = v) } }
                        Secret("Токен бота", d.telegramToken, cfg.telegramHasToken) { v -> viewModel.edit { copy(telegramToken = v) } }
                        val chatIsBot = d.telegramChat.trim().let { it.startsWith("@") && it.endsWith("bot", ignoreCase = true) }
                        Field(
                            "Chat ID",
                            d.telegramChat,
                            KeyboardType.Text,
                            supporting = if (chatIsBot) {
                                "Це ім'я бота: Telegram не дозволяє боту писати іншому боту. Потрібен ваш числовий ID — напишіть боту /start і подивіться chat.id у getUpdates або в @userinfobot."
                            } else {
                                "Ваш числовий ID (напр. 123456789) або @канал, де бот — адміністратор"
                            },
                            isError = chatIsBot,
                        ) { v -> viewModel.edit { copy(telegramChat = v) } }
                    }
                    }
                    DeviceSettingsPage.PRINTER -> {
                    Section("Принтер Bambu (LAN)") {
                        Toggle("Підключатися до принтера", d.bambuEnabled) { v -> viewModel.edit { copy(bambuEnabled = v) } }
                        Field("IP-адреса", d.bambuHost, KeyboardType.Uri) { v -> viewModel.edit { copy(bambuHost = v) } }
                        Field("Серійний номер", d.bambuSerial) { v -> viewModel.edit { copy(bambuSerial = v) } }
                        Secret("Access code", d.bambuCode, cfg.bambuHasCode) { v -> viewModel.edit { copy(bambuCode = v) } }
                    }
                    Section("Нагрів і філамент") {
                        Field("Стіл перед повторним друком, °C", d.reprintBed, KeyboardType.Number) { v -> viewModel.edit { copy(reprintBed = v) } }
                        Field("Крок ступінчастого нагріву, °C", d.bedStepC, KeyboardType.Number) { v -> viewModel.edit { copy(bedStepC = v) } }
                        Field("Пауза між кроками, с", d.bedStepS, KeyboardType.Number) { v -> viewModel.edit { copy(bedStepS = v) } }
                        Field("Сопло для завантаження філаменту, °C", d.loadTemp, KeyboardType.Number) { v -> viewModel.edit { copy(loadTemp = v) } }
                    }
                    }
                    DeviceSettingsPage.ALERTS -> {
                    Section("Пороги сповіщень") {
                        Field("Попередження, г", d.warn, KeyboardType.Number) { v -> viewModel.edit { copy(warn = v) } }
                        Field("Критично мало, г", d.crit, KeyboardType.Number) { v -> viewModel.edit { copy(crit = v) } }
                        Field("Вологість — попередження, %", d.humWarn, KeyboardType.Number) { v -> viewModel.edit { copy(humWarn = v) } }
                        Field("Вологість — критично, %", d.humCrit, KeyboardType.Number) { v -> viewModel.edit { copy(humCrit = v) } }
                    }
                    }
                    DeviceSettingsPage.STATION -> {
                    Section("Зарядна станція (BLUETTI)") {
                        Toggle("Опитувати станцію AC50P", d.bluettiEnabled) { v -> viewModel.edit { copy(bluettiEnabled = v) } }
                        Field(
                            "Інтервал опитування, с", d.bluettiPoll, KeyboardType.Number,
                            supporting = "Поки йде опитування (~3 с), застосунок BLUETTI не підключиться",
                        ) { v -> viewModel.edit { copy(bluettiPoll = v) } }
                        Field("Ємність станції, Вт·год", d.powerCapacity, KeyboardType.Number) { v -> viewModel.edit { copy(powerCapacity = v) } }
                        Field("Заряд — попередження, %", d.socWarn, KeyboardType.Number) { v -> viewModel.edit { copy(socWarn = v) } }
                        Field("Заряд — критично, %", d.socCrit, KeyboardType.Number) { v -> viewModel.edit { copy(socCrit = v) } }
                        Field(
                            "Відключення світла після, с", d.outageDelay, KeyboardType.Number,
                            supporting = "Скільки мережі немає, перш ніж надіслати алерт",
                        ) { v -> viewModel.edit { copy(outageDelay = v) } }
                        Field(
                            "Пауза друку при заряді, %", d.pausePrintSoc, KeyboardType.Number,
                            supporting = "0 — не ставити друк на паузу автоматично",
                        ) { v -> viewModel.edit { copy(pausePrintSoc = v) } }
                    }
                    }
                }

            Button(
                onClick = viewModel::save,
                enabled = !state.isSaving && d != ConfigDraft.from(cfg),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) { Text(if (state.isSaving) "Зберігаю…" else "Зберегти на пристрої") }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (state.confirmReset) {
        AlertDialog(
            onDismissRequest = { viewModel.askReset(false) },
            title = { Text("Скинути налаштування?") },
            text = {
                Text("Wi-Fi, Telegram, принтер, пороги, нагрів і зарядна станція повернуться до заводських. Котушка й калібрування ваг лишаться.")
            },
            confirmButton = { TextButton(onClick = viewModel::resetConfig) { Text("Скинути") } },
            dismissButton = { TextButton(onClick = { viewModel.askReset(false) }) { Text("Скасувати") } },
        )
    }
}

enum class DeviceSettingsPage(val title: String) {
    NETWORK("Мережа і час"),
    TELEGRAM("Telegram"),
    PRINTER("Принтер і нагрів"),
    ALERTS("Пороги сповіщень"),
    STATION("Зарядна станція");

    fun summary(c: ConfigData): String = when (this) {
        NETWORK -> c.wifiSsid.ifEmpty { "Wi-Fi не налаштовано" }
        TELEGRAM -> if (c.telegramEnabled) "Увімкнено" else "Вимкнено"
        PRINTER -> if (c.bambuEnabled) "Bambu · ${c.mqttHost} · стіл ${c.reprintBedCelsius} °C" else "Підключення вимкнено"
        ALERTS -> "Філамент ${c.warnGrams} / ${c.critGrams} г · вологість ${c.humWarnPct} / ${c.humCritPct} %"
        STATION -> if (c.bluettiEnabled) "Опитування раз на ${c.bluettiPollSeconds} с" else "Вимкнено"
    }
}

@Composable
private fun PageRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp))
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("›", style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.primary)
    }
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
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    supporting: String? = null,
    isError: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    )
}

/**
 * Write-only secret: the device never returns it, only whether it is set. A set secret shows
 * as dots while the field is idle, so it does not look empty; focusing it lets you type a new one.
 */
@Composable
private fun Secret(label: String, value: String, isSet: Boolean, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val showMask = isSet && value.isEmpty() && !focused
    OutlinedTextField(
        value = if (showMask) SECRET_MASK else value,
        onValueChange = { if (!showMask) onChange(it) },
        label = { Text(label) },
        placeholder = { Text(if (isSet) "Введіть новий, щоб змінити" else "Не задано") },
        supportingText = if (isSet && value.isEmpty()) {
            { Text("Задано на пристрої") }
        } else null,
        singleLine = true,
        visualTransformation = if (showMask) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .onFocusChanged { focused = it.isFocused },
    )
}

private const val SECRET_MASK = "••••••••"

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
