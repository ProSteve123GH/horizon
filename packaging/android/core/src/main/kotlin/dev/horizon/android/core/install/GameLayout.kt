package dev.horizon.android.core.install

/**
 * The official Minecraft game-file layout the launcher fills in, as relative paths: the same
 * paths a `.minecraft` folder uses.
 */
object GameLayout {

    /** The Minecraft: Java Edition version Horizon is ported from. */
    const val VERSION = "26.3"

    /** The asset index of [VERSION]. */
    const val ASSET_INDEX = "34"

    /** `versions/<version>/<version>.json`: the version's own metadata. */
    val versionJson: String get() = "versions/$VERSION/$VERSION.json"

    /** `versions/<version>/<version>.jar`: the client jar. */
    val clientJar: String get() = "versions/$VERSION/$VERSION.jar"

    /** `assets/indexes/<index>.json`: the asset index. */
    val assetIndex: String get() = "assets/indexes/$ASSET_INDEX.json"

    /** `assets/objects/<prefix>/<hash>`: one asset object, filed under its SHA-1's first two digits. */
    fun objectPath(hash: String): String = "assets/objects/${hash.take(2)}/$hash"

    /** Whether [value] is a SHA-1 as Mojang writes it: 40 lowercase hexadecimal digits. */
    fun isSha1Hex(value: String): Boolean =
        value.length == 40 && value.all { it in '0'..'9' || it in 'a'..'f' }
}
