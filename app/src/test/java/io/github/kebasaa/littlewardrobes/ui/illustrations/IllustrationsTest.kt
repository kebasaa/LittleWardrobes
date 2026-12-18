package io.github.kebasaa.littlewardrobes.ui.illustrations

import android.content.Context
import android.graphics.drawable.VectorDrawable
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.NEUTRAL_ILLUSTRATION
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
}

/** The resource ID of a drawing by its name, 0 if there is none. */
internal fun Context.illustrationId(name: String): Int =
    // Not packageName: the debug build has another application ID than the resources' package.
    resources.getIdentifier(name, "drawable", resources.getResourcePackageName(R.string.app_name))
