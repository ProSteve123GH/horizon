package dev.horizon.android.feature.install

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.horizon.android.data.formatMiB
import dev.horizon.android.install.InstallState
import kotlin.math.roundToInt

/** The progress card while a download or import runs, or the result once it is over. */
@Composable
internal fun InstallProgress(state: InstallState, onCancel: () -> Unit) {
    when (state) {
        InstallState.Idle -> Unit
        is InstallState.Downloading -> RunningCard("Downloading", state.fraction, state.message, onCancel)
        is InstallState.Importing -> RunningCard("Importing", state.fraction, state.message, onCancel)
        is InstallState.Preparing -> RunningCard("Preparing", state.fraction, state.message, onCancel)
        is InstallState.Done -> ResultCard("Game files ready", "${formatMiB(state.bytes)} in the source folder")
        is InstallState.Failed -> ResultCard("Install failed", state.message, error = true)
    }
}

@Composable
private fun RunningCard(title: String, fraction: Float, message: String, onCancel: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "$title · ${(fraction * 100).roundToInt()}%",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun ResultCard(title: String, message: String, error: Boolean = false) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
