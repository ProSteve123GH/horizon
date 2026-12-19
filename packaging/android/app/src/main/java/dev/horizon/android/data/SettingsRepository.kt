package dev.horizon.android.data

import android.content.Context
import java.io.File
import java.util.Properties

/** The launcher's color theme. */
enum class ThemePreference(val stored: String, val label: String) {
    /** Follow the device's dark mode. */
    SYSTEM("system", "System"),

    /** Always light. */
    LIGHT("light", "Light"),

    /** Always dark. */
    DARK("dark", "Dark");

    /** Whether this theme draws dark, given the device's own [systemDark] setting. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        /** The theme stored as [value], or [SYSTEM] for a missing or unknown one. */
        fun from(value: String?): ThemePreference = ThemePreference.entries.firstOrNull { it.stored == value } ?: SYSTEM
    }
}

/** The launcher's saved settings. */
data class LauncherSettings(
    /** The name used while no account is signed in. */
    val offlineName: String = DEFAULT_OFFLINE_NAME,
    /** The last server joined, if any. */
    val lastServer: String? = null,
    /** Whether downloads wait for Wi-Fi. */
    val wifiOnly: Boolean = true,
    /** The launcher's color theme; the game has its own. */
    val theme: ThemePreference = ThemePreference.SYSTEM,
) {
    companion object {
        /** The offline name before the player picks one. */
        const val DEFAULT_OFFLINE_NAME = "Player"
    }
}

/**
 * The launcher's settings, kept in `data/settings.properties` as `key=value` lines.
 *
 * The keys are `offlineName` (the name the game shows while no account is signed in),
 * `lastServer`, `wifiOnly` and `theme` (`system`, `light` or `dark`, see [ThemePreference]).
 * Missing keys read as [LauncherSettings]' defaults, so an older file keeps working.
 *
 * Reads and writes are synchronized, so the UI and background work can share one instance;
 * the launcher keeps a single one in `AppContainer`.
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
            theme = ThemePreference.from(properties.getProperty(KEY_THEME)),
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
        properties.setProperty(KEY_THEME, settings.theme.stored)
        file.outputStream().use { properties.store(it, null) }
    }

    private companion object {
        const val KEY_OFFLINE_NAME = "offlineName"
        const val KEY_LAST_SERVER = "lastServer"
        const val KEY_WIFI_ONLY = "wifiOnly"
        const val KEY_THEME = "theme"
    }
}
