package dev.horizon.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.horizon.android.designsystem.HorizonTheme

/** The launcher window: Compose UI only, in the main process. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // One settings instance for the process: the theme written on the Settings screen is
        // the one this window reads.
        val settings = (application as HorizonApplication).container.settings
        val savedTheme = settings.read().theme
        setContent {
            var theme by remember { mutableStateOf(savedTheme) }
            HorizonTheme(darkTheme = theme.isDark(isSystemInDarkTheme())) {
                HorizonApp(
                    theme = theme,
                    onThemeChange = { chosen ->
                        theme = chosen
                        settings.write(settings.read().copy(theme = chosen))
                    },
                )
            }
        }
    }
}
