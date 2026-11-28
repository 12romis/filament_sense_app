package com.filament.sense.ui.screen.spools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette for the spool color picker — popular filament colors
private val presetColors = listOf(
    // Нейтральні
    Color.White,
    Color(0xFFBDBDBD), // silver
    Color(0xFF616161), // gray
    Color(0xFF212121), // charcoal
    Color.Black,
    Color(0xFF795548), // brown
    Color(0xFFD7CCC8), // beige / wood
    // Теплі
    Color(0xFFFF1744), // red
    Color(0xFFFF6D00), // deep orange
    Color(0xFFFF9100), // orange
    Color(0xFFFFD740), // amber
    Color(0xFFFFFF00), // yellow
    // Зелені / бірюзові
    Color(0xFF00E676), // green
    Color(0xFFCCFF90), // light green (glow)
    Color(0xFF1DE9B6), // mint / teal
    Color(0xFF00B0FF), // sky blue
    // Сині / фіолетові
    Color(0xFF2979FF), // blue
    Color(0xFF651FFF), // deep purple
    Color(0xFFD500F9), // violet
    // Рожеві / малинові
    Color(0xFFFF4081), // hot pink
    Color(0xFFFF80AB), // pink
    Color(0xFFF48FB1), // baby pink
    Color(0xFFE040FB), // orchid / lilac
    Color(0xFFEA80FC), // lavender
)

// Preset nominal weights
private val presetWeights = listOf(250, 500, 750, 1000, 2000, 3000)

@Composable
fun SpoolFormScreen(
    title: String,
    saveLabel: String,
    state: SpoolFormUiState,
    onNameChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onNominalWeightChange: (Int) -> Unit,
    onCoreWeightChange: (Int?) -> Unit,
    onPartlyUsedChange: (Boolean) -> Unit,
    onStartNetChange: (Int?) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onDelete: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState? = null,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Section label
            Text(
                text = "Інформація про котушку",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Name field
            OutlinedTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = { Text("Назва") },
                placeholder = { Text("Наприклад: PETG Tiraplast 1kg") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                singleLine = true,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Color picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
            ) {
                Text(
                    text = "Колір",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                presetColors.chunked(8).forEach { rowColors ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowColors.forEach { color ->
                            val isSelected = state.colorArgb == color.toArgb()
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier
                                    )
                                    .background(color)
                                    .clickable { onColorChange(color.toArgb()) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Nominal weight field
            OutlinedTextField(
                value = if (state.nominalWeightGrams > 0) state.nominalWeightGrams.toString() else "",
                onValueChange = { v -> v.toIntOrNull()?.let(onNominalWeightChange) },
                label = { Text("Номінальна вага (г)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                ),
                singleLine = true,
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Quick weight presets
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row {
                    Text(
                        text = "Швидкий вибір: ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(modifier = Modifier.padding(top = 20.dp)) {
                    presetWeights.forEach { weight ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (state.nominalWeightGrams == weight) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onNominalWeightChange(weight) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "${weight}г",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.nominalWeightGrams == weight) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Partly used spool: the estimate replaces the label as the starting net weight.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = state.isPartlyUsed, onCheckedChange = onPartlyUsedChange)
                Text(
                    text = "Котушка вже почата",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (state.isPartlyUsed) {
                OutlinedTextField(
                    value = state.startNetGrams?.toString() ?: "",
                    onValueChange = { v -> onStartNetChange(v.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }) },
                    label = { Text("Приблизний залишок філаменту (г)") },
                    isError = state.startNetGrams == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    singleLine = true,
                )
                Text(
                    text = "Від цієї оцінки пристрій рахуватиме витрату. Номінал лишається для відображення.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                // Empty spool (core) weight — optional (ADR 0005)
                OutlinedTextField(
                    value = state.coreWeightGrams?.toString() ?: "",
                    onValueChange = { v -> onCoreWeightChange(v.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }) },
                    label = { Text("Вага порожньої котушки (г)") },
                    placeholder = { Text("Невідома") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    singleLine = true,
                )
                Text(
                    text = "Необов'язково. Якщо вага відома (етикетка, рефіл) — залишок рахується точніше; " +
                        "інакше — від номіналу.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Початкову вагу пристрій бере сам — свіжим стабільним виміром у момент реєстрації. " +
                    "Номінал і назва активної котушки оновлюються і на пристрої.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onSave,
                enabled = !state.isSaving && (!state.isPartlyUsed || state.startNetGrams != null),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = if (state.isSaving) "Зважую…" else saveLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                )
            }

            if (onDelete != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                ) {
                    Text(
                        text = "Видалити котушку",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}