package dev.horizon.android.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * The player's "All files access", which lets the game use shared storage directly.
 *
 * It is granted in system settings, not by a runtime permission dialog, and it only
 * exists from Android 11 (API 30) on: below that the launcher keeps to its own folders.
 */
object StorageAccess {

    /** Whether the player granted "All files access"; false when the system has no such grant. */
    fun granted(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    /** Opens the system page where the player grants it to this app. */
    fun request(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val appPage = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        try {
            context.startActivity(appPage)
        } catch (_: ActivityNotFoundException) {
            // Some devices have no per-app page: the list of apps that can have it is the fallback.
            try {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (_: ActivityNotFoundException) {
                // No page for it at all (an OEM settings app without it): nothing more to open.
            }
        }
    }
}
