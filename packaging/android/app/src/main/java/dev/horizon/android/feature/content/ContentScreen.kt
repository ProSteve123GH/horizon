package dev.horizon.android.feature.content

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.horizon.android.designsystem.EmptyState

/** One tab of the Content screen. */
enum class ContentTab(val label: String) {
    /** Native Horizon mods. */
    MODS("Mods"),

    /** Vanilla resource packs. */
    RESOURCE_PACKS("Resource packs"),

    /** Shader packs. */
    SHADERS("Shaders"),
}

/**
 * Content: what the player installed, one tab per kind.
 *
 * The tabs and their pages are in place; the catalog that lists and installs content is a
 * later stage, so each tab is an empty state for now.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentScreen(modifier: Modifier = Modifier) {
    var selected by remember { mutableStateOf(ContentTab.MODS) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text(
            text = "Content",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Mods, resource packs and shaders",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(24.dp))

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ContentTab.entries.forEachIndexed { index, tab ->
                SegmentedButton(
                    selected = tab == selected,
                    onClick = { selected = tab },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ContentTab.entries.size,
                    ),
                ) { Text(tab.label) }
            }
        }

        Spacer(Modifier.height(24.dp))

        when (selected) {
            ContentTab.MODS -> ModsTab()
            ContentTab.RESOURCE_PACKS -> ResourcePacksTab()
            ContentTab.SHADERS -> ShadersTab()
        }
    }
}

@Composable
private fun ModsTab() = ContentTabPage("The mod catalog arrives in a later update.")

@Composable
private fun ResourcePacksTab() = ContentTabPage("The resource pack catalog arrives in a later update.")

@Composable
private fun ShadersTab() = ContentTabPage("The shader catalog arrives in a later update.")

/** One tab's body: nothing installed yet, and what comes next. */
@Composable
private fun ContentTabPage(note: String) {
    EmptyState(
        text = "Nothing installed yet.",
        action = {
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
    )
}
