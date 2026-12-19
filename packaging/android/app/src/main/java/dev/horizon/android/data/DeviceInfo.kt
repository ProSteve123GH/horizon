package dev.horizon.android.data

import android.content.Context
import android.os.Build

/** The launcher's version name, from the APK. */
@Suppress("DEPRECATION") // The no-flags overload is the one minSdk 28 has.
fun appVersionName(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"

/** The device's maker and model, Android release and API level, for the About group. */
fun deviceInfo(): String =
    "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} · " +
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
