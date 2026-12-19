package dev.horizon.android.core.worlds

/** One folder of `saves/`, as the Worlds screen lists it. */
data class WorldSummary(
    /** The folder's name, which is the world's name to the game. */
    val name: String,
    /** The bytes under the folder. */
    val sizeBytes: Long,
    /** When it was last played or saved, in epoch milliseconds. */
    val lastModified: Long,
)

/**
 * Orders worlds for display: the most recently played first.
 *
 * The game renames a world's folder when the player enters it and saves change its
 * modification time, so the newest entry is the world last played. Worlds saved in the
 * same millisecond fall back to their names, so the list does not shuffle between reads.
 */
fun List<WorldSummary>.sortedForDisplay(): List<WorldSummary> =
    sortedWith(compareByDescending<WorldSummary> { it.lastModified }.thenBy { it.name.lowercase() })
