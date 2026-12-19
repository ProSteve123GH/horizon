package dev.horizon.android.feature.worlds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.horizon.android.core.worlds.WorldSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Worlds screen draws. */
data class WorldsUiState(
    /** The world folders, most recently played first. */
    val worlds: List<WorldSummary> = emptyList(),
    /** Whether a read of `saves/` is in flight. */
    val loading: Boolean = true,
)

/** Holds the Worlds screen's state; all disk work is in [WorldsRepository]. */
class WorldsViewModel(private val repository: WorldsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(WorldsUiState())
    /** The world list and its loading state. */
    val uiState: StateFlow<WorldsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    /** Re-reads `saves/`, e.g. after a world was played or deleted. */
    fun refresh() {
        // A slower older read must not overwrite a newer one.
        loadJob?.cancel()
        _uiState.update { it.copy(loading = true) }
        loadJob = viewModelScope.launch {
            val worlds = repository.list()
            _uiState.value = WorldsUiState(worlds = worlds, loading = false)
        }
    }

    /** Deletes the world [name], then re-reads the list. */
    fun delete(name: String) {
        viewModelScope.launch {
            repository.delete(name)
            refresh()
        }
    }

    companion object {
        /** A factory for [WorldsViewModel], wired to [worlds]. */
        fun factory(worlds: WorldsRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { WorldsViewModel(worlds) } }
    }
}
