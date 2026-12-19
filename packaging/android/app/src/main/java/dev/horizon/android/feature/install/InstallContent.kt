package dev.horizon.android.feature.install

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.horizon.android.designsystem.StorageAccessCard
import dev.horizon.android.install.InstallState

/** The Install screen's body: folders, the running download or import, and the actions. */
@Composable
internal fun InstallContent(
    uiState: InstallUiState,
    installState: InstallState,
    storageAccess: Boolean,
    storagePath: String,
    onGrantStorageAccess: () -> Unit,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit,
    onPrepare: () -> Unit,
    onImportBundle: () -> Unit,
    onImportBundleZip: () -> Unit,
    onCancel: () -> Unit,
    onOpenGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = installState is InstallState.Downloading ||
        installState is InstallState.Importing ||
        installState is InstallState.Preparing
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text("Install", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            "Minecraft Java 26.3 game files",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                if (uiState.entries.isEmpty()) {
                    Text("Reading the game files...", style = MaterialTheme.typography.bodyMedium)
                }
                for (entry in uiState.entries) {
                    Entry(entry)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        StorageAccessCard(
            granted = storageAccess,
            path = storagePath,
            onGrant = onGrantStorageAccess,
        )
        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = onRefresh,
            enabled = !uiState.loading && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (uiState.loading) "Refreshing..." else "Refresh")
        }
        Spacer(Modifier.height(16.dp))

        InstallProgress(state = installState, onCancel = onCancel)
        if (installState !is InstallState.Idle) Spacer(Modifier.height(16.dp))

        Button(onClick = onDownload, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Download 26.3")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onImportFolder, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Import folder")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onImportZip, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Import ZIP")
        }
        Caption("from your .minecraft folder or a ZIP of it")

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onPrepare,
            enabled = uiState.canPrepare && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Prepare")
        }
        Caption(uiState.prepareHint)

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onImportBundle,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Import prepared bundle...")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onImportBundleZip,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Import prepared bundle ZIP...")
        }
        Caption("from a desktop horizon-prepare bundle")

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onOpenGame,
            enabled = uiState.prepared && !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            Text("Open game", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** One folder: what it is, where it is, and its state and size. */
@Composable
private fun Entry(entry: InstallEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                text = "${entry.state()} · ${entry.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = entry.path,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "prepared", "exists" or "missing", for one entry. */
private fun InstallEntry.state(): String = when {
    prepared -> "prepared"
    exists -> "exists"
    else -> "missing"
}

@Composable
internal fun Caption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp),
    )
}
