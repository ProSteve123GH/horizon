package dev.horizon.android.install

import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import dev.horizon.android.core.install.BundleRules
import dev.horizon.android.core.install.GameLayout
import dev.horizon.android.data.InstallPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipFile

/**
 * Downloads or imports the official 26.3 game files into [InstallPaths.source], and imports a
 * prepared resources bundle into [InstallPaths.bundle].
 *
 * It is app-scoped: a download keeps running when the Install screen goes away. One download,
 * import or prepare runs at a time; [cancel] stops it (downloaded part files stay for a resume).
 */
class InstallRepository(
    context: Context,
    private val paths: InstallPaths,
    private val api: MojangApi = MojangApi(),
    private val downloader: Downloader = Downloader(),
    private val importer: Importer = Importer(context.applicationContext, paths),
) {

    /** The application's assets: the engine data baked into the APK. */
    private val assets: AssetManager = context.applicationContext.assets

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)

    /** The running download, import or prepare, or the last result. */
    val state: StateFlow<InstallState> = _state.asStateFlow()

    private var job: Job? = null

    /** Bumped when a run starts, so an older run's ending cannot overwrite a newer state. */
    @Volatile
    private var generation = 0

    /** Whether a download, import or prepare is running. */
    val busy: Boolean get() = job?.isActive == true

    /** Re-reads what `source` holds; does nothing while a run is in flight. */
    fun refresh() {
        if (busy) return
        val current = generation
        scope.launch {
            val bytes = paths.sourceBytes()
            if (current == generation && !busy) {
                _state.value = if (bytes > 0L) InstallState.Done(bytes) else InstallState.Idle
            }
        }
    }

    /** Downloads 26.3 from Mojang: the version JSON, client jar, asset index and asset objects. */
    fun download() {
        start {
            _state.value = InstallState.Downloading(0f, "Reading Mojang's version list")
            val version = api.version()
            paths.ensure()
            writeVersionJson(version)
            val done = AtomicLong(0L)
            val total = version.totalSize.coerceAtLeast(1L)

            val jar = version.clientJar
            downloader.download(jar.url, paths.clientJar, jar.sha1, jar.sizeOrNull(),
                tracker(done, total, "Downloading ${version.id}.jar", jar.size))

            val index = version.assetIndex
            val indexFile = paths.assetIndex
            downloader.download(index.url, indexFile, index.sha1, index.sizeOrNull(),
                tracker(done, total, "Downloading the asset index", index.size))

            val assets = objects(indexFile.readText()).values.associateBy { it.hash }
            val permits = Semaphore(MAX_PARALLEL_DOWNLOADS)
            coroutineScope {
                for ((hash, asset) in assets) {
                    launch {
                        permits.withPermit {
                            val file = File(paths.source, GameLayout.objectPath(hash))
                            val progress = tracker(done, total, "Downloading assets", asset.size)
                            downloader.download(objectUrl(hash), file, hash, asset.size, progress)
                        }
                    }
                }
            }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /** Imports the kept files of the SAF tree at [uri] (a `.minecraft` folder). */
    fun importFolder(uri: Uri) {
        start {
            _state.value = InstallState.Importing(0f, "Reading the folder")
            importer.folder(uri) { fraction, message -> _state.value = InstallState.Importing(fraction, message) }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /** Imports the kept files of the ZIP at [uri]. */
    fun importZip(uri: Uri) {
        start {
            _state.value = InstallState.Importing(0f, "Reading the ZIP")
            importer.zip(uri) { fraction, message -> _state.value = InstallState.Importing(fraction, message) }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /**
     * Imports a prepared resources bundle (made on a desktop by `horizon-prepare`) from the SAF
     * tree or ZIP at [uri] into [InstallPaths.bundle]. Files are staged first; the old bundle is
     * replaced only once the new one is complete.
     */
    fun importBundle(uri: Uri, zip: Boolean) {
        start {
            _state.value = InstallState.Importing(
                0f,
                if (zip) "Reading the bundle ZIP" else "Reading the bundle folder",
            )
            val staging = paths.bundleStaging
            val progress: (Float, String) -> Unit = { fraction, message ->
                _state.value = InstallState.Importing(fraction, message)
            }
            staging.deleteRecursively()
            try {
                if (zip) {
                    importer.bundleZip(uri, staging, progress)
                } else {
                    importer.bundleFolder(uri, staging, progress)
                }
                BundleRules.promote(staging, paths.bundle, paths.bundlePrevious)
            } finally {
                staging.deleteRecursively()
            }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /**
     * Assembles the resources bundle from the downloaded files and the engine data, through the
     * installer library ([NativeInstall]). Progress arrives as [InstallState.Preparing]; the run
     * ends [InstallState.Done] (the source folder re-read, so the bundle shows as prepared) or
     * [InstallState.Failed].
     */
    fun prepare() {
        start {
            if (!NativeInstall.available) {
                _state.value = InstallState.Failed("the installer library is missing")
                return@start
            }
            val engineData = File(paths.engine, ENGINE_DATA)
            if (!engineData.isFile && !extractEngineData(engineData)) {
                return@start
            }
            // The installer library reads research-lock.json from the engine root.
            val engineRoot = File(paths.engine, ENGINE_ROOT)
            extractResearchLock(engineData, engineRoot)
            val request = JSONObject()
                .put("schema", 1)
                .put("root", engineRoot.absolutePath)
                .put("minecraftDir", paths.source.absolutePath)
                .put("engineData", engineData.absolutePath)
                .put("output", paths.bundle.absolutePath)
                .put("extras", true)
                .toString()
            _state.value = InstallState.Preparing(0f, "Preparing the bundle")
            // This block runs on Dispatchers.IO (the scope's dispatcher). The native call is
            // blocking and cannot be interrupted, so cancel() also stops it from its side.
            val reply: String? = NativeInstall.prepare(request) { fraction, message ->
                _state.value = InstallState.Preparing(fraction, message)
            }
            // A cancel during the native call is honoured once it returns.
            ensureActive()
            val result = reply?.let { JSONObject(it) }
            if (result == null) {
                _state.value = InstallState.Failed("the installer gave no reply")
            } else if (result.optBoolean("ok")) {
                _state.value = InstallState.Done(paths.sourceBytes())
            } else {
                _state.value = InstallState.Failed(result.optString("error", "the install failed"))
            }
        }
    }

    /**
     * Copies the engine data baked into the APK ([ENGINE_DATA]) to [engineData], once: the asset
     * is the exporters' output and the manifest, baked by tools/android_engine_data.py. Returns
     * whether the file is there; a build without the asset leaves an [InstallState.Failed].
     */
    private suspend fun extractEngineData(engineData: File): Boolean = withContext(Dispatchers.IO) {
        try {
            assets.open(ENGINE_DATA).use { input ->
                engineData.parentFile?.mkdirs()
                val part = File(engineData.path + ".part")
                part.outputStream().use { output -> input.copyTo(output) }
                if (!part.renameTo(engineData)) {
                    engineData.delete()
                    check(part.renameTo(engineData)) { "cannot write $engineData" }
                }
            }
            true
        } catch (e: FileNotFoundException) {
            _state.value = InstallState.Failed("engine data is not baked into this build yet")
            false
        }
    }

    /**
     * Copies research-lock.json out of [engineData] into [root], where the installer library
     * reads it. Engine data baked before the lock was packed has no such entry: that is skipped.
     */
    private suspend fun extractResearchLock(engineData: File, root: File) {
        withContext(Dispatchers.IO) {
            ZipFile(engineData).use { zip ->
                val entry = zip.getEntry(RESEARCH_LOCK) ?: return@use
                root.mkdirs()
                zip.getInputStream(entry).use { input ->
                    File(root, RESEARCH_LOCK).outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    /** Stops the running download, import or prepare; downloaded part files stay for a resume. */
    fun cancel() {
        if (_state.value is InstallState.Preparing) NativeInstall.cancel()
        job?.cancel()
    }

    /** Runs [block] as the single install job, mapping its outcome to [state]. */
    private fun start(block: suspend CoroutineScope.() -> Unit) {
        if (busy) return
        val current = ++generation
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                if (current == generation) _state.value = InstallState.Idle
                throw e
            } catch (e: Exception) {
                if (current == generation) {
                    _state.value = InstallState.Failed(e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /** A progress callback for one file: adds its bytes to the combined fraction and publishes it. */
    private fun tracker(done: AtomicLong, total: Long, message: String, size: Long): (Float) -> Unit {
        var last = 0L
        return { fraction ->
            val bytes = if (size > 0) (fraction * size).toLong() else 0L
            val now = done.addAndGet(bytes - last)
            last = bytes
            _state.value = InstallState.Downloading((now.toDouble() / total).toFloat().coerceIn(0f, 1f), message)
        }
    }

    /** Writes the raw version JSON where the game layout expects it. */
    private fun writeVersionJson(version: MojangVersion) {
        val file = paths.versionJson
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeText(version.json)
        if (!part.renameTo(file)) {
            file.delete()
            check(part.renameTo(file)) { "cannot write $file" }
        }
    }

    private fun objectUrl(hash: String): String = "$OBJECTS_URL/${hash.take(2)}/$hash"

    private fun Download.sizeOrNull(): Long? = size.takeIf { it > 0 }

    companion object {
        /** How many asset objects download at once during [download]. */
        const val MAX_PARALLEL_DOWNLOADS = 4

        /** The engine data baked into the APK, unpacked into [InstallPaths.engine]. */
        private const val ENGINE_DATA = "engine-data.zip"

        /** The folder under [InstallPaths.engine] the installer library's root files go to. */
        private const val ENGINE_ROOT = "root"

        /** Horizon's research lock, packed in [ENGINE_DATA] and read by the installer from the root. */
        private const val RESEARCH_LOCK = "research-lock.json"

        private const val OBJECTS_URL = "https://resources.download.minecraft.net"
    }
}
