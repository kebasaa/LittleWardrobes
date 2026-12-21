package io.github.kebasaa.littlewardrobes.reference.inventory

import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Each check of the loader, with a small catalogue that is correct except for one mistake. */
class InventoryCatalogueLoaderTest {
    private val slots = SizeSlots.parse(
        """
        key,eu_size,height_from_cm,height_to_cm,age_from_months,age_to_months
        eu50,50,45,50,0,0
        eu56,56,51,56,0,1
        eu62,62,57,62,1,3
        eu68,68,63,68,3,6
        """.trimIndent(),
    )

    private val categories = """
        key,kind,illustration,sort_order
        essential.feeding,ESSENTIAL,ill_category_feeding,20
        clothing.tops,CLOTHING,ill_category_tops,10
    """.trimIndent()

    private val catalogueHeader = "key,category_key,illustration,features," +
        "size_from,size_to,age_from_months,age_to_months,seasons,sort_order\n"
    private val shirt =
        "clothing.t_shirt,clothing.tops,ill_t_shirt,short_sleeves;round_neck,eu56,eu68,,,SUMMER;SPRING,20\n"
    private val vest =
        "clothing.vest,clothing.tops,ill_vest,sleeveless,eu50,eu62,,,YEAR_ROUND,10\n"
    private val bottle = "essential.bottle,essential.feeding,,,,,0,12,,10\n"

    private val suggestedHeader = "key,size_from,size_to,season,count\n"
    private val shirtCount = "clothing.t_shirt,eu56,eu62,SUMMER,5\n"
    private val bottleCount = "essential.bottle,,,,6\n"

    private fun load(
        categories: String = this.categories,
        items: String = shirt + vest + bottle,
        suggested: String = shirtCount + bottleCount,
    ) = InventoryCatalogueLoader.parse(categories, catalogueHeader + items, suggestedHeader + suggested, slots)

