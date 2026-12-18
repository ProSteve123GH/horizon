package dev.horizon.android.game

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The launch request the game's `android_main` reads; its schema is
 * `crates/horizon-android/src/request.rs`.
 */
data class LaunchRequest(
    /** The prepared resources (`horizon-prepare`'s output). */
    val resources: String,
    /** The game folder: saves, options, packs. */
    val gameDir: String,
    /** Logs and crash reports. */
    val home: String,
    /** A world of `saves/` to open at start. */
    val world: String? = null,
    /** A server to join at start. */
    val server: String? = null,
    /** The player's name. */
    val name: String? = null,
    /** The signed-in account's session JSON. */
    val sessionFile: String? = null,
    /** Further command-line arguments, passed verbatim. */
    val extraArgs: List<String> = emptyList(),
) {

    /** Writes launch/launch-request.json through a temporary file: the game deletes it when read. */
    fun write(path: File) {
        path.parentFile?.mkdirs()
        val json = JSONObject()
            .put("schema", SCHEMA)
            .put("resources", resources)
            .put("gameDir", gameDir)
            .put("home", home)
        world?.let { json.put("world", it) }
        server?.let { json.put("server", it) }
        name?.let { json.put("name", it) }
        sessionFile?.let { json.put("sessionFile", it) }
        // Not optional in the schema: always written, empty when there is nothing extra.
        json.put("extraArgs", JSONArray(extraArgs))

        // A sibling temporary file, then a rename: a half-written request is never read.
        val temporary = File(path.parentFile, "${path.name}.tmp")
        temporary.writeText(json.toString())
        if (!temporary.renameTo(path)) {
            // renameTo does not replace an existing file on every filesystem.
            path.delete()
            check(temporary.renameTo(path)) { "cannot write the launch request to $path" }
        }
    }

    companion object {
        /** The request schema `crates/horizon-android/src/request.rs` reads. */
        const val SCHEMA = 1
    }
}
