package io.github.kebasaa.littlewardrobes.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * The app's Material 3 theme: the logo's palette in light or dark (work_plan.md B2 "Branding"),
 * or Android's dynamic colours on Android 12+ when the user turns them on (off by default). What Material 3 has no
 * role for, such as the colours of the children, is in [LookColors].
 */
@Composable
fun LittleWardrobesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = themeMode.isDark(systemPrefersDark())
    CompositionLocalProvider(LocalLook provides if (darkTheme) DarkLook else LightLook) {
        MaterialTheme(
            colorScheme = colorSchemeFor(darkTheme, dynamicColor, LocalContext.current),
            shapes = LittleWardrobesShapes,
            typography = LittleWardrobesTypography,
            content = content,
        )
    }
}

/**
 * Whether the phone is set to dark. Android 8 and 9 have no system dark mode, so there
 * "System default" means light (work_plan.md B2).
 */
@Composable
fun systemPrefersDark(): Boolean = systemHasDarkMode() && isSystemInDarkTheme()

/** Android 10+ has a system-wide dark mode. */
fun systemHasDarkMode(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/** Android 12+ offers dynamic (wallpaper) colours. */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
fun dynamicColorAvailable(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** The colour scheme for the resolved light/dark state; dynamic colour only where available. */
fun colorSchemeFor(darkTheme: Boolean, dynamicColor: Boolean, context: Context): ColorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    darkTheme -> DarkColors
    else -> LightColors
}

/** Rounder than Material's defaults, for the logo's soft, friendly look. */
private val LittleWardrobesShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
