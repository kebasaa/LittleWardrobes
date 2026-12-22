package io.github.kebasaa.littlewardrobes.ui.illustrations

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.VectorDrawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.NEUTRAL_ILLUSTRATION
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.theme.BrandBrown
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The catalogue names its drawings in a CSV, where the compiler cannot check them (work_plan.md B10). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IllustrationsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val catalogue = InventoryCatalogueLoader.load(context.assets, SizeSlots.load(context.assets))

    /** Every name the app can ask for. */
    private val named: Set<String> =
        (catalogue.categories.map { it.illustration } + catalogue.items.map { it.illustration } + NEUTRAL_ILLUSTRATION)
            .toSet()

    @Test
    fun everyIllustrationInTheCatalogueIsADrawable() {
        assertEquals(emptyList<String>(), named.filter { context.illustrationId(it) == 0 })
    }

    /** A drawing left behind by a renamed or removed item. */
    @Test
    fun noIllustrationIsLeftOver() {
        val existing = R.drawable::class.java.fields.map { it.name }.filter { it.startsWith("ill_") }.toSet()

        assertTrue("No illustrations found", existing.isNotEmpty())
        assertEquals(emptySet<String>(), existing - named)
    }

    /** Vector drawables that Android can read, all of one size (ILL-04). */
    @Test
    fun allAreVectorDrawablesOf48Dp() {
        val size = (48 * context.resources.displayMetrics.density).toInt()
        named.forEach { name ->
            val id = context.illustrationId(name)
            assertNotEquals(name, 0, id)
            val drawable = context.getDrawable(id)
            assertTrue(name, drawable is VectorDrawable)
            assertEquals(name, size, drawable?.intrinsicWidth)
            assertEquals(name, size, drawable?.intrinsicHeight)
        }
    }

    /** Drawn by Android at 48 dp: with its brown outline, and with nothing behind it, so that the row shows through. */
    @Test
    @Config(qualifiers = "xhdpi")
    fun allAreDrawnWithAnOutlineAndNoTile() {
        val size = (48 * context.resources.displayMetrics.density).toInt()
        named.forEach { name ->
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val drawable = requireNotNull(context.getDrawable(context.illustrationId(name))) { "No drawable $name" }
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))

            val corners = listOf(1 to 1, size - 2 to 1, 1 to size - 2, size - 2 to size - 2)
            assertTrue("$name has a tile", corners.all { (x, y) -> bitmap.getPixel(x, y) ushr 24 == 0 })
            val pixels = IntArray(size * size)
            bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
            assertTrue("$name has no outline", pixels.any { isClose(BrandBrown, it) })
        }
    }

    private fun isClose(expected: Color, actual: Int): Boolean {
        val e = expected.toArgb()
        return listOf(16, 8, 0).all { shift -> abs((e shr shift and 0xFF) - (actual shr shift and 0xFF)) <= 3 }
    }
}

/** The resource ID of a drawing by its name, 0 if there is none. */
internal fun Context.illustrationId(name: String): Int =
    // Not packageName: the debug build has another application ID than the resources' package.
    resources.getIdentifier(name, "drawable", resources.getResourcePackageName(R.string.app_name))
