package dev.horizon.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.formatMiB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the Home screen's state.
 *
 * It takes plain values rather than a Context: the screen reads the package and device
 * information and passes it in through [factory], with the game files as a repository.
 */
class HomeViewModel(
    versionName: String,
    deviceInfo: String,
    private val gameFiles: GameFilesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            versionName = versionName,
            // One file check, cheap enough for the main thread.
            gameInstalled = gameFiles.prepared,
            sourceSize = formatMiB(0L),
            bundleSize = formatMiB(0L),
            deviceInfo = deviceInfo,
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    init {
        refresh()
    }

    /** Re-reads the installed state and sizes, e.g. when Home comes back after an install. */
    fun refresh() {
        // One file check, cheap enough for the main thread.
        _uiState.update { it.copy(gameInstalled = gameFiles.prepared) }
        // The sizes walk whole folders, so they are read off the main thread; a slower older
        // read must not overwrite a newer one.
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val (source, bundle) = withContext(Dispatchers.IO) {
                formatMiB(gameFiles.sourceBytes) to formatMiB(gameFiles.bundleBytes)
            }
            _uiState.update { it.copy(sourceSize = source, bundleSize = bundle) }
        }
    }

    companion object {
        fun factory(
            versionName: String,
            deviceInfo: String,
            gameFiles: GameFilesRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(versionName, deviceInfo, gameFiles) }
            }
    }
}
