package dev.horizon.android.feature.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.horizon.android.HorizonApplication
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.StorageAccess
import dev.horizon.android.data.appVersionName
import dev.horizon.android.data.deviceInfo
import dev.horizon.android.game.GameLauncher

/** Play: the launcher's landing screen, the account chip and the button that starts the game. */
@Composable
fun PlayScreen(onInstall: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as HorizonApplication).container }
    val settings = container.settings
    var saved by remember { mutableStateOf(settings.read()) }
    var editingName by remember { mutableStateOf(false) }
    val versionName = remember(context) { appVersionName(context) }
    val device = remember { deviceInfo() }
    val gameFiles = remember(container) { GameFilesRepository(container.paths) }
    val viewModel: PlayViewModel = viewModel(
        factory = PlayViewModel.factory(versionName = versionName, deviceInfo = device, gameFiles = gameFiles),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var storageAccess by remember { mutableStateOf(StorageAccess.granted()) }

    // An install or import may have finished on another screen, and the storage grant is changed
    // in system settings: re-read both before showing Play.
    LifecycleResumeEffect(Unit) {
        storageAccess = StorageAccess.granted()
        viewModel.refresh()
        onPauseOrDispose { }
    }

    PlayContent(
        uiState = uiState,
        offlineName = saved.offlineName,
        storageAccess = storageAccess,
        storagePath = remember(storageAccess) { container.paths.shared?.path.orEmpty() },
        onEditAccount = { editingName = true },
        onGrantStorageAccess = { StorageAccess.request(context) },
        onPlay = { GameLauncher.start(context) },
        onInstall = onInstall,
        modifier = modifier,
    )

    if (editingName) {
        AccountNameSheet(
            initialName = saved.offlineName,
            onSave = { name ->
                // Read-modify-write through the shared repository: the theme may have changed meanwhile.
                settings.write(settings.read().copy(offlineName = name))
                saved = settings.read()
                editingName = false
            },
            onDismiss = { editingName = false },
        )
    }
}

/**
 * The sheet that edits the offline name: the name the game shows while no account is signed in.
 *
 * @param initialName The saved name, pre-filled in the field.
 * @param onSave Called with the trimmed name when the player saves.
 * @param onDismiss Closes the sheet; also called by Cancel and a swipe down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountNameSheet(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("Offline account", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "The name the game shows while no account is signed in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(name.trim()) },
                    enabled = name.isNotBlank(),
                ) { Text("Save") }
            }
        }
    }
}
