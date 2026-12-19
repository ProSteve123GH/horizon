package dev.horizon.android.feature.worlds

import dev.horizon.android.core.worlds.WorldSummary
import dev.horizon.android.core.worlds.sortedForDisplay
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.recursiveBytes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The world folders under the game's `saves/`.
 *
 * Every read and write runs on [Dispatchers.IO]: a world can hold thousands of region and
 * data files, and its size walks all of them.
 */
class WorldsRepository(private val paths: InstallPaths) {

    /** The `saves/` folder of the game folder. */
    val saves: File get() = File(paths.game, "saves")

    /** The world folders, most recently played first; empty when `saves/` is missing. */
    suspend fun list(): List<WorldSummary> = withContext(Dispatchers.IO) {
        saves.listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .map { folder ->
                WorldSummary(
                    name = folder.name,
                    sizeBytes = folder.recursiveBytes(),
                    lastModified = folder.lastModified(),
                )
            }
            .sortedForDisplay()
    }

    /** Deletes the world [name] with everything under it; true when it is gone. */
    suspend fun delete(name: String): Boolean = withContext(Dispatchers.IO) {
        val folder = File(saves, name)
        // Only a direct child of saves/: a name with a separator could point at another folder.
        if (folder.parentFile != saves) return@withContext false
        folder.deleteRecursively() || !folder.exists()
    }
}
