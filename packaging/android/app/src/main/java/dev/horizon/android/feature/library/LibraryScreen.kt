package dev.horizon.android.feature.library

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.horizon.android.HorizonApplication
import dev.horizon.android.core.logs.LogTail
import dev.horizon.android.designsystem.EmptyState
import dev.horizon.android.designsystem.HorizonRow
import dev.horizon.android.designsystem.HorizonSection
import dev.horizon.android.launch.CrashReport
import dev.horizon.android.launch.LogsRepository
import java.text.DateFormat
import java.util.Date

/** Library: the end of the latest log and the crash reports, each one viewable in full. */
@Composable
fun LibraryScreen(onOpenLogs: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as HorizonApplication).container }
    val repository = remember(container) { LogsRepository(container.paths) }
    val viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // The game may have logged or crashed since the last look: re-read on return.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    LibraryContent(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onOpenLogs = onOpenLogs,
        onOpenReport = viewModel::openReport,
        modifier = modifier,
    )

    uiState.openReport?.let { open ->
        AlertDialog(
            onDismissRequest = viewModel::closeReport,
            title = { Text("Crash report") },
            text = {
                Column {
                    Text(
                        text = open.report.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = open.content.ifBlank { "The report could not be read." },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::closeReport) { Text("Close") }
            },
        )
    }
}

/** The Library screen's body: the log preview and the crash report list. */
@Composable
internal fun LibraryContent(
    uiState: LibraryUiState,
    onRefresh: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenReport: (CrashReport) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
    ) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Logs and crash reports from the game",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        HorizonSection("Logs") {
            LogPreview(uiState.logTail)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onRefresh, enabled = !uiState.loading) { Text("Refresh") }
                TextButton(onClick = onOpenLogs) { Text("Open log") }
            }
        }

        Spacer(Modifier.height(16.dp))

        HorizonSection("Crash reports") {
            if (uiState.crashReports.isEmpty()) {
                EmptyState("No crash reports.")
            } else {
                for ((index, report) in uiState.crashReports.withIndex()) {
                    HorizonRow(
                        title = report.name,
                        subtitle = "${formatSize(context, report.sizeBytes)} · ${formatDate(report.lastModified)}",
                        onClick = { onOpenReport(report) },
                    )
                    if (index < uiState.crashReports.lastIndex) HorizontalDivider()
                }
            }
        }
    }
}

/** The end of the log, in monospace, or what is missing. */
@Composable
private fun LogPreview(tail: String) {
    if (tail.isBlank()) {
        EmptyState("No log yet. Play once to create one.")
    } else {
        Text(
            text = LogTail.lastLines(tail, maxLines = 8),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        )
    }
}

/** "1.2 kB" and the like, through the platform formatter. */
@Suppress("DEPRECATION") // Formatter.formatFileSize is the one minSdk 28 has.
private fun formatSize(context: Context, bytes: Long): String =
    Formatter.formatFileSize(context, bytes).toString()

/** The report's date, in the device's locale and format. */
private fun formatDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
