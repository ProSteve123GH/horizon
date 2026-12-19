package dev.horizon.android.install

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dev.horizon.android.core.install.BundleRules
import dev.horizon.android.core.install.GameLayout
import dev.horizon.android.core.install.ImportRules
import dev.horizon.android.data.InstallPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Copies the official game files out of the player's own `.minecraft` folder, read through the
 * Storage Access Framework, or out of a ZIP of it, into [InstallPaths.source], and a prepared
 * resources bundle into a staging folder.
 *
 * Only [ImportRules.keep] files are copied from the game folder. Every destination is checked
 * to stay under its root, and no single file may exceed [MAX_ENTRY] bytes.
 */
class Importer(private val context: Context, private val paths: InstallPaths) {

    /** Imports from the SAF tree at [uri]; [progress] gets a fraction and the current path. */
    suspend fun folder(uri: Uri, progress: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("cannot read $uri")
        val files = mutableListOf<Pair<DocumentFile, String>>()
        collect(root, "", files)
        val total = files.size.coerceAtLeast(1)
        files.forEachIndexed { position, (document, path) ->
            currentCoroutineContext().ensureActive()
            progress(position.toFloat() / total, path)
            if (!ImportRules.keep(path)) return@forEachIndexed
            val target = target(paths.source, path, "the game folder")
            val size = document.length()
            if (size > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
            if (matches(target, path, size)) return@forEachIndexed
            val input = context.contentResolver.openInputStream(document.uri)
                ?: throw IOException("cannot open $path")
            input.use { copy(it, target, path, size) }
        }
        progress(1f, "Imported")
    }

    /** Imports the kept files of the ZIP at [uri], copied to the cache first. */
    suspend fun zip(uri: Uri, progress: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        val cached = File(context.cacheDir, "import.zip")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open $uri")
            input.use { source -> FileOutputStream(cached).use { source.copyTo(it) } }
            ZipFile(cached).use { zip ->
                val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                val total = entries.size.coerceAtLeast(1)
                entries.forEachIndexed { position, entry ->
                    currentCoroutineContext().ensureActive()
                    val path = entry.name.replace('\\', '/')
                    progress(position.toFloat() / total, path)
                    if (!ImportRules.keep(path)) return@forEachIndexed
                    if (entry.size > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
                    val target = target(paths.source, path, "the game folder")
                    if (entry.size >= 0 && matches(target, path, entry.size)) {
                        return@forEachIndexed
                    }
                    zip.getInputStream(entry).use { copy(it, target, path, entry.size) }
                }
            }
        } finally {
            cached.delete()
        }
        progress(1f, "Imported")
    }

    /** Copies the prepared bundle of the SAF tree at [uri] into [staging]. */
    suspend fun bundleFolder(uri: Uri, staging: File, progress: (Float, String) -> Unit): Unit =
        withContext(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("cannot read $uri")
            if (root.findFile(BundleRules.MARKER)?.isFile != true) {
                throw IOException(BundleRules.NO_MARKER)
            }
            val files = mutableListOf<Pair<DocumentFile, String>>()
            collect(root, "", files)
            val entries = files.map { (document, path) ->
                Entry(path, document.length().takeIf { it > 0 } ?: -1L) {
                    context.contentResolver.openInputStream(document.uri)
                        ?: throw IOException("cannot open $path")
                }
            }
            copyEntries(entries, staging, progress)
        }

    /** Copies the prepared bundle of the ZIP at [uri] into [staging], through the cache. */
    suspend fun bundleZip(uri: Uri, staging: File, progress: (Float, String) -> Unit): Unit =
        withContext(Dispatchers.IO) {
            val cached = File(context.cacheDir, "bundle.zip")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("cannot open $uri")
                input.use { source -> FileOutputStream(cached).use { source.copyTo(it) } }
                ZipFile(cached).use { zip ->
                    val files = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                    if (files.none { it.name.replace('\\', '/') == BundleRules.MARKER }) {
                        throw IOException(BundleRules.NO_MARKER)
                    }
                    val entries = files.map { entry ->
                        Entry(entry.name, entry.size) { zip.getInputStream(entry) }
                    }
                    copyEntries(entries, staging, progress)
                }
            } finally {
                cached.delete()
            }
        }

