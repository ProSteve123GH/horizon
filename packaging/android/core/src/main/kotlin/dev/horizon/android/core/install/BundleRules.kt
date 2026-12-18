package dev.horizon.android.core.install

import java.io.File
import java.io.IOException

/**
 * The rules for importing a prepared resources bundle (one made on a desktop by
 * `horizon-prepare`): which entry names a copy may write, and when a staged bundle may
 * replace the installed one.
 */
object BundleRules {

    /** The manifest at a prepared bundle's root; a bundle is complete only with it. */
    const val MARKER = "horizon-resources.json"

    /** Why an import fails when the source or the staged copy has no [MARKER] at its root. */
    const val NO_MARKER = "the source has no $MARKER at its root"

    /**
     * Whether [relativePath] is a safe entry name to copy below a root: relative (no leading
     * `/` or drive letter) and without a `..` segment. Backslashes are read as separators.
     */
    fun safe(relativePath: String): Boolean {
        val path = relativePath.replace('\\', '/')
        if (path.startsWith("/")) return false
        if (path.length > 2 && path[1] == ':' && path[2] == '/') return false
        return path.split('/').none { it == ".." }
    }

    /** Whether [root] holds a [MARKER] file directly. */
    fun complete(root: File): Boolean = File(root, MARKER).isFile

    /**
     * Replaces [bundle] with [staging], which must be [complete]: the old bundle is kept as
     * [previous] until the new one is in place and is deleted then.
     */
    fun promote(staging: File, bundle: File, previous: File) {
        if (!complete(staging)) throw IOException(NO_MARKER)
        previous.deleteRecursively()
        if (bundle.exists() && !bundle.renameTo(previous)) {
            throw IOException("cannot move the old bundle aside")
        }
        if (!staging.renameTo(bundle)) {
            if (previous.exists()) previous.renameTo(bundle)
            throw IOException("cannot move the new bundle into place")
        }
        previous.deleteRecursively()
    }
}
