package dev.horizon.android.install

import dev.horizon.android.core.model.MinecraftVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One file Mojang's metadata points at. */
data class Download(
    /** The https URL, on one of Mojang's hosts. */
    val url: String,
    /** The file's SHA-1, when the metadata gives one. */
    val sha1: String? = null,
    /** The size in bytes, or -1 when unknown. */
    val size: Long = -1L,
)

/** The files of one Minecraft version, from Mojang's public metadata. */
data class MojangVersion(
    /** The version id, such as `26.3`. */
    val id: String,
    /** The client jar. */
    val clientJar: Download,
    /** The asset index file. */
    val assetIndex: Download,
    /** The asset index's id, such as `34`. */
    val assetIndexId: String,
    /** The bytes of the client jar, the asset index and every asset object. */
    val totalSize: Long,
    /** The raw version JSON, written as `versions/<id>/<id>.json`. */
    val json: String,
)

/** Reads Mojang's public version metadata; nothing is written to disk here. */
class MojangApi {

    /** The metadata of version [id]: its client jar, asset index and total size. */
    suspend fun version(id: String = MinecraftVersion.TARGET): MojangVersion = withContext(Dispatchers.IO) {
        val manifest = JSONObject(MojangHttp.text(MANIFEST_URL))
        val versions = manifest.getJSONArray("versions")
        val entry = (0 until versions.length())
            .map { versions.getJSONObject(it) }
            .firstOrNull { it.getString("id") == id }
            ?: throw IOException("version $id is not in Mojang's version list")
        parse(id, MojangHttp.text(entry.getString("url")))
    }

    private fun parse(id: String, json: String): MojangVersion {
        val root = JSONObject(json)
        val client = download(root.getJSONObject("downloads").getJSONObject("client"))
        val index = root.getJSONObject("assetIndex")
        val indexDownload = download(index)
        return MojangVersion(
            id = root.optString("id", id),
            clientJar = client,
            assetIndex = indexDownload,
            assetIndexId = index.getString("id"),
            // The index's totalSize is every asset object; add the two files around them.
            totalSize = client.size + indexDownload.size + index.optLong("totalSize", 0L),
            json = json,
        )
    }

    private fun download(json: JSONObject): Download = Download(
        url = json.getString("url"),
        sha1 = json.optString("sha1").ifBlank { null },
        size = json.optLong("size", -1L),
    )

    companion object {
        /** Mojang's version list. */
        const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    }
}

/** The hosts the launcher may download from. */
internal object MojangHosts {

    /** Mojang's metadata, data and resource hosts. */
    val ALLOWED: Set<String> = setOf(
        "piston-meta.mojang.com",
        "piston-data.mojang.com",
        "resources.download.minecraft.net",
    )

    /** [url] parsed, after checking it is https on an allowed host; the error names the host. */
    fun url(url: String): URL {
        val parsed = URL(url)
        require(parsed.protocol == "https") { "refusing to download over ${parsed.protocol}: $url" }
        require(parsed.host in ALLOWED) { "refusing to download from ${parsed.host}: not a Mojang host" }
        return parsed
    }
}

/** HTTPS to Mojang's hosts, following redirects only while they stay there. */
internal object MojangHttp {

    private const val TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT = "HorizonAndroid/1.0"
    private val REDIRECTS = setOf(301, 302, 303, 307, 308)

    /** Opens [url]; [rangeFrom] asks the server to resume a file after that many bytes. */
    fun open(url: String, rangeFrom: Long = 0L): HttpURLConnection {
        var current = url
        for (hop in 0..MAX_REDIRECTS) {
            val parsed = MojangHosts.url(current)
            val connection = parsed.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (rangeFrom > 0L) connection.setRequestProperty("Range", "bytes=$rangeFrom-")
            val location = connection.getHeaderField("Location")
            if (connection.responseCode in REDIRECTS && location != null) {
                connection.disconnect()
                current = URL(parsed, location).toString()
                continue
            }
            return connection
        }
        throw IOException("too many redirects from $url")
    }

    /** The body of [url] as text. */
    fun text(url: String): String {
        val connection = open(url)
        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("HTTP ${connection.responseCode} for $url")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
