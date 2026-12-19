package dev.horizon.android.data

import android.content.Context
import android.os.Environment
import dev.horizon.android.core.install.BundleRules
import dev.horizon.android.core.install.GameLayout
import java.io.File

/**
 * Where the launcher keeps everything; the game reads the same folders.
 *
 * With "All files access" ([StorageAccess]) the player-facing folders live in
 * `/storage/emulated/0/Horizon` on shared storage, so worlds, packs and game files survive
 * an uninstall and can be reached from a file manager or a desktop; without it they stay in
 * the app-specific folders. The folders are chosen once, when this is created: a grant made
 * while the app runs applies to the next one.
 */
class InstallPaths(context: Context) {

    /** The app's private folder: always the launch request's base, and the fallback for the rest. */
    val data: File = context.filesDir

    /** The player's Horizon folder on shared storage, or null until "All files access" is granted. */
    @Suppress("DEPRECATION") // Shared storage's root has no replacement for plain file access.
    val shared: File? =
        if (StorageAccess.granted()) File(Environment.getExternalStorageDirectory(), "Horizon") else null

    /** Where the player-facing folders go: shared storage when granted, else the app's private folder. */
    private val base: File = shared ?: data

    /** Logs and crash reports: in the shared folder when granted, else the app's. */
    val home: File = File(base, "home")

    /**
     * Saves, options and packs: the shared game folder when granted; else the app-specific
     * external folder (which Android deletes on uninstall) or, without external storage, the
     * app's private one.
     */
    val game: File =
        if (shared != null) File(shared, "game") else context.getExternalFilesDir("game") ?: File(data, "game")

    /** The official layout: versions/26.3/26.3.jar and assets/. */
    val source: File = File(base, "minecraft")

    /** engine-data.zip, unpacked from the APK. */
    val engine: File = File(base, "engine")

    /** --resources: the prepared 26.3 bundle the installer writes. */
    val bundle: File = File(base, "horizon/26.3")

    /** Where a bundle import copies its files before they replace [bundle]. */
    val bundleStaging: File = File(bundle.parentFile, "26.3.import")

    /** The [bundle] an import keeps until the new one is in place, then deletes. */
    val bundlePrevious: File = File(bundle.parentFile, "26.3.previous")

    /**
     * The request the game reads and deletes at start: always in the app's private folder,
     * because it is transient and names paths the game then checks.
     */
    val launchRequest: File = File(data, "launch/launch-request.json")

    /** The version metadata of the official layout. */
    val versionJson: File = File(source, GameLayout.versionJson)

    /** The client jar of the official version layout. */
    val clientJar: File = File(source, GameLayout.clientJar)

    /** The asset index with Mojang's [id] (`assets/indexes/<id>.json`), as the version JSON names it. */
    fun assetIndex(id: String): File = File(source, "assets/indexes/$id.json")

    /** The downloaded asset objects. */
    val objects: File = File(source, "assets/objects")

    /** Creates the folders the launcher writes into, the shared one first when there is one. */
    fun ensure() {
        shared?.mkdirs()
        for (folder in listOf(home, game, source, engine, bundle.parentFile, launchRequest.parentFile)) {
            folder?.mkdirs()
        }
    }

    /** Whether the prepared resources bundle is ready for the game. */
    fun prepared(): Boolean = BundleRules.complete(bundle)

    /** The bytes under [source]: the downloaded game files. */
    fun sourceBytes(): Long = source.recursiveBytes()
}

/** The total size of the files under this folder; 0 when it does not exist. */
internal fun File.recursiveBytes(): Long {
    val entries = listFiles() ?: return 0L
    var total = 0L
    for (entry in entries) {
        total += if (entry.isDirectory) entry.recursiveBytes() else entry.length()
    }
    return total
}
