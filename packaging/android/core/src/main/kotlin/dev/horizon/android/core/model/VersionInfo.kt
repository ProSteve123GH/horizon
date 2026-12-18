package dev.horizon.android.core.model

/** A Minecraft: Java Edition version the launcher can install. */
data class MinecraftVersion(
    val id: String,
    val url: String,
    val sha1: String? = null,
) {
    /** The vanilla version Horizon is ported from. */
    companion object {
        const val TARGET = "26.3"
    }

    fun isTarget(): Boolean = id == TARGET
}