    /** One file of a bundle: its path, its size (-1 when unknown) and how to open it. */
    private class Entry(val path: String, val size: Long, val open: () -> InputStream)

    /**
     * Copies [entries] under [staging], reporting the fraction of entries handled. Unsafe
     * paths and files past [MAX_ENTRY] are refused, and files already there with the same
     * size (and, for asset objects, the same SHA-1) are skipped.
     */
    private suspend fun copyEntries(
        entries: List<Entry>,
        staging: File,
        progress: (Float, String) -> Unit,
    ) {
        val total = entries.size.coerceAtLeast(1)
        entries.forEachIndexed { position, entry ->
            currentCoroutineContext().ensureActive()
            val path = entry.path.replace('\\', '/')
            progress(position.toFloat() / total, path)
            if (!BundleRules.safe(path)) throw IOException("$path is not a safe path")
            if (entry.size > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
            val target = target(staging, path, "the bundle folder")
            if (entry.size >= 0 && target.isFile && target.length() == entry.size) {
                return@forEachIndexed
            }
            entry.open().use { copy(it, target, path, entry.size) }
        }
        progress(1f, "Imported")
    }

    /** Lists every file under [directory], with its path relative to the tree's root. */
    private suspend fun collect(
        directory: DocumentFile,
        prefix: String,
        out: MutableList<Pair<DocumentFile, String>>,
    ) {
        for (child in directory.listFiles()) {
            currentCoroutineContext().ensureActive()
            val name = child.name ?: continue
            val path = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) collect(child, path, out) else if (child.isFile) out += child to path
        }
    }

    /** The destination of [relativePath] under [root], refused when it would leave [root]. */
    private fun target(root: File, relativePath: String, what: String): File {
        val base = root.canonicalFile
        val target = File(base, relativePath).canonicalFile
        if (!target.path.startsWith(base.path + File.separator)) {
            throw IOException("$relativePath escapes $what")
        }
        return target
    }

    /**
     * Whether [target] already holds the file at [path]: its size matches and, for an asset
     * object (`assets/objects/<xx>/<sha1>`), its SHA-1 too, so a same-size but different file
     * is copied over instead of skipped.
     */
    private fun matches(target: File, path: String, size: Long): Boolean {
        if (!target.isFile || size < 0 || target.length() != size) return false
        val hash = assetHash(path) ?: return true
        return digest(target).equals(hash, ignoreCase = true)
    }

    /** The SHA-1 named by an `assets/objects/<xx>/<sha1>` path, or null for any other path. */
    private fun assetHash(path: String): String? {
        val parts = path.split('/')
        if (parts.size != 4 || parts[0] != "assets" || parts[1] != "objects") return null
        val hash = parts[3]
        if (!GameLayout.isSha1Hex(hash) || !hash.startsWith(parts[2])) return null
        return hash
    }

    /** [file]'s SHA-1 as 40 lowercase hex digits. */
    private fun digest(file: File): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sha1.update(buffer, 0, read)
            }
        }
        return sha1.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** Copies [input] into [target] through a part file, failing past [MAX_ENTRY] bytes. */
    private suspend fun copy(input: InputStream, target: File, path: String, expected: Long) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        try {
            var copied = 0L
            FileOutputStream(part).use { output ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
                    output.write(buffer, 0, read)
                }
            }
            if (expected > 0 && copied != expected) throw IOException("$path: $copied of $expected bytes")
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) throw IOException("cannot write $target")
            }
        } finally {
            part.delete()
        }
    }

    companion object {
        /** The largest file the launcher imports from a folder or ZIP. */
        const val MAX_ENTRY: Long = 512L * 1024 * 1024

        private const val BUFFER = 64 * 1024
    }
}
