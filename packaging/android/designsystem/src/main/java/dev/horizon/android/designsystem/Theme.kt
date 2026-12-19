package dev.horizon.android.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Horizon's Material 3 theme.
 *
 * The device's wallpaper palette is used on Android 12+; below that the Horizon violet
 * schemes in Color.kt stand in.
 *
 * @param darkTheme Whether to draw the dark scheme. It defaults to the device's setting;
 *   the launcher reads its stored theme preference and passes the result in.
 */
@Composable
fun HorizonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HorizonTypography,
        shapes = HorizonShapes,
        content = content,
    )
}
