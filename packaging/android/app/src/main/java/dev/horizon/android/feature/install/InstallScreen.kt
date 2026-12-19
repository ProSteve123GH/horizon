package dev.horizon.android.feature.install

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.horizon.android.HorizonApplication
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.StorageAccess
import dev.horizon.android.game.GameLauncher

/** Install: the game files' folders, their state, and the steps that fill them. */
@Composable
fun InstallScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as HorizonApplication).container }
    val viewModel: InstallViewModel = viewModel(factory = container.installViewModelFactory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    var storageAccess by remember { mutableStateOf(StorageAccess.granted()) }

    // The grant is changed in system settings and an install may have finished elsewhere:
    // re-read both when the screen comes back.
    LifecycleResumeEffect(Unit) {
        storageAccess = StorageAccess.granted()
        viewModel.refresh()
        onPauseOrDispose { }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistReadPermission(context, uri)
            viewModel.importFolder(uri)
        }
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            persistReadPermission(context, uri)
            viewModel.importZip(uri)
        }
    }
    val bundleFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            persistReadPermission(context, uri)
            viewModel.importBundle(uri, zip = false)
        }
    }
    val bundleZipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            persistReadPermission(context, uri)
            viewModel.importBundle(uri, zip = true)
        }
    }

    InstallContent(
        uiState = uiState,
        installState = installState,
        storageAccess = storageAccess,
        storagePath = remember(storageAccess) { InstallPaths(context).shared?.path.orEmpty() },
        onGrantStorageAccess = { StorageAccess.request(context) },
        onRefresh = viewModel::refresh,
        onDownload = viewModel::download,
        onImportFolder = { folderPicker.launch(null) },
        onImportZip = { zipPicker.launch(ZIP_TYPES) },
        onPrepare = viewModel::prepare,
        onImportBundle = { bundleFolderPicker.launch(null) },
        onImportBundleZip = { bundleZipPicker.launch(BUNDLE_ZIP_TYPES) },
        onCancel = viewModel::cancel,
        onOpenGame = { GameLauncher.start(context) },
        modifier = modifier,
    )
}

/** Keeps read access to [uri] across restarts, when the provider offers it. */
private fun persistReadPermission(context: Context, uri: Uri) {
    try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
        // No persistable grant: the import still runs with the temporary one.
    }
}

/** MIME types offered for a `.minecraft` ZIP; some providers report it as a plain stream. */
private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/** MIME types offered for a prepared-bundle ZIP. */
private val BUNDLE_ZIP_TYPES = arrayOf("application/zip")
