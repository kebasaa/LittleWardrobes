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
    fun lightSchemeMeetsWcagAa() = check("light", LightColors, LightLook)

    @Test
    fun darkSchemeMeetsWcagAa() = check("dark", DarkColors, DarkLook)

    /**
     * The colours of the children bring their own text colours, so this also holds with Android's dynamic colours,
     * where only the page around them changes.
     */
    @Test
    fun theColoursOfTheChildrenMeetWcagAa() {
        listOf("light" to LightLook, "dark" to DarkLook).forEach { (name, look) ->
            look.profiles.forEachIndexed { index, colors ->
                assertContrast(name, "name on colour $index", colors.content to colors.container, 4.5)
                assertContrast(name, "detail on colour $index", colors.detail to colors.container, 4.5)
                assertContrast(name, "size tag on colour $index", colors.content to colors.tag, 4.5)
            }
            assertEquals(look.profiles.size, look.profiles.map { it.container }.distinct().size)
            assertContrast(name, "selected size", look.onSelectedTag to look.selectedTag, 4.5)
            assertContrast(name, "complete row", look.onDone to look.done, 4.5)
            assertContrast(name, "button of a complete row", look.onDone to look.doneControl, 4.5)
        }
    }

    /** More children than colours: they start again. */
    @Test
    fun everyChildHasAColour() {
        val colors = LightLook.profiles
        assertEquals(colors.first(), LightLook.profile(colors.size))
        assertEquals(colors[1], LightLook.profile(colors.size + 1))
        assertEquals(LightLook.profiles.size, DarkLook.profiles.size)
    }

    private fun check(name: String, s: ColorScheme, look: LookColors) {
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
        assertContrast(name, "name in a complete row", s.onSurface to look.done, 4.5)
        assertContrast(name, "detail in a complete row", s.onSurfaceVariant to look.done, 4.5)
        assertContrast(name, "round button", s.onSurface to s.outlineVariant, 4.5)
        assertContrast(name, "values on the curves", s.primary to look.curveInner, 3.0)
        assertContrast(name, "middle curve", s.secondary to look.curveInner, 3.0)
        assertContrast(name, "typical range on its bar", look.typicalRange to s.outlineVariant, 3.0)
        assertContrast(name, "drawings on the page", look.drawingOutline to s.surface, 3.0)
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
