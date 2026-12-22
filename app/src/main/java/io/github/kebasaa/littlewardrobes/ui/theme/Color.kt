package io.github.kebasaa.littlewardrobes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Brand colours, sampled from img/logo.png and img/banner.png (work_plan.md B2 "Branding").
// For illustrations and accents; text and controls use the schemes below, whose tones are
// derived from these hues so that every text/background pair meets WCAG AA (ContrastTest).
val BrandCream = Color(0xFFF7EFE3)
val BrandBlue = Color(0xFF608696)
val BrandSage = Color(0xFF7C9469)
val BrandMustard = Color(0xFFE9B556)
val BrandBrown = Color(0xFF745842)

/** Blue primary, sage secondary, mustard tertiary, a nearly white page, cream containers, warm brown text. */
internal val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF42697A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE3EC),
    onPrimaryContainer = Color(0xFF0F3040),
    inversePrimary = Color(0xFFA6CBDC),
    secondary = Color(0xFF53663C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E6C3),
    onSecondaryContainer = Color(0xFF18280B),
    tertiary = Color(0xFF765710),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5D58F),
    onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFFFFDF9),
    onBackground = Color(0xFF2B241D),
    surface = Color(0xFFFFFDF9),
    onSurface = Color(0xFF2B241D),
    surfaceVariant = Color(0xFFEAE0D1),
    onSurfaceVariant = Color(0xFF5C5145),
    surfaceTint = Color(0xFF42697A),
    inverseSurface = Color(0xFF3A322A),
    inverseOnSurface = Color(0xFFFAF0E4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF7F7467),
    outlineVariant = Color(0xFFE2D8C9),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFDF9),
    surfaceContainer = Color(0xFFF5EFE4),
    surfaceContainerHigh = Color(0xFFF1EADD),
    surfaceContainerHighest = Color(0xFFEDE4D5),
    surfaceContainerLow = Color(0xFFFAF6EE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE2D8C9),
)

/** The same hues on warm dark brown-grey surfaces (not pure black), accents lightened. */
internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFA6CBDC),
    onPrimary = Color(0xFF0A3341),
    primaryContainer = Color(0xFF2C5161),
    onPrimaryContainer = Color(0xFFCFE3EC),
    inversePrimary = Color(0xFF42697A),
    secondary = Color(0xFFB7CD9A),
    onSecondary = Color(0xFF253516),
    secondaryContainer = Color(0xFF3C4F28),
    onSecondaryContainer = Color(0xFFD9E6C3),
    tertiary = Color(0xFFEEC46B),
    onTertiary = Color(0xFF3F2E00),
    tertiaryContainer = Color(0xFF5B4200),
    onTertiaryContainer = Color(0xFFFFDF9E),
    background = Color(0xFF1D1915),
    onBackground = Color(0xFFEDE3D6),
    surface = Color(0xFF1D1915),
    onSurface = Color(0xFFEDE3D6),
    surfaceVariant = Color(0xFF4E4539),
    onSurfaceVariant = Color(0xFFC9BDAC),
    surfaceTint = Color(0xFFA6CBDC),
    inverseSurface = Color(0xFFEDE3D6),
    inverseOnSurface = Color(0xFF352F29),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF9C9081),
    outlineVariant = Color(0xFF4E4539),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF443D36),
    surfaceContainer = Color(0xFF2B2620),
    surfaceContainerHigh = Color(0xFF342E27),
    surfaceContainerHighest = Color(0xFF3D362F),
    surfaceContainerLow = Color(0xFF231E19),
    surfaceContainerLowest = Color(0xFF171310),
    surfaceDim = Color(0xFF1D1915),
)
