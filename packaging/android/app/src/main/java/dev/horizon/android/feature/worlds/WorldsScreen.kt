package dev.horizon.android.feature.worlds

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.horizon.android.HorizonApplication
import dev.horizon.android.core.worlds.WorldSummary
import dev.horizon.android.data.formatMiB
import dev.horizon.android.designsystem.EmptyState
import dev.horizon.android.designsystem.HorizonRow
import dev.horizon.android.game.GameLauncher

/** Worlds: the singleplayer worlds under `saves/`, each one to play or delete. */
@Composable
fun WorldsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as HorizonApplication).container }
    val repository = remember(container) { WorldsRepository(container.paths) }
    val viewModel: WorldsViewModel = viewModel(factory = WorldsViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<WorldSummary?>(null) }

    // A world is added or renamed by the game: re-read the folder when the screen comes back.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    WorldsContent(
        uiState = uiState,
        onPlay = { world ->
            GameLauncher.start(
                context,
                GameLauncher.defaultRequest(context).copy(world = world.name),
            )
        },
        onNewWorld = { GameLauncher.start(context) },
        onDelete = { pendingDelete = it },
        modifier = modifier,
    )

    pendingDelete?.let { world ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${world.name}?") },
            text = { Text("The world's files will be removed from this device. This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(world.name)
                        pendingDelete = null
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

/** The Worlds screen's body: the header, the list or its empty state. */
@Composable
internal fun WorldsContent(
    uiState: WorldsUiState,
    onPlay: (WorldSummary) -> Unit,
    onNewWorld: () -> Unit,
    onDelete: (WorldSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().padding(vertical = 24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Worlds",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Singleplayer worlds",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onNewWorld) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("New world")
            }
        }

        Spacer(Modifier.height(16.dp))

        when {
            uiState.loading && uiState.worlds.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            uiState.worlds.isEmpty() -> EmptyState("No worlds yet. Play once to create one.")

            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(uiState.worlds, key = { it.name }) { world ->
                    WorldRow(world = world, onPlay = { onPlay(world) }, onDelete = { onDelete(world) })
                    HorizontalDivider()
                }
            }
        }
    }
}

/** One world: tap to play, or use the buttons. */
@Composable
private fun WorldRow(world: WorldSummary, onPlay: () -> Unit, onDelete: () -> Unit) {
    HorizonRow(
        title = world.name,
        subtitle = "${formatMiB(world.sizeBytes)} · ${lastPlayed(world.lastModified)}",
        icon = Icons.Filled.Place,
        onClick = onPlay,
        trailing = {
            TextButton(onClick = onPlay) { Text("Play") }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${world.name}")
            }
        },
    )
}

/** "2 days ago" and the like, from the folder's modification time. */
private fun lastPlayed(millis: Long): CharSequence =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
