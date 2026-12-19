package dev.horizon.android.feature.play

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.horizon.android.core.model.MinecraftVersion
import dev.horizon.android.designsystem.HorizonRow
import dev.horizon.android.designsystem.StorageAccessCard

/**
 * The Play screen's body: the account chip, the game files' state and the Play button.
 *
 * @param offlineName The name shown while no account is signed in.
 * @param onEditAccount Opens the sheet that changes [offlineName].
 */
@Composable
internal fun PlayContent(
    uiState: PlayUiState,
    offlineName: String,
    storageAccess: Boolean,
    storagePath: String,
    onEditAccount: () -> Unit,
    onGrantStorageAccess: () -> Unit,
    onPlay: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Horizon",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Minecraft Java ${MinecraftVersion.TARGET} on Android",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AssistChip(
                onClick = onEditAccount,
                label = { Text(offlineName) },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
            )
        }

        Spacer(Modifier.height(24.dp))

        GameStatusCard(uiState)
        if (!uiState.gameInstalled) {
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth()) {
                HorizonRow(
                    title = "Set up game files",
                    subtitle = "Download Minecraft 26.3 or import your own files",
                    icon = Icons.Filled.Add,
                    onClick = onInstall,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        StorageAccessCard(
            granted = storageAccess,
            path = storagePath,
            onGrant = onGrantStorageAccess,
        )

        Spacer(Modifier.height(32.dp))

        // Play only once the game files are installed; until then the button leads to Install.
        Button(
            onClick = if (uiState.gameInstalled) onPlay else onInstall,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            Icon(
                imageVector = if (uiState.gameInstalled) Icons.Filled.PlayArrow else Icons.Filled.Add,
                contentDescription = null,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (uiState.gameInstalled) "Play" else "Install game files",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = uiState.deviceInfo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Whether the game files are ready, with their sizes when they are. */
@Composable
private fun GameStatusCard(uiState: PlayUiState) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (uiState.gameInstalled) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (uiState.gameInstalled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Game files", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (uiState.gameInstalled) "installed" else "not installed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.gameInstalled) {
                    Text(
                        text = "Source ${uiState.sourceSize} · Bundle ${uiState.bundleSize}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = "v${uiState.versionName}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
