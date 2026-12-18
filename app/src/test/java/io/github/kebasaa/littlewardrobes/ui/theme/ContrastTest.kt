package io.github.kebasaa.littlewardrobes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.ui.common.avatarColors
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Both palettes meet WCAG AA: 4.5:1 for text, 3:1 for outlines (work_plan.md B2, GEN-08). */
@RunWith(RobolectricTestRunner::class)
class ContrastTest {

    @Test
    fun lightSchemeMeetsWcagAa() = check("light", LightColors)

    @Test
    fun darkSchemeMeetsWcagAa() = check("dark", DarkColors)

    private fun check(name: String, s: ColorScheme) {
        val text = listOf(
            "onPrimary on primary" to (s.onPrimary to s.primary),
            "onPrimaryContainer on primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "onSecondary on secondary" to (s.onSecondary to s.secondary),
            "onSecondaryContainer on secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "onTertiary on tertiary" to (s.onTertiary to s.tertiary),
            "onTertiaryContainer on tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
            "onBackground on background" to (s.onBackground to s.background),
            "onSurface on surface" to (s.onSurface to s.surface),
            "onSurfaceVariant on surface" to (s.onSurfaceVariant to s.surface),
            "onSurfaceVariant on surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
            "onSurface on surfaceContainer" to (s.onSurface to s.surfaceContainer),
            "onSurfaceVariant on surfaceContainer" to (s.onSurfaceVariant to s.surfaceContainer),
            "onSurfaceVariant on surfaceContainerHighest" to (s.onSurfaceVariant to s.surfaceContainerHighest),
            "primary on surface" to (s.primary to s.surface),
            "primary on surfaceContainer" to (s.primary to s.surfaceContainer),
            "onError on error" to (s.onError to s.error),
            "onErrorContainer on errorContainer" to (s.onErrorContainer to s.errorContainer),
            "inverseOnSurface on inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
        )
        text.forEach { (label, pair) -> assertContrast(name, label, pair, 4.5) }
        assertContrast(name, "outline on surface", s.outline to s.surface, 3.0)
        val avatars = (Gender.entries + null).associateWith { s.avatarColors(it) }
        avatars.forEach { (gender, colors) ->
            assertContrast(name, "baby icon ($gender)", colors.icon to colors.background, 3.0)
        }
        // Girl, boy, and one for neutral and not known.
        assertEquals(3, avatars.values.map { it.background }.distinct().size)
    }

    private fun assertContrast(scheme: String, label: String, pair: Pair<Color, Color>, minimum: Double) {
        val ratio = contrast(pair.first, pair.second)
        assertTrue("$scheme: $label is %.2f:1, needs %.1f:1".format(ratio, minimum), ratio >= minimum)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return max(la, lb) / min(la, lb)
    }
}
