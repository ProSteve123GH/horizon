package dev.horizon.android.feature.home

import android.content.Context
import android.os.Build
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.horizon.android.core.model.MinecraftVersion
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.StorageAccess
import dev.horizon.android.designsystem.HorizonTheme
import dev.horizon.android.designsystem.StorageAccessCard
import dev.horizon.android.game.GameLauncher

/** Home: the launcher's landing screen and its Play button. */
@Composable
fun HomeScreen(
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val versionName = remember { appVersionName(context) }
    val deviceInfo = remember { deviceInfo() }
    val gameFiles = remember(context) { GameFilesRepository(InstallPaths(context)) }
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            versionName = versionName,
            deviceInfo = deviceInfo,
            gameFiles = gameFiles,
        ),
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

    HomeContent(
        uiState = uiState,
        storageAccess = storageAccess,
        storagePath = remember(storageAccess) { InstallPaths(context).shared?.path.orEmpty() },
        onGrantStorageAccess = { StorageAccess.request(context) },
        onPlay = { GameLauncher.start(context) },
        onInstall = onInstall,
        modifier = modifier,
    )
}

@Composable
private fun HomeContent(
    uiState: HomeUiState,
    storageAccess: Boolean,
    storagePath: String,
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

        Spacer(Modifier.height(24.dp))

        Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (uiState.gameInstalled) {
                        Icons.Filled.CheckCircle
                    } else {
                        Icons.Filled.Warning
                    },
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

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open logs")
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = uiState.deviceInfo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun deviceInfo(): String =
    "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} · " +
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

@Suppress("DEPRECATION")
private fun appVersionName(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"

@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    HorizonTheme(dynamicColor = false) {
        HomeContent(
            uiState = HomeUiState(
                versionName = "0.1.0",
                gameInstalled = false,
                sourceSize = "0.0 MiB",
                bundleSize = "0.0 MiB",
                deviceInfo = "Pixel 9 · Android 16 (API 36)",
            ),
            storageAccess = false,
            storagePath = "",
            onGrantStorageAccess = {},
            onPlay = {},
            onInstall = {},
        )
    }
}
