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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which size, seasons and numbers the clothing view shows. */
@RunWith(RobolectricTestRunner::class)
class ClothingOverviewTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)

    private fun overview(
        child: ChildEntity = ChildEntity("child"),
        sections: List<InventorySection> = emptyList(),
        sizeKey: String = "eu68",
        chosenSeason: Season = Season.YEAR_ROUND,
    ): ClothingOverview = clothingOverview(
        slots = slots,
        child = child,
        sections = sections,
        sizeKey = sizeKey,
        chosenSeason = chosenSeason,
    )

    @Test
    fun springAndAutumnAreShownWithFourSeasonsOrIfTheyHoldLines() {
        val three = listOf(Season.YEAR_ROUND, Season.SUMMER, Season.WINTER)
        assertEquals(three, overview().seasons.map { it.season })
        assertEquals(
            Season.entries.toList(),
            overview(child = ChildEntity("child", fourSeasons = true)).seasons.map { it.season },
        )
        val spring = listOf(InventorySection("eu68", Season.SPRING, lineCount = 1, missingCount = 0))
        assertEquals(three + Season.SPRING, overview(sections = spring).seasons.map { it.season })
        assertEquals(three, overview(sections = spring, sizeKey = "eu74").seasons.map { it.season })
    }

    @Test
    fun aSeasonThatThisSizeDoesNotHaveGivesWayToYearRound() {
        val spring = listOf(InventorySection("eu68", Season.SPRING, lineCount = 1, missingCount = 0))
        assertEquals(Season.SPRING, overview(sections = spring, chosenSeason = Season.SPRING).season)
        assertEquals(
            Season.YEAR_ROUND,
            overview(sections = spring, chosenSeason = Season.SPRING, sizeKey = "eu74").season,
        )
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
        assertEquals(listOf(0, 1, 2), result.seasons.map { it.missingCount })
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
