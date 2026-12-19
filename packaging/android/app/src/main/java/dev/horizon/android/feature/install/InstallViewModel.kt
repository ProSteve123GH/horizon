package dev.horizon.android.feature.install

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.formatMiB
import dev.horizon.android.data.recursiveBytes
import dev.horizon.android.install.InstallRepository
import dev.horizon.android.install.InstallState
import dev.horizon.android.install.NativeInstall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** One folder the installer manages, as the screen shows it. */
data class InstallEntry(
    /** What the folder holds. */
    val label: String,
    /** Where it is. */
    val path: String,
    /** Whether the folder exists. */
    val exists: Boolean,
    /** Whether the game can use it as is: only the resources bundle can. */
    val prepared: Boolean,
    /** Its size in MiB, 0.0 when it is empty or missing. */
    val size: String,
)

/** Everything the Install screen draws. */
data class InstallUiState(
    /** The folders, in display order. */
    val entries: List<InstallEntry> = emptyList(),
    /** Whether the prepared bundle is ready, so the game can start. */
    val prepared: Boolean = false,
    /** Whether a filesystem read is in flight. */
    val loading: Boolean = true,
    /** Whether the Prepare button is enabled: the installer library and the client jar are there. */
    val canPrepare: Boolean = false,
    /** What Prepare does, or why it is disabled. */
    val prepareHint: String = "",
)

/**
 * Holds the Install screen's state: the folders, read from [GameFilesRepository] off the main
 * thread, and the download, import or prepare running in [InstallRepository].
 */
class InstallViewModel(
    private val gameFiles: GameFilesRepository,
    private val install: InstallRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InstallUiState())
    val uiState: StateFlow<InstallUiState> = _uiState.asStateFlow()

    /** The running download, import or prepare, or the last result. */
    val installState: StateFlow<InstallState> = install.state

    private var refreshJob: Job? = null

    init {
        refreshEntries()
        viewModelScope.launch {
            install.state.collect { state ->
                // Idle too: a cancelled run may have left partial files behind.
                if (state is InstallState.Done || state is InstallState.Failed || state is InstallState.Idle) {
                    refreshEntries()
                }
            }
        }
    }

    /** Re-reads the folders from the filesystem and the size of the downloaded files. */
    fun refresh() {
        install.refresh()
        refreshEntries()
    }

    /** Downloads 26.3 from Mojang. */
    fun download() = install.download()

    /** Imports a `.minecraft` folder picked through the Storage Access Framework. */
    fun importFolder(uri: Uri) = install.importFolder(uri)

    /** Imports a ZIP of a `.minecraft` folder. */
    fun importZip(uri: Uri) = install.importZip(uri)

    /** Imports a prepared bundle from a desktop `horizon-prepare` run, as a folder or ZIP. */
    fun importBundle(uri: Uri, zip: Boolean) = install.importBundle(uri, zip)

    /** Assembles the resources bundle from the downloaded files and the engine data. */
    fun prepare() = install.prepare()

    /** Stops the running download, import or prepare. */
    fun cancel() = install.cancel()

    private fun refreshEntries() {
        // A slower older read must not overwrite a newer one.
        refreshJob?.cancel()
        _uiState.value = _uiState.value.copy(loading = true)
        refreshJob = viewModelScope.launch {
            val state = withContext(Dispatchers.IO) { read() }
            _uiState.value = state
        }
    }

    private fun read(): InstallUiState {
        val paths = gameFiles.paths
        val hasClientJar = paths.clientJar.isFile
        return InstallUiState(
            entries = listOf(
                entry("Source", paths.source),
                entry("Bundle", paths.bundle, prepared = paths.prepared()),
                entry("Game", paths.game),
                entry("Home", paths.home),
            ),
            prepared = gameFiles.prepared,
            loading = false,
            canPrepare = NativeInstall.available && hasClientJar,
            prepareHint = when {
                !NativeInstall.available -> "the installer library is missing"
                !hasClientJar -> "download or import the game files first"
                else -> "prepares the bundle from the downloaded files"
            },
        )
    }

    private fun entry(label: String, folder: File, prepared: Boolean = false) = InstallEntry(
        label = label,
        path = folder.path,
        exists = folder.exists(),
        prepared = prepared,
        size = formatMiB(folder.recursiveBytes()),
    )

    companion object {
        fun factory(
            gameFiles: GameFilesRepository,
            install: InstallRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { InstallViewModel(gameFiles, install) }
            }
    }
}