    private fun assertRejected(message: String, block: () -> Unit) {
        val error = assertThrows(IllegalArgumentException::class.java) { block() }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    /** The shirt with one part of its row changed. */
    private fun shirtWith(old: String, new: String): String {
        assertTrue("$old is not in the row", old in shirt)
        return shirt.replace(old, new) + vest + bottle
    }

    private fun bottleWith(old: String, new: String): String {
        assertTrue("$old is not in the row", old in bottle)
        return shirt + vest + bottle.replace(old, new)
    }

    @Test
    fun readsACorrectCatalogueInDisplayOrder() {
        val catalogue = load()

        assertEquals(listOf("clothing.tops", "essential.feeding"), catalogue.categories.map { it.key })
        assertEquals(
            listOf("clothing.vest", "clothing.t_shirt", "essential.bottle"),
            catalogue.items.map { it.key },
        )
        val shirt = requireNotNull(catalogue.item("clothing.t_shirt"))
        assertEquals(setOf(Season.SUMMER, Season.SPRING), shirt.seasons)
        assertEquals(setOf("short_sleeves", "round_neck"), shirt.features)
        // The bottle has no drawing of its own.
        assertEquals("ill_category_feeding", catalogue.item("essential.bottle")?.illustration)
    }

    @Test
    fun rejectsBrokenCategories() {
        assertRejected("unknown kind") { load(categories = categories.replace(",CLOTHING,", ",CLOTHES,")) }
        assertRejected("not a valid key") { load(categories = categories.replace("clothing.tops", "essential.tops")) }
        assertRejected("is used twice") {
            load(categories = categories.replace("ill_category_tops", "ill_category_feeding"))
        }
        assertRejected("sort_order 20 is used twice") { load(categories = categories.replace("tops,10", "tops,20")) }
        val again = "\nclothing.tops,CLOTHING,ill_category_more,30"
        assertRejected("the key clothing.tops is used twice") { load(categories = categories + again) }
    }

    @Test
    fun rejectsDuplicateItems() {
        assertRejected("the key clothing.t_shirt is used twice") { load(items = shirt + shirt) }
        assertRejected("the illustration ill_vest is used twice") { load(items = shirtWith("ill_t_shirt", "ill_vest")) }
        assertRejected("sort_order 10 is used twice") { load(items = shirtWith(",20", ",10")) }
    }

    @Test
    fun rejectsItemsInTheWrongCategory() {
        assertRejected("unknown category") { load(items = shirtWith("clothing.tops", "clothing.shoes")) }
        assertRejected("not a valid key") { load(items = shirtWith("clothing.tops", "essential.feeding")) }
    }

    @Test
    fun rejectsWrongSizesAndSeasons() {
        assertRejected("unknown size eu57") { load(items = shirtWith("eu56", "eu57")) }
        assertRejected("the sizes are not in order") { load(items = shirtWith("eu56,eu68", "eu68,eu56")) }
        assertRejected("needs size_from and size_to") { load(items = shirtWith("eu56,eu68", "eu56,")) }
        assertRejected("has sizes, not ages") { load(items = shirtWith("eu68,,", "eu68,3,")) }
        assertRejected("unknown seasons") { load(items = shirtWith("SUMMER", "MONSOON")) }
        assertRejected("seasons needs YEAR_ROUND") { load(items = shirtWith("SUMMER;SPRING", "SPRING")) }
    }

    @Test
    fun rejectsFeaturesThatCannotBeDrawn() {
        assertRejected("needs features") { load(items = shirtWith("short_sleeves;round_neck", "")) }
        assertRejected("exclude each other") { load(items = shirtWith("round_neck", "long_sleeves")) }
        assertRejected("not a feature name") { load(items = shirtWith("round_neck", "round neck")) }
        assertRejected("needs an illustration") { load(items = shirtWith("ill_t_shirt", "")) }
        assertRejected("not an illustration name") { load(items = shirtWith("ill_t_shirt", "T-Shirt")) }
        assertRejected("is for custom items") { load(items = shirtWith("ill_t_shirt", NEUTRAL_ILLUSTRATION)) }
    }

    @Test
    fun rejectsBrokenEssentials() {
        assertRejected("an essential has no sizes") { load(items = bottleWith(",,0,12", "eu56,eu62,0,12")) }
        assertRejected("the ages are not increasing") { load(items = bottleWith("0,12", "12,12")) }
        assertRejected("an essential has no seasons") { load(items = bottleWith("12,,10", "12,SUMMER,10")) }
    }

    @Test
    fun rejectsBrokenSuggestions() {
        assertRejected("unknown item") { load(suggested = "clothing.hat,eu56,eu62,SUMMER,5\n") }
        assertRejected("at least 1") { load(suggested = "clothing.t_shirt,eu56,eu62,SUMMER,0\n") }
        assertRejected("count is empty") { load(suggested = "clothing.t_shirt,eu56,eu62,SUMMER,\n") }
        assertRejected("unknown size") { load(suggested = "clothing.t_shirt,eu56,eu63,SUMMER,5\n") }
        assertRejected("go beyond those of") { load(suggested = "clothing.t_shirt,eu50,eu62,SUMMER,5\n") }
        assertRejected("clothing needs size_from") { load(suggested = "clothing.t_shirt,,,SUMMER,5\n") }
        assertRejected("no sizes and no season") { load(suggested = "essential.bottle,,,SUMMER,6\n") }
    }

    @Test
    fun rejectsTwoCountsForTheSameSizeAndSeason() {
        assertRejected("already has a count for size eu62") {
            load(suggested = shirtCount + "clothing.t_shirt,eu62,eu68,SUMMER,4\n")
        }
        assertRejected("already has a count") { load(suggested = bottleCount + bottleCount) }
        // The same sizes in another season are fine.
        assertEquals(2, load(suggested = shirtCount + shirtCount.replace("SUMMER", "SPRING")).suggestedCounts.size)
    }

    // Shoes (INV-12): like clothing, with shoe sizes.

    private val shoeSizes = ShoeSizes.parse(
        """
        key,eu_size,uk,us,length_mm
        shoe_eu20,20,4,4.5C,133
        shoe_eu21,21,4.5,5C,140
        shoe_eu22,22,5.5,6C,147
        """.trimIndent(),
    )
    private val shoeCategory = "shoes.everyday,SHOES,ill_category_shoes_everyday,30\n"
    private val trainers =
        "shoes.trainers,shoes.everyday,ill_shoe_trainers,pair;laces,shoe_eu20,shoe_eu22,,,YEAR_ROUND,10\n"
    private val trainersCount = "shoes.trainers,shoe_eu20,shoe_eu21,YEAR_ROUND,2\n"

    private fun loadWithShoes(
        items: String = trainers,
        suggested: String = "",
        shoes: ShoeSizes = shoeSizes,
    ) = InventoryCatalogueLoader.parse(
        categoriesCsv = categories + "\n" + shoeCategory,
        catalogueCsv = catalogueHeader + shirt + vest + bottle + items,
        suggestedCsv = suggestedHeader + suggested,
        slots = slots,
        shoes = shoes,
    )

    @Test
    fun readsShoesWithTheirShoeSizes() {
        val catalogue = loadWithShoes(suggested = trainersCount)
        val trainers = requireNotNull(catalogue.item("shoes.trainers"))
        val shirt = requireNotNull(catalogue.item("clothing.t_shirt"))

        assertEquals(InventoryKind.SHOES, trainers.kind)
        assertEquals(
            listOf("clothing.tops", "essential.feeding", "shoes.everyday"),
            catalogue.categories.map { it.key },
        )
        assertTrue(catalogue.isTypicalForSize(trainers, "shoe_eu21"))
        // A clothing size is none of shoes, and the other way round.
        assertFalse(catalogue.isTypicalForSize(trainers, "eu56"))
        assertFalse(catalogue.isTypicalForSize(shirt, "shoe_eu21"))
        assertEquals(2, catalogue.suggestedCount("shoes.trainers", "shoe_eu21", Season.WINTER))
        assertEquals(null, catalogue.suggestedCount("shoes.trainers", "shoe_eu22", Season.YEAR_ROUND))
    }

    @Test
    fun rejectsBrokenShoes() {
        assertRejected("unknown size shoe_eu20") { loadWithShoes(shoes = ShoeSizes.NONE) }
        fun trainersWith(old: String, new: String): String {
            assertTrue("$old is not in the row", old in trainers)
            return trainers.replace(old, new)
        }
        assertRejected("unknown size eu56") { loadWithShoes(items = trainersWith("shoe_eu20,shoe_eu22", "eu56,eu62")) }
        assertRejected("not a valid key") { loadWithShoes(items = trainersWith("shoes.trainers", "clothing.trainers")) }
        assertRejected("needs features") { loadWithShoes(items = trainersWith("pair;laces", "")) }
        assertRejected("needs an illustration") { loadWithShoes(items = trainersWith("ill_shoe_trainers", "")) }
        assertRejected("has sizes, not ages") {
            loadWithShoes(items = trainersWith(",,,YEAR_ROUND", ",0,12,YEAR_ROUND"))
        }
        assertRejected("seasons needs YEAR_ROUND") { loadWithShoes(items = trainersWith("YEAR_ROUND", "SPRING")) }
        assertRejected("shoes need size_from") { loadWithShoes(suggested = "shoes.trainers,,,YEAR_ROUND,2\n") }
        assertRejected("go beyond those of") {
            loadWithShoes(items = trainersWith("shoe_eu20,", "shoe_eu21,"), suggested = trainersCount)
        }
    }
}
