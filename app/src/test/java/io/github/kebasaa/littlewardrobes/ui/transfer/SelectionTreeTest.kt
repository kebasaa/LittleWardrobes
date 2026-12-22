package io.github.kebasaa.littlewardrobes.ui.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.domain.transfer.LineChange
import io.github.kebasaa.littlewardrobes.domain.transfer.LineFilter
import io.github.kebasaa.littlewardrobes.domain.transfer.WardrobeItem
import io.github.kebasaa.littlewardrobes.domain.transfer.WardrobeLine
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The rows of the selection, and the groups of the preview. */
@RunWith(RobolectricTestRunner::class)
class SelectionTreeTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private fun line(id: String, categoryId: String, sizeKey: String?, season: Season?) = InventoryLineDetails(
        line = InventoryLineEntity(
            id = id,
            childId = "anna",
            itemId = "item-$id",
            sizeKey = sizeKey,
            season = season,
            haveCount = 1,
            wantCount = 2,
        ),
        itemBuiltInKey = null,
        itemCustomName = id,
        illustrationKey = "ill_custom",
        itemSortOrder = 0,
        categoryId = categoryId,
        categoryKind = if (sizeKey == null) InventoryKind.ESSENTIAL else InventoryKind.CLOTHING,
        categoryBuiltInKey = null,
        categoryCustomName = categoryId,
        categoryNote = null,
        categorySortOrder = 0,
    )

    private val tree = selectionTree(
        slots,
        clothing = listOf(
            line("shirt74", "tops", "eu74", Season.YEAR_ROUND),
            line("shirt68", "tops", "eu68", Season.YEAR_ROUND),
            line("jacket68", "outdoor", "eu68", Season.AUTUMN),
            line("jacket74", "outdoor", "eu74", Season.AUTUMN),
            line("suit68", "sleep", "eu68", Season.YEAR_ROUND),
            line("unknown", "sleep", "eu999", Season.YEAR_ROUND),
        ),
        essentials = listOf(
            line("towel", "bath", null, null),
            line("blanket", "bedding", null, null),
        ),
    )

    private fun keys(open: Set<String>): List<String> = tree.rows(open).map { it.key }

    @Test
    fun sizesAndCategoriesAreClosedUntilTheyAreOpened() {
        val closed = listOf(
            "kind-CLOTHING",
            "all-sizes-CLOTHING",
            "size-eu68",
            "size-eu74",
            "kind-ESSENTIAL",
            "essentials-bath",
            "essentials-bedding",
        )
        assertEquals(closed, keys(emptySet()))

        assertEquals(
            listOf(
                "size-eu68",
                "season-eu68-YEAR_ROUND",
                "category-eu68-YEAR_ROUND-tops",
                "line-shirt68",
                "category-eu68-YEAR_ROUND-sleep",
                "line-suit68",
                "season-eu68-AUTUMN",
                "category-eu68-AUTUMN-outdoor",
                "line-jacket68",
                "size-eu74",
            ),
            keys(setOf("size-eu68")).drop(2).take(10),
        )
        assertEquals(
            listOf("essentials-bath", "line-towel", "essentials-bedding"),
            keys(setOf("essentials-bath")).takeLast(3),
        )
    }

    @Test
    fun aSeasonCanBeSelectedInAllSizes() {
        assertEquals(
            mapOf(
                Season.YEAR_ROUND to listOf("shirt68", "suit68", "shirt74"),
                Season.AUTUMN to listOf("jacket68", "jacket74"),
            ),
            tree.seasonIds,
        )
        assertEquals(7, tree.lineIds.size)
    }

    @Test
    fun aSeasonCanBeSelectedInAllShoeSizesToo() {
        val sizes = ShoeSizes.load(ApplicationProvider.getApplicationContext<Context>().assets)
        val shoes = selectionTree(
            slots,
            clothing = emptyList(),
            essentials = emptyList(),
            shoeSizes = sizes,
            shoes = listOf(
                line("boots22", "shoes", "shoe_eu22", Season.WINTER),
                line("boots23", "shoes", "shoe_eu23", Season.WINTER),
                line("sandals23", "shoes", "shoe_eu23", Season.SUMMER),
            ),
        )
        assertEquals(
            mapOf(Season.SUMMER to listOf("sandals23"), Season.WINTER to listOf("boots22", "boots23")),
            shoes.shoeSeasonIds,
        )
        assertEquals(
            listOf("kind-SHOES", "all-sizes-SHOES", "size-shoe_eu22", "size-shoe_eu23"),
            shoes.rows(emptySet()).map { it.key },
        )
    }

    @Test
    fun whatTheParentsCameWithIsOpen() {
        val shirt = setOf("shirt68")
        assertEquals(setOf("size-eu68"), tree.openAtStart(LineFilter(lineId = "shirt68"), shirt))
        assertEquals(setOf("essentials-bath"), tree.openAtStart(LineFilter(lineId = "towel"), setOf("towel")))
        // Selected as a whole: the tick says it all.
        assertEquals(emptySet<String>(), tree.openAtStart(LineFilter(sizeKey = "eu68"), shirt + "jacket68"))
        assertEquals(emptySet<String>(), tree.openAtStart(LineFilter(categoryId = "bath"), setOf("towel")))
        // Only the lines say how many of their pieces are neutral.
        assertEquals(setOf("size-eu68"), tree.openAtStart(LineFilter(sizeKey = "eu68"), shirt, neutralOnly = true))
    }

    @Test
    fun theListStartsAtTheSelectionUnlessThatIsInSight() {
        assertEquals(0, startIndex(tree.rows(emptySet()), emptySet()))
        assertEquals(0, startIndex(tree.rows(emptySet()), setOf("shirt74")))
        // The sixth row, and the text above the list.
        assertEquals(6, startIndex(tree.rows(emptySet()), setOf("towel")))
    }

    @Test
    fun thePreviewGoesBySizeAndSeasonWithTheEssentialsLast() {
        fun change(id: String, sizeKey: String?, season: Season?): LineChange {
            val line = WardrobeLine(id, "item", sizeKey, season, have = 1, want = 1, note = null)
            val item = WardrobeItem("item", "category", null, "Shirt", "ill_custom", sortOrder = 0)
            return LineChange(source = line, before = null, after = line, item = item)
        }
        val groups = previewGroups(
            slots,
            listOf(
                change("towel", null, null),
                change("b", "eu104", Season.YEAR_ROUND),
                change("c", "eu68", Season.WINTER),
                change("d", "eu68", Season.YEAR_ROUND),
                change("e", "eu68", Season.WINTER),
            ),
        )
        assertEquals(
            listOf(listOf("d"), listOf("c", "e"), listOf("b"), listOf("towel")),
            groups.map { group -> group.changes.map { it.after.id } },
        )
    }
}
