package com.filament.sense.ui.screen.spools

import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

@Composable
fun SpoolCreateScreen(
    navController: NavController,
    viewModel: SpoolCreateViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.done.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            navController.popBackStack()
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
        onSave = viewModel::save,
        onRegisterOnDeviceChange = viewModel::onRegisterOnDeviceChange,
        onBack = { navController.popBackStack() },
    )
}