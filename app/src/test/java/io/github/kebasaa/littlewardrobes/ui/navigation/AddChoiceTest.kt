package io.github.kebasaa.littlewardrobes.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** The "+" in the bottom bar: what fits the open tab comes first, and nothing is missing on any tab. */
class AddChoiceTest {
    @Test
    fun forAChildTheFittingChoiceIsFirst() {
        assertEquals(
            listOf(
                ChildAddChoice.CLOTHES,
                ChildAddChoice.PHOTO,
                ChildAddChoice.MEASUREMENT,
                ChildAddChoice.MILESTONE,
            ),
            TopLevelDestination.entries.map { childAddChoices(it).first() },
        )
    }

    @Test
    fun forAPregnancyTheFittingChoiceIsFirst() {
        assertEquals(PregnancyAddChoice.CLOTHES, pregnancyAddChoices(TopLevelDestination.WARDROBE).first())
        assertEquals(PregnancyAddChoice.ULTRASOUND, pregnancyAddChoices(TopLevelDestination.TIMELINE).first())
        assertEquals(PregnancyAddChoice.ULTRASOUND, pregnancyAddChoices(TopLevelDestination.GROWTH).first())
    }

    @Test
    fun everyTabOffersEverythingOnce() {
        TopLevelDestination.entries.forEach { tab ->
            assertEquals(ChildAddChoice.entries, childAddChoices(tab).sorted())
            assertEquals(PregnancyAddChoice.entries, pregnancyAddChoices(tab).sorted())
        }
    }

    /** The others keep their order, so that they are always found in the same place. */
    @Test
    fun theOthersKeepTheirOrder() {
        assertEquals(
            listOf(
                ChildAddChoice.MEASUREMENT,
                ChildAddChoice.CLOTHES,
                ChildAddChoice.PHOTO,
                ChildAddChoice.MILESTONE,
                ChildAddChoice.SIZE,
                ChildAddChoice.OTHER,
            ),
            childAddChoices(TopLevelDestination.GROWTH),
        )
    }
}
