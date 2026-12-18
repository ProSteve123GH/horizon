package dev.horizon.android.core.install

/**
 * Which files of a `.minecraft` folder or ZIP the launcher imports: only the official version
 * files and the asset objects, never saves, logs, mods, libraries or options.
 */
object ImportRules {

    /**
     * Whether [relativePath] is one of the files the launcher imports for [version] and asset
     * index [index]. Paths with a `..` segment or a leading `/` are always refused.
     */
    fun keep(
        relativePath: String,
        version: String = GameLayout.VERSION,
        index: String = GameLayout.ASSET_INDEX,
    ): Boolean {
        // A ZIP written on Windows may use backslashes; judge it as the path it means.
        val path = relativePath.replace('\\', '/')
        if (path.startsWith("/")) return false
        if (path.split('/').any { it == ".." }) return false
        return path == "versions/$version/$version.json" ||
            path == "versions/$version/$version.jar" ||
            path == "assets/indexes/$index.json" ||
            path.startsWith("assets/objects/") && path.length > "assets/objects/".length
    }
}
