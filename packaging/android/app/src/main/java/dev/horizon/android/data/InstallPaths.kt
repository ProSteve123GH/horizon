package dev.horizon.android.data

import android.content.Context
import dev.horizon.android.core.install.BundleRules
import dev.horizon.android.core.install.GameLayout
import java.io.File

/** Where the launcher keeps everything; the game reads the same folders. */
class InstallPaths(context: Context) {

    /** The app's private folder: the base of every path below, and where the game reads `launch/` from. */
    val data: File = context.filesDir

    /** Logs and crash reports. */
    val home: File = File(data, "home")

    /** Saves, options and packs: the game folder, on external storage when the device has it. */
    val game: File = context.getExternalFilesDir("game") ?: File(data, "game")

    /** The official layout: versions/26.3/26.3.jar and assets/. */
    val source: File = File(data, "minecraft")

    /** engine-data.zip, unpacked from the APK. */
    val engine: File = File(data, "engine")

    /** --resources: the prepared 26.3 bundle the installer writes. */
    val bundle: File = File(data, "horizon/26.3")

    /** Where a bundle import copies its files before they replace [bundle]. */
    val bundleStaging: File = File(bundle.parentFile, "26.3.import")

    /** The [bundle] an import keeps until the new one is in place, then deletes. */
    val bundlePrevious: File = File(bundle.parentFile, "26.3.previous")

    /** The request the game reads and deletes at start. */
    val launchRequest: File = File(data, "launch/launch-request.json")

    /** The version metadata of the official layout. */
    val versionJson: File = File(source, GameLayout.versionJson)

    /** The client jar of the official version layout. */
    val clientJar: File = File(source, GameLayout.clientJar)

    /** The 26.3 asset index. */
    val assetIndex: File = File(source, GameLayout.assetIndex)

    /** The downloaded asset objects. */
    val objects: File = File(source, "assets/objects")

    /** Creates the folders the launcher writes into. */
    fun ensure() {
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
