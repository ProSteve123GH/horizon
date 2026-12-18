package dev.horizon.android.data

import java.util.Locale

/** The game files on the device, read from [InstallPaths]. */
class GameFilesRepository(val paths: InstallPaths) {

    /** Whether the prepared 26.3 bundle is ready for the game; re-read on every access. */
    val prepared: Boolean get() = paths.prepared()

    /** The bytes under [InstallPaths.source], the downloaded game files. */
    val sourceBytes: Long get() = paths.sourceBytes()

    /** The bytes under [InstallPaths.bundle], the prepared resources. */
    val bundleBytes: Long get() = paths.bundle.recursiveBytes()
}

/** [bytes] in MiB with one decimal, for display. */
internal fun formatMiB(bytes: Long): String =
    String.format(Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0))
