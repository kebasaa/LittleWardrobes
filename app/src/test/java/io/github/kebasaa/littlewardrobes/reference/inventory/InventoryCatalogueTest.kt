package io.github.kebasaa.littlewardrobes.reference.inventory

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The catalogue the app ships (work_plan.md B10). Loading it runs every check of the loader. */
@RunWith(RobolectricTestRunner::class)
class InventoryCatalogueTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val catalogue = InventoryCatalogueLoader.load(assets, SizeSlots.load(assets))

    private fun item(key: String): CatalogueItem = requireNotNull(catalogue.item(key)) { "No item $key" }

    @Test
    fun hasEnoughClothingAndAllCategories() {
        assertTrue(catalogue.items.count { it.kind == InventoryKind.CLOTHING } >= 70)
        assertEquals(
            listOf("bath", "sleep", "play", "feeding", "outings", "care").map { "essential.$it" },
            catalogue.categories.filter { it.kind == InventoryKind.ESSENTIAL }.map { it.key },
        )
        catalogue.categories.forEach { category ->
            assertTrue("${category.key} has no items", catalogue.itemsIn(category.key).isNotEmpty())
        }
    }

    /** The items the user's notes name (INV-01, ESS-01). */
    @Test
    fun hasTheItemsOfTheRequirements() {
        val clothing = listOf(
            "romper", "sleepsuit_footed", "sleepsuit_footless", "jumpsuit", "leggings", "bodysuit_short",
            "bodysuit_long", "t_shirt", "long_sleeved_top", "trousers", "shorts", "dress_short_sleeved",
            "dress_long_sleeved", "skirt", "cardigan", "jumper", "light_jacket", "winter_jacket",
            "snowsuit", "socks", "tights", "sun_hat", "beanie", "mittens",
        ).map { "clothing.$it" }
        val essentials = listOf(
            "towel", "washcloth", "bathrobe", "bath_toys", "bath_accessories", "toiletries",
            "sleeping_bag", "blanket", "bedding", "comforter", "night_light",
            "toys", "books", "play_mat", "outdoor_toys", "play_equipment",
            "bottle", "bib", "plates_bowls", "cutlery", "cup", "feeding_accessories",
            "stroller", "car_accessories", "changing_bag", "portable_changing_mat", "travel_cot",
            "thermometer", "grooming_kit", "nail_clippers", "nasal_aspirator",
        ).map { "essential.$it" }

        assertEquals(emptyList<String>(), (clothing + essentials).filter { catalogue.item(it) == null })
    }

    /** Otherwise two drawings could not be told apart (ILL-02). */
    @Test
    fun noTwoGarmentsHaveTheSameFeatures() {
        val same = catalogue.items.filter { it.kind == InventoryKind.CLOTHING }
            .groupBy { it.features }
            .values.filter { it.size > 1 }
            .map { items -> items.map { it.key } }
        assertEquals(emptyList<List<String>>(), same)
    }

    @Test
    fun onePiecesSayWhatTellsThemApart() {
        catalogue.itemsIn("clothing.one_pieces").forEach { item ->
            val features = item.features
            assertTrue(item.key, "one_piece" in features)
            assertTrue(item.key, features.any { it == "long_sleeves" || it == "short_sleeves" || it == "sleeveless" })
            assertTrue(item.key, features.any { it == "long_legs" || it == "short_legs" })
            assertTrue(item.key, features.any { it == "closed_feet" || it == "open_feet" })
        }
    }

    /** ILLUSTRATIONS.md is the brief for the drawings and must not miss an item. */
    @Test
    fun theIllustrationBriefListsEveryDrawing() {
        val brief = assets.open("reference/inventory/ILLUSTRATIONS.md").bufferedReader().use { it.readText() }
        val missing = catalogue.items.filter { "`${it.key}`" !in brief }.map { it.key } +
            (catalogue.items.map { it.illustration } + catalogue.categories.map { it.illustration })
                .filter { "`$it`" !in brief }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun suggestsWhatFitsTheSize() {
        assertTrue(catalogue.isTypicalForSize(item("clothing.sleepsuit_footed"), "eu56"))
        assertFalse(catalogue.isTypicalForSize(item("clothing.sleepsuit_footed"), "eu128"))
        assertFalse(catalogue.isTypicalForSize(item("clothing.cardigan"), "eu56"))
        assertTrue(catalogue.isTypicalForSize(item("clothing.cardigan"), "eu98"))
        assertNotNull(catalogue.items.firstOrNull { catalogue.isTypicalForSize(it, "eu50") })
    }

    @Test
    fun suggestsWhatFitsTheAge() {
        assertTrue(catalogue.isTypicalForAge(item("essential.bottle"), 0))
        assertFalse(catalogue.isTypicalForAge(item("essential.bottle"), 12))
        // Not safe under one year (SOURCES.md).
        listOf("essential.duvet", "essential.pillow", "essential.bedding").forEach { key ->
            assertFalse(key, catalogue.isTypicalForAge(item(key), 11))
            assertTrue(key, catalogue.isTypicalForAge(item(key), 12))
        }
        assertTrue(catalogue.isTypicalForAge(item("essential.towel"), 100))
    }

    @Test
    fun suggestsCountsBySizeAndSeason() {
        val bodysuit = "clothing.bodysuit_short"
        assertEquals(6, catalogue.suggestedCount(bodysuit, "eu56", Season.YEAR_ROUND))
        assertEquals(3, catalogue.suggestedCount(bodysuit, "eu56", Season.SUMMER))
        // Winter has no number of its own and takes the year-round one.
        assertEquals(6, catalogue.suggestedCount(bodysuit, "eu56", Season.WINTER))
        assertEquals(7, catalogue.suggestedCount(bodysuit, "eu68", Season.YEAR_ROUND))
        assertNull(catalogue.suggestedCount(bodysuit, "eu86", Season.YEAR_ROUND))
        // A count for winter says nothing about the whole year.
        assertNull(catalogue.suggestedCount("clothing.beanie", "eu56", Season.YEAR_ROUND))
    }

    @Test
    fun suggestsCountsForEssentials() {
        assertEquals(2, catalogue.suggestedCount("essential.sleeping_bag"))
        assertNull(catalogue.suggestedCount("essential.stroller"))
        assertNull(catalogue.suggestedCount("essential.unknown"))
    }

    /** INV-12: the kinds of shoes children wear, each with a drawing of its own, for every shoe size. */
    @Test
    fun hasShoesForEveryShoeSize() {
        assertEquals(
            listOf("first", "everyday", "outdoor", "indoor", "sport").map { "shoes.$it" },
            catalogue.categories.filter { it.kind == InventoryKind.SHOES }.map { it.key },
        )
        val shoes = catalogue.items.filter { it.kind == InventoryKind.SHOES }
        assertTrue(shoes.size >= 12)
        listOf("first_walkers", "everyday_shoes", "trainers", "sandals", "winter_boots", "wellies", "slippers")
            .forEach { assertNotNull(it, catalogue.item("shoes.$it")) }
        (16..40).forEach { eu ->
            assertTrue("EU $eu", shoes.any { catalogue.isTypicalForSize(it, "shoe_eu$eu") })
        }
        assertTrue(catalogue.isTypicalForSize(item("shoes.pram_shoes"), "shoe_eu16"))
        assertFalse(catalogue.isTypicalForSize(item("shoes.pram_shoes"), "shoe_eu24"))
        assertFalse(catalogue.isTypicalForSize(item("shoes.trainers"), "eu98"))
        assertNull(catalogue.suggestedCount("shoes.trainers", "shoe_eu24", Season.YEAR_ROUND))
        val same = shoes.groupBy { it.features }.values.filter { it.size > 1 }.map { items -> items.map { it.key } }
        assertEquals(emptyList<List<String>>(), same)
    }
}
