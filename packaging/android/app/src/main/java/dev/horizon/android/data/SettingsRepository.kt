package dev.horizon.android.data

import android.content.Context
import java.io.File
import java.util.Properties

/** The launcher's saved settings. */
data class LauncherSettings(
    /** The name used while no account is signed in. */
    val offlineName: String = DEFAULT_OFFLINE_NAME,
    /** The last server joined, if any. */
    val lastServer: String? = null,
    /** Whether downloads wait for Wi-Fi. */
    val wifiOnly: Boolean = true,
) {
    companion object {
        /** The offline name before the player picks one. */
        const val DEFAULT_OFFLINE_NAME = "Player"
    }
}

/**
 * The launcher's settings, kept in `data/settings.properties`.
 *
 * Reads and writes are synchronized, so the UI and background work can share one instance.
 */
class SettingsRepository(context: Context) {

    private val file = File(context.filesDir, "settings.properties")

    /** The saved settings, with defaults for whatever is missing. */
    @Synchronized
    fun read(): LauncherSettings {
        val properties = Properties()
        if (file.isFile) {
            file.inputStream().use { properties.load(it) }
        }
        return LauncherSettings(
            offlineName = properties.getProperty(KEY_OFFLINE_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: LauncherSettings.DEFAULT_OFFLINE_NAME,
            lastServer = properties.getProperty(KEY_LAST_SERVER)?.takeIf { it.isNotBlank() },
            wifiOnly = properties.getProperty(KEY_WIFI_ONLY)?.toBooleanStrictOrNull() ?: true,
        )
    }

    /** Replaces the saved settings with [settings]. */
    @Synchronized
    fun write(settings: LauncherSettings) {
        file.parentFile?.mkdirs()
        val properties = Properties()
        properties.setProperty(KEY_OFFLINE_NAME, settings.offlineName)
        settings.lastServer?.let { properties.setProperty(KEY_LAST_SERVER, it) }
        properties.setProperty(KEY_WIFI_ONLY, settings.wifiOnly.toString())
        file.outputStream().use { properties.store(it, null) }
    }

    private companion object {
        const val KEY_OFFLINE_NAME = "offlineName"
        const val KEY_LAST_SERVER = "lastServer"
        const val KEY_WIFI_ONLY = "wifiOnly"
    }
}
