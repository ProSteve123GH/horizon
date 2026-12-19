package dev.horizon.android.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * The "All files access" card: asks for it when it is missing, and names the shared folder once granted.
 *
 * The grant is changed in system settings, so the screen re-reads it when it resumes and passes
 * the result in; this card draws it only.
 *
 * @param granted Whether the player granted "All files access".
 * @param path The shared folder in use, shown when granted.
 * @param onGrant Opens the system page where the player grants it.
 */
@Composable
fun StorageAccessCard(
    granted: Boolean,
    path: String,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (granted) {
                Text(
                    text = "Using $path",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Storage access", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Let Horizon use /storage/emulated/0/Horizon for worlds, packs and game files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onGrant) {
                    Text("Grant")
                }
            }
        }
    }
}
