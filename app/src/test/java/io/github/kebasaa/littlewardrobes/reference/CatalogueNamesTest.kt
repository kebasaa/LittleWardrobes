package io.github.kebasaa.littlewardrobes.reference

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The catalogue files and strings_catalogue.xml have to match (work_plan.md B7, B10). */
@RunWith(RobolectricTestRunner::class)
class CatalogueNamesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val names = CatalogueNames(context)
    private val slots = SizeSlots.load(context.assets)
    private val catalogue = InventoryCatalogueLoader.load(context.assets, slots)

    @Test
    fun everyCategoryAndItemHasAName() {
        // A missing name throws and says which one it is.
        val categoryNames = catalogue.categories.map { names.category(it.key) }
        val itemNames = catalogue.items.map { names.item(it.key) }

        assertTrue((categoryNames + itemNames).none { it.isBlank() })
        assertEquals("Category names used twice", emptySet<String>(), usedTwice(categoryNames))
        assertEquals("Item names used twice", emptySet<String>(), usedTwice(itemNames))
    }

    @Test
    fun everySizeHasAnAgeLabel() {
        val labels = slots.all.map { names.ageLabel(it.key) }

        assertTrue(labels.none { it.isBlank() })
        assertEquals(emptySet<String>(), usedTwice(labels))
    }

    /** A string left behind by a renamed or removed key. */
    @Test
    fun noCatalogueStringLacksAKey() {
        val expected = catalogue.categories.map { "catalogue_category_" + it.key.replace('.', '_') } +
            catalogue.items.map { "catalogue_" + it.key.replace('.', '_') } +
            catalogue.items.map { "catalogue_aka_" + it.key.replace('.', '_') } +
            slots.all.map { "catalogue_size_" + it.key }
        val existing = R.string::class.java.fields.map { it.name }.filter { it.startsWith("catalogue_") }

        assertTrue("No catalogue strings found", existing.isNotEmpty())
        assertEquals(emptySet<String>(), existing.toSet() - expected.toSet())
    }

    @Test
    fun findsTheNamesByKey() {
        assertEquals("One-pieces", names.category("clothing.one_pieces"))
        assertEquals("Sleepsuit (footed)", names.item("clothing.sleepsuit_footed"))
        // A category and an item may share a key, but not a string.
        assertEquals("Socks & tights", names.category("clothing.socks"))
        assertEquals("Socks", names.item("clothing.socks"))
        assertTrue("Babygro" in names.alsoKnownAs("clothing.sleepsuit_footed"))
        assertTrue(names.alsoKnownAs("clothing.unknown").isEmpty())
        assertThrows(IllegalArgumentException::class.java) { names.item("clothing.unknown") }
    }

    @Test
    fun pairsTheTwoSizeSystems() {
        assertEquals("Newborn", names.ageLabel("eu56"))
        assertEquals("3–6 months", names.ageLabel("eu68"))
        assertEquals("18–24 months", names.ageLabel("eu92"))
        assertEquals("2–3 years", names.ageLabel("eu98"))
        assertEquals("15–16 years", names.ageLabel("eu176"))
    }

    private fun usedTwice(texts: List<String>): Set<String> =
        texts.groupBy { it }.filterValues { it.size > 1 }.keys
}
