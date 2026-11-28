package com.filament.sense.ui.screen.spools

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.filament.sense.ui.navigation.Screen

@Composable
fun SpoolCreateScreen(
    navController: NavController,
    viewModel: SpoolCreateViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var review by remember { mutableStateOf<SpoolSaveResult?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.done.collect { result ->
            if (result.reviewSpoolId != null) {
                review = result
            } else {
                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                navController.popBackStack()
            }
        }
    }

    SpoolFormScreen(
        title = "Нова котушка",
        saveLabel = "Зберегти котушку",
        state = state,
        onNameChange = viewModel::onNameChange,
        onColorChange = viewModel::onColorChange,
        onNominalWeightChange = viewModel::onNominalWeightChange,
        onCoreWeightChange = viewModel::onCoreWeightChange,
        onPartlyUsedChange = viewModel::onPartlyUsedChange,
        onStartNetChange = viewModel::onStartNetChange,
        onSave = viewModel::save,
        onBack = { navController.popBackStack() },
    )

    if (state.askOnScale) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOnScale,
            title = { Text("Котушка вже стоїть на вагах?") },
            text = {
                Text(
                    "Якщо так — пристрій зважить її зараз і зробить активною. Не торкайся котушки кілька секунд. " +
                        "Якщо ні — котушку буде лише збережено, активувати можна пізніше."
                )
            },
            confirmButton = { TextButton(onClick = { viewModel.answerOnScale(true) }) { Text("Так, зважити") } },
            dismissButton = { TextButton(onClick = { viewModel.answerOnScale(false) }) { Text("Ні, лише зберегти") } },
        )
    }

    review?.let { r ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Схоже на помилку") },
            text = { Text(r.message) },
            confirmButton = {
                TextButton(onClick = {
                    review = null
                    navController.navigate(Screen.SpoolEdit.createRoute(r.reviewSpoolId!!)) {
                        popUpTo(Screen.SpoolCreate.route) { inclusive = true }
                    }
                }) { Text("Виправити") }
            },
            dismissButton = {
                TextButton(onClick = {
                    review = null
                    navController.popBackStack()
                }) { Text("Все вірно") }
            },
        )
    }
}
