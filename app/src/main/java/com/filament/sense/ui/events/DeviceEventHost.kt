package com.filament.sense.ui.events

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.filament.sense.ui.navigation.Screen

/** Overlay above all screens: event snackbars and the dialogs that need a decision. */
@Composable
fun DeviceEventHost(
    navController: NavController,
    viewModel: DeviceEventsViewModel = hiltViewModel(),
) {
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SnackbarHost(
            hostState = snackbarHostState,
            // Above the bottom navigation bar.
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
        )
    }

    when (val d = dialog) {
        is DeviceDialog.SuspectNewSpool -> AlertDialog(
            onDismissRequest = viewModel::dismissDialog,
            title = { Text("На вагах інша котушка?") },
            text = {
                Text(
                    "Вага різко змінилась (${d.grossGrams} г). Якщо це нова котушка — зареєструй її, " +
                        "щоб пристрій рахував витрату від неї. Якщо повернеш попередню — облік продовжиться сам."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissDialog()
                    navController.navigate(Screen.SpoolCreate.route)
                }) { Text("Нова котушка") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissDialog) { Text("Пізніше") } },
        )
        is DeviceDialog.SpoolFinished -> AlertDialog(
            onDismissRequest = viewModel::dismissDialog,
            title = { Text("Котушка закінчилась") },
            text = {
                Text("«${d.name}»: датчик філаменту принтера більше не бачить прутка. Архівувати котушку? Історія лишиться.")
            },
            confirmButton = { TextButton(onClick = { viewModel.archive(d.spoolId) }) { Text("Архівувати") } },
            dismissButton = { TextButton(onClick = viewModel::dismissDialog) { Text("Пізніше") } },
        )
        null -> Unit
    }
}
