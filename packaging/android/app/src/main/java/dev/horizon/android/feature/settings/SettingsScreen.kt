package dev.horizon.android.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.horizon.android.HorizonApplication
import dev.horizon.android.data.StorageAccess
import dev.horizon.android.data.ThemePreference
import dev.horizon.android.data.appVersionName
import dev.horizon.android.data.deviceInfo
import dev.horizon.android.data.formatMiB
import dev.horizon.android.data.recursiveBytes
import dev.horizon.android.designsystem.HorizonRow
import dev.horizon.android.designsystem.HorizonSection
import dev.horizon.android.designsystem.StorageAccessCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Horizon's repository, for the About group. */
private const val REPOSITORY_URL = "https://github.com/horizon-rust/horizon"

/**
 * Settings: the launcher's own options, the storage state and what the game owns.
 *
 * @param theme The stored theme preference.
 * @param onThemeChange Saves a newly chosen theme; MainActivity applies it immediately.
 * @param onOpenInstall Opens the Install screen ("Game files").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    theme: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    onOpenInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as HorizonApplication).container }
    val paths = container.paths
    var storageAccess by remember { mutableStateOf(StorageAccess.granted()) }
    val versionName = remember(context) { appVersionName(context) }
    val device = remember { deviceInfo() }

    // The grant is changed in system settings: re-read it when the screen comes back.
    LifecycleResumeEffect(Unit) {
        storageAccess = StorageAccess.granted()
        onPauseOrDispose { }
    }

    // Folder sizes walk whole trees, so they are read off the main thread.
    val folders by produceState<List<Pair<String, String>>>(emptyList(), paths) {
        value = withContext(Dispatchers.IO) {
            listOf(
                "Game files" to paths.source,
                "Prepared resources" to paths.bundle,
                "Game folder" to paths.game,
                "Logs and crash reports" to paths.home,
            ).map { (label, folder) -> label to formatMiB(folder.recursiveBytes()) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(16.dp))

        HorizonSection("Appearance") {
            HorizonRow(title = "Theme", subtitle = "The launcher's colors")
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                ThemePreference.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == theme,
                        onClick = { onThemeChange(option) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ThemePreference.entries.size,
                        ),
                    ) { Text(option.label) }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        StorageAccessCard(
            granted = storageAccess,
            path = remember(storageAccess) { paths.shared?.path.orEmpty() },
            onGrant = { StorageAccess.request(context) },
        )

        Spacer(Modifier.height(16.dp))

        HorizonSection("Storage") {
            for ((index, entry) in folders.withIndex()) {
                HorizonRow(title = entry.first, subtitle = entry.second)
                if (index < folders.lastIndex) HorizontalDivider()
            }
            HorizontalDivider()
            HorizonRow(
                title = "Game files",
                subtitle = "Download, import or prepare Minecraft 26.3",
                icon = Icons.Filled.Build,
                onClick = onOpenInstall,
            )
        }

        Spacer(Modifier.height(16.dp))

        HorizonSection("About") {
            HorizonRow(title = "Version", subtitle = versionName)
            HorizontalDivider()
            HorizonRow(title = "Device", subtitle = device)
            HorizontalDivider()
            HorizonRow(
                title = "Horizon on GitHub",
                subtitle = "github.com/horizon-rust/horizon",
                onClick = { openLink(context, REPOSITORY_URL) },
            )
        }

        Spacer(Modifier.height(16.dp))

        // The game's own options (its screens) are not launcher settings.
        HorizonSection("Graphics") {
            HorizonRow(title = "Graphics settings", subtitle = "In the game", enabled = false)
        }
        HorizonSection("Performance") {
            HorizonRow(title = "Performance settings", subtitle = "In the game", enabled = false)
        }
        HorizonSection("Controls") {
            HorizonRow(title = "Controls", subtitle = "In the game", enabled = false)
        }
    }
}

/** Opens [url] in the device's browser; does nothing when there is none. */
private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        // No browser: the address is already shown under the row's title.
    }
}
