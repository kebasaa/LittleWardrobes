package io.github.kebasaa.littlewardrobes

import android.app.UiModeManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kebasaa.littlewardrobes.ui.navigation.AppShell
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import io.github.kebasaa.littlewardrobes.ui.theme.colorSchemeFor
import io.github.kebasaa.littlewardrobes.ui.theme.systemPrefersDark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The single activity: the app shell in the theme the user chose (work_plan.md GEN-09). */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearanceStore = (application as LittleWardrobesApp).container.appearanceStore
        // Read the stored theme before the first frame (a few-byte file), so the app never
        // starts in the wrong theme and then flips.
        val initial = runBlocking { appearanceStore.settings.first() }
        applyNightModeToSystem(initial.themeMode)

        setContent {
            val settings by appearanceStore.settings.collectAsStateWithLifecycle(initialValue = initial)
            val darkTheme = settings.themeMode.isDark(systemPrefersDark())

            // System bar icons and the window behind Compose follow the app's theme, not only
            // the system's.
            val background = colorSchemeFor(darkTheme, settings.dynamicColor, this).background.toArgb()
            DisposableEffect(darkTheme, background) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { darkTheme },
                )
                window.setBackgroundDrawable(ColorDrawable(background))
                onDispose {}
            }
            LaunchedEffect(settings.themeMode) { applyNightModeToSystem(settings.themeMode) }

            LittleWardrobesTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                AppShell()
            }
        }
    }

    /**
     * Android 12+: tells the system the app's night mode, so the system splash screen at the
     * next start already matches the chosen theme (work_plan.md B2). Android 8-11 have no such
     * setting; there the starting window follows the system's light/dark until the first frame.
     */
    private fun applyNightModeToSystem(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
            uiModeManager.setApplicationNightMode(
                when (mode) {
                    // AUTO = no override: the app follows the system setting.
                    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                },
            )
        }
    }

    private companion object {
        // The navigation bar scrims of androidx.activity's default edge-to-edge style.
        val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
