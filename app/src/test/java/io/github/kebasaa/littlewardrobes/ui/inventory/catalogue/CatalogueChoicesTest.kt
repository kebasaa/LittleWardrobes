package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryCatalogueLoader
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.forSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What "Add items" offers, in which order, and what the search finds. */
@RunWith(RobolectricTestRunner::class)
class CatalogueChoicesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val catalogue = InventoryCatalogueLoader.load(context.assets, SizeSlots.load(context.assets))
    private val names = ChoiceNames(CatalogueNames(context))

    private fun itemId(key: String) = FixedIds.inventoryItem("child", key)

    private fun categoryId(key: String) = FixedIds.inventoryCategory("child", key)

    private fun choices(
        place: InventoryPlace = InventoryPlace("eu56", Season.SUMMER),
        ageMonths: Int = 0,
        categories: List<InventoryCategoryEntity> = emptyList(),
        items: List<InventoryItemEntity> = emptyList(),
        selected: Set<String> = emptySet(),
    ): List<CategoryChoices> = catalogueChoices("child", catalogue, place, ageMonths, categories, items, selected)

    private fun List<CategoryChoices>.keys(): List<String> = flatMap { it.items }.mapNotNull { it.builtIn?.key }

    private fun search(query: String, all: List<CategoryChoices> = choices()): List<String> =
        names.search(all, query).flatMap { it.items }.map { names.nameOf(it) }

    @Test
    fun suggestsWhatSuitsTheSizeAndShowsTheRestOnDemand() {
        val suggested = choices().suggested(showAll = false, always = emptySet()).keys()
        assertTrue("clothing.sleepsuit_footed" in suggested)
        // From size 74 on.
        assertFalse("clothing.cardigan" in suggested)
        assertFalse(suggested.any { it.startsWith("essential.") })

        val all = choices().suggested(showAll = true, always = emptySet()).keys()
        assertEquals(catalogue.items.filter { it.kind == InventoryKind.CLOTHING }.map { it.key }.toSet(), all.toSet())
    }

    @Test
    fun whatIsTypicalComesFirstThenWhatIsForTheSeason() {
        val tops = choices().first { it.builtIn?.key == "clothing.tops" }.items
        assertEquals(tops.sortedByDescending { it.isTypical }, tops)
        // Summer, then the one that is typical for the size but not for summer.
        assertEquals(
            listOf("clothing.t_shirt", "clothing.wrap_top", "clothing.long_sleeved_top"),
            tops.filter { it.isTypical }.mapNotNull { it.builtIn?.key },
        )
    }

    @Test
    fun aTickDoesNotMoveAnything() {
        val selected = setOf(itemId("clothing.cardigan"), itemId("clothing.long_sleeved_top"))
        assertEquals(choices().keys(), choices(selected = selected).keys())

        val marked = choices(selected = selected).flatMap { it.items }.filter { it.isSelected }.map { it.id }.toSet()
        assertEquals(selected, marked)
        // Not typical, but shown since it is there.
        val shown = choices(selected = selected).suggested(showAll = false, always = selected).keys()
        assertTrue("clothing.cardigan" in shown)
    }

    @Test
    fun essentialsGoByAge() {
        fun suggested(ageMonths: Int) =
            choices(InventoryPlace(), ageMonths).suggested(showAll = false, always = emptySet()).keys()

        assertTrue("essential.moses_basket" in suggested(0))
        assertTrue("essential.towel" in suggested(0))
        assertFalse("essential.step_stool" in suggested(0))
        assertFalse("essential.moses_basket" in suggested(24))
        assertTrue("essential.step_stool" in suggested(24))
        assertTrue(suggested(24).all { it.startsWith("essential.") })
    }

    @Test
    fun ownCategoriesAndItemsComeAfterTheCatalogue() {
        val dressingUp = InventoryCategoryEntity("own", "child", InventoryKind.CLOTHING, customName = "Dressing up")
        val empty = InventoryCategoryEntity("empty", "child", InventoryKind.CLOTHING, customName = "Empty")
        val cape = InventoryItemEntity("cape", "child", "own", customName = "Cape", illustrationKey = "ill_custom")
        val top = InventoryItemEntity(
            id = "top",
            childId = "child",
            categoryId = categoryId("clothing.tops"),
            customName = "Grandma's top",
            illustrationKey = "ill_custom",
        )
        val shown = choices(categories = listOf(dressingUp, empty), items = listOf(cape, top))
            .suggested(showAll = false, always = emptySet())

        assertEquals(listOf("Dressing up", "Empty"), shown.takeLast(2).map { names.nameOf(it) })
        assertEquals(listOf("cape"), shown[shown.size - 2].items.map { it.id })
        assertEquals("top", shown.first { it.builtIn?.key == "clothing.tops" }.items.last().id)
    }

    @Test
    fun aRenamedItemKeepsItsStandardNameInSight() {
        val renamed = InventoryItemEntity(
            id = itemId("clothing.cardigan"),
            childId = "child",
            categoryId = categoryId("clothing.knitwear"),
            builtInKey = "clothing.cardigan",
            customName = "Woolly",
            illustrationKey = "ill_cardigan",
        )
        val all = choices(items = listOf(renamed))
        val cardigan = all.flatMap { it.items }.first { it.id == renamed.id }
        assertEquals("Woolly", names.nameOf(cardigan))
        assertEquals("Cardigan", names.standardNameOf(cardigan))
        assertTrue("Woolly" in search("woolly", all))
        assertTrue("Woolly" in search("cardigan", all))

        val other = all.flatMap { it.items }.first { it.builtIn?.key == "clothing.jumper" }
        assertNull(names.standardNameOf(other))
    }

    @Test
    fun theSearchIgnoresCapitalsAccentsAndHyphens() {
        assertEquals("tshirt", "T-Shirt".forSearch())
        assertEquals("pique", "Piqué".forSearch())
        assertTrue("T-shirt" in search("TSHIRT"))
        assertTrue("T-shirt" in search("t-shirt "))
        // "Piqué shirt" is another name of the polo shirt, which is not typical for size 56.
        assertEquals(listOf("Polo shirt"), search("pique"))
        assertTrue(search("no such thing").isEmpty())
    }

    @Test
    fun theSearchFindsOtherNamesAndSaysWhich() {
        assertTrue("Sleepsuit (footed)" in search("babygro"))
        assertTrue("Bodysuit (short-sleeved)" in search("short bodysuit"))

        val sleepsuit = choices().flatMap { it.items }.first { it.builtIn?.key == "clothing.sleepsuit_footed" }
        assertEquals("Babygro", names.matchedOtherName(sleepsuit, "babygro"))
        assertNull(names.matchedOtherName(sleepsuit, "sleepsuit"))
        assertNull(names.matchedOtherName(sleepsuit, ""))
    }

    @Test
    fun theSearchFindsOwnItemsAndAllOfAnOwnCategory() {
        val category = InventoryCategoryEntity("own", "child", InventoryKind.CLOTHING, customName = "Dressing up")
        val cape =
            InventoryItemEntity("cape", "child", "own", customName = "Élise's cape", illustrationKey = "ill_custom")
        val all = choices(categories = listOf(category), items = listOf(cape))
        assertEquals(listOf("Élise's cape"), search("elises", all))
        assertEquals(listOf("Élise's cape"), search("dressing", all))
    }
}
