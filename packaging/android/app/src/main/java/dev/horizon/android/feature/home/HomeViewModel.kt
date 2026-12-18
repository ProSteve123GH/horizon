package dev.horizon.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the Home screen's state.
 *
 * It takes plain values rather than a Context: the screen reads the package and device
 * information and passes it in through [factory].
 */
class HomeViewModel(
    versionName: String,
    deviceInfo: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            versionName = versionName,
            // Nothing installs or detects game files yet.
            gameInstalled = false,
            deviceInfo = deviceInfo,
        ),
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    companion object {
        fun factory(versionName: String, deviceInfo: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(versionName, deviceInfo) }
            }
    }
}
