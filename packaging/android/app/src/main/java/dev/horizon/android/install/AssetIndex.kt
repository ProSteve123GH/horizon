package dev.horizon.android.install

import dev.horizon.android.core.install.GameLayout
import org.json.JSONObject

/** One entry of Mojang's asset index. */
data class AssetObject(
    /** The SHA-1, which is also the file name under `assets/objects`. */
    val hash: String,
    /** The size in bytes. */
    val size: Long,
)

/**
 * The `objects` map of a Mojang asset index, as asset name (`minecraft/sounds/...`) to object.
 * An index without objects gives an empty map; entries whose hash is not a SHA-1 are skipped.
 */
fun objects(json: String): Map<String, AssetObject> {
    val entries = JSONObject(json).optJSONObject("objects") ?: return emptyMap()
    val result = LinkedHashMap<String, AssetObject>(entries.length())
    for (name in entries.keys()) {
        val entry = entries.getJSONObject(name)
        val hash = entry.getString("hash")
        if (!GameLayout.isSha1Hex(hash)) continue
        result[name] = AssetObject(hash = hash, size = entry.getLong("size"))
    }
    return result
}
