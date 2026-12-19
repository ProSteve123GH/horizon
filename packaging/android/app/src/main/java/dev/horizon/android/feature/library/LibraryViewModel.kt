package dev.horizon.android.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.horizon.android.launch.CrashReport
import dev.horizon.android.launch.LogsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A crash report the player opened, with the text read from disk. */
data class OpenCrashReport(val report: CrashReport, val content: String)

/** Everything the Library screen draws. */
data class LibraryUiState(
    /** The end of the latest log. */
    val logTail: String = "",
    /** The crash reports, newest first. */
    val crashReports: List<CrashReport> = emptyList(),
    /** The report shown in a dialog, if one is open. */
    val openReport: OpenCrashReport? = null,
    /** Whether a read of the log or the reports is in flight. */
    val loading: Boolean = true,
)

/** Holds the Library screen's state; all disk work is in [LogsRepository]. */
class LibraryViewModel(private val logs: LogsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    /** The log preview, the crash reports and the open report. */
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    /** Re-reads the log's tail and the crash reports; a slower older read must not win. */
    fun refresh() {
        loadJob?.cancel()
        _uiState.update { it.copy(loading = true) }
        loadJob = viewModelScope.launch {
            val tail = logs.logTail()
            val reports = logs.crashReports()
            _uiState.update { it.copy(logTail = tail, crashReports = reports, loading = false) }
        }
    }

    /** Opens the crash report [report] in a dialog, reading its text. */
    fun openReport(report: CrashReport) {
        viewModelScope.launch {
            val content = logs.crashReport(report.name)
            _uiState.update { it.copy(openReport = OpenCrashReport(report, content)) }
        }
    }

    /** Closes the crash report dialog. */
    fun closeReport() = _uiState.update { it.copy(openReport = null) }

    companion object {
        /** A factory for [LibraryViewModel], wired to [logs]. */
        fun factory(logs: LogsRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { LibraryViewModel(logs) } }
    }
}
