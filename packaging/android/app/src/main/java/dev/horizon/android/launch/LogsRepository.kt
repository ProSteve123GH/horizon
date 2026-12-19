package dev.horizon.android.launch

import dev.horizon.android.core.logs.LogTail
import dev.horizon.android.data.InstallPaths
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One crash report on disk. */
data class CrashReport(
    /** The file's name, e.g. `crash-2026-12-19_12.00.00-client.txt`. */
    val name: String,
    /** Its size in bytes. */
    val sizeBytes: Long,
    /** When it was written, in epoch milliseconds. */
    val lastModified: Long,
)

/**
 * The game's logs under [InstallPaths.home]: `logs/latest.log` and the `crash-reports/`
 * folder. Reads run on [Dispatchers.IO]; the log is only tailed, never read whole.
 */
class LogsRepository(private val paths: InstallPaths) {

    /** The game's latest log: `home/logs/latest.log`. */
    val latestLog: File get() = File(paths.home, "logs/latest.log")

    /** The crash reports' folder: `home/crash-reports`. */
    val crashReportDir: File get() = File(paths.home, "crash-reports")

    /** The last [maxBytes] of the latest log as complete lines; "" when it is missing. */
    suspend fun logTail(maxBytes: Int = LogTail.DEFAULT_BYTES): String =
        withContext(Dispatchers.IO) { LogTail.tail(latestLog, maxBytes) }

    /** The crash reports, newest first. */
    suspend fun crashReports(): List<CrashReport> = withContext(Dispatchers.IO) {
        crashReportDir.listFiles()
            .orEmpty()
            .filter { it.isFile }
            .map { CrashReport(name = it.name, sizeBytes = it.length(), lastModified = it.lastModified()) }
            .sortedByDescending { it.lastModified }
    }

    /** The text of the crash report [name]; "" when it is missing or unreadable. */
    suspend fun crashReport(name: String): String = withContext(Dispatchers.IO) {
        val file = File(crashReportDir, name)
        // Only a direct child of the folder: a name with a separator could point elsewhere.
        if (file.parentFile != crashReportDir) return@withContext ""
        runCatching { file.readText() }.getOrDefault("")
    }
}
