package io.github.kebasaa.littlewardrobes.ui.inventory

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventorySection
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonLines
import io.github.kebasaa.littlewardrobes.ui.inventory.components.linesBySeason
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which size and numbers the clothing view shows. */
@RunWith(RobolectricTestRunner::class)
class ClothingOverviewTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private fun overview(
        child: ChildEntity = ChildEntity("child"),
        sections: List<InventorySection> = emptyList(),
        sizeKey: String = "eu68",
    ): ClothingOverview = clothingOverview(slots = slots, child = child, sections = sections, sizeKey = sizeKey)

    @Test
    fun itSaysWhetherTheChildHasFourSeasons() {
        assertEquals(false, overview().fourSeasons)
        assertEquals(true, overview(child = ChildEntity("child", fourSeasons = true)).fourSeasons)
    }

    @Test
    fun addsUpWhatIsMissing() {
        val result = overview(
            sections = listOf(
                InventorySection("eu68", Season.WINTER, lineCount = 3, missingCount = 2),
                InventorySection("eu68", Season.SUMMER, lineCount = 1, missingCount = 1),
                InventorySection("eu74", Season.SUMMER, lineCount = 1, missingCount = 4),
                InventorySection("eu999", Season.SUMMER, lineCount = 1, missingCount = 100),
            ),
        )
        assertEquals("eu68", result.size.key)
        assertEquals(
            mapOf("eu68" to 3, "eu74" to 4),
            result.sizes.filter { it.missingCount > 0 }.associate { it.slot.key to it.missingCount },
        )
    }

    /** SEA-02: a season with lines is always shown, also spring for a child without the four-season view. */
    @Test
    fun everySeasonWithLinesIsShownAndWhatIsWornNowIsFirst() {
        val lines = listOf(
            line("a", "eu68", Season.YEAR_ROUND),
            line("b", "eu68", Season.SUMMER),
            line("c", "eu68", Season.SPRING),
            line("d", "eu68", Season.WINTER),
            line("e", "eu68", Season.WINTER),
        )
        val seasons = linesBySeason(lines, running = Season.WINTER)
        assertEquals(
            listOf(Season.WINTER, Season.YEAR_ROUND, Season.SPRING, Season.SUMMER),
            seasons.map { it.season },
        )
        assertEquals(listOf("d", "e"), seasons.first().lines.map { it.line.id })
        // Two wanted more in each of its two lines.
        assertEquals(4, seasons.first().missingCount)
        assertEquals(emptyList<SeasonLines>(), linesBySeason(emptyList(), running = Season.WINTER))
    }

    private fun line(id: String, sizeKey: String?, season: Season?) = InventoryLineDetails(
        line = InventoryLineEntity(id, "child", "item", sizeKey, season, haveCount = 1, wantCount = 3),
        itemBuiltInKey = null,
        itemCustomName = "item",
        illustrationKey = "ill_custom",
        itemSortOrder = 0,
        categoryId = "category",
        categoryKind = InventoryKind.CLOTHING,
        categoryBuiltInKey = null,
        categoryCustomName = "category",
        categoryNote = null,
        categorySortOrder = 0,
    )

    @Test
    fun stillNeededIsGroupedBySizeAndSeason() {
        val lines = listOf(
            line("a", "eu104", Season.YEAR_ROUND),
            line("b", "eu68", Season.WINTER),
            line("c", "eu68", Season.SUMMER),
            line("d", "eu68", Season.WINTER),
            line("complete", "eu68", Season.WINTER),
            line("unknown", "eu999", Season.WINTER),
        )
        val groups = stillNeededGroups(slots, lines, ids = setOf("a", "b", "c", "d", "unknown"))

        assertEquals(
            listOf("eu68" to Season.SUMMER, "eu68" to Season.WINTER, "eu104" to Season.YEAR_ROUND),
            groups.map { it.size.key to it.season },
        )
        assertEquals(listOf("b", "d"), groups[1].lines.map { it.line.id })
    }
}
