package dev.horizon.android.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Horizon violet, the launcher's brand color.
internal val Violet = Color(0xFF7C4DFF)
internal val VioletContainer = Color(0xFFEADDFF)
internal val VioletLight = Color(0xFFB69DF8)
internal val VioletDarkContainer = Color(0xFF452B7A)

/** Used on Android 11 and below, where dynamic color is not available. */
internal val LightColors = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = VioletContainer,
    onPrimaryContainer = Color(0xFF21005D),
)

internal val DarkColors = darkColorScheme(
    primary = VioletLight,
    onPrimary = Color(0xFF381E72),
    primaryContainer = VioletDarkContainer,
    onPrimaryContainer = VioletContainer,
)
