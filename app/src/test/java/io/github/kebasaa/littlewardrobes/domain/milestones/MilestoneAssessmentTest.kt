package io.github.kebasaa.littlewardrobes.domain.milestones

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.reference.milestones.Milestone
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneSex
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MilestoneAssessmentTest {
    private val birth = LocalDate.of(2025, 1, 10)

    /** Sitting without support in the WHO study. */
    private val window = windowOf(3.8, 9.2)

    private fun windowOf(
        from: Double,
        to: Double,
        sex: MilestoneSex = MilestoneSex.ALL,
    ): MilestoneReference.Window =
        MilestoneReference.Window(KEY, "who", sex, mapOf(1 to from, 50 to (from + to) / 2, 99 to to))

    private fun onDay(days: Int, window: MilestoneReference.Window = this.window): AgeComparison =
        window.compare(milestoneAge(Achieved.OnDate(birth.plusDays(days.toLong())), birth)!!)

    private fun atAge(from: Int, to: Int? = null, window: MilestoneReference.Window = this.window): AgeComparison =
        window.compare(milestoneAge(Achieved.AtAge(from, to), birth)!!)

    @Test
    fun daysBecomeTenthsOfTheMonthsOfTheWho() {
        assertEquals(0.0, ageInMonths(0), 0.0)
        assertEquals(1.0, ageInMonths(30), 0.0)
        assertEquals(12.0, ageInMonths(365), 0.0)
        assertEquals(24.0, ageInMonths(731), 0.0)
        // 3.745 and 3.778 months.
        assertEquals(3.7, ageInMonths(114), 0.0)
        assertEquals(3.8, ageInMonths(115), 0.0)
    }

    @Test
    fun aDateIsOneAgeAndAnApproximateAgeARange() {
        assertEquals(MilestoneAge(5.9, 5.9), milestoneAge(Achieved.OnDate(LocalDate.of(2025, 7, 10)), birth))
        assertEquals(MilestoneAge(0.0, 0.0), milestoneAge(Achieved.OnDate(birth), birth))
        assertNull(milestoneAge(Achieved.OnDate(birth.minusDays(1)), birth))
        // Completed months: 9 months lasts until the day of 10 months.
        assertEquals(MilestoneAge(9.0, 10.0), milestoneAge(Achieved.AtAge(9), birth))
        assertEquals(MilestoneAge(9.0, 12.0), milestoneAge(Achieved.AtAge(9, 11), birth))
        assertEquals(MilestoneAge(0.0, 1.0), milestoneAge(Achieved.AtAge(0), birth))
    }

    @Test
    fun bothEdgesOfTheWindowBelongToIt() {
        assertEquals(AgeComparison.EARLIER, onDay(0))
        assertEquals(AgeComparison.EARLIER, onDay(114))
        assertEquals(AgeComparison.WITHIN, onDay(115))
        assertEquals(AgeComparison.WITHIN, onDay(181))
        assertEquals(AgeComparison.WITHIN, onDay(281))
        assertEquals(AgeComparison.LATER, onDay(282))
    }

    @Test
    fun anApproximateAgeThatLiesAcrossAnEdgeNamesBothSides() {
        assertEquals(AgeComparison.EARLIER, atAge(2))
        // From 3.0 to 4.0 months, and the window starts at 3.8.
        assertEquals(AgeComparison.EARLIER_OR_WITHIN, atAge(3))
        assertEquals(AgeComparison.WITHIN, atAge(4))
        assertEquals(AgeComparison.WITHIN, atAge(8))
        assertEquals(AgeComparison.WITHIN_OR_LATER, atAge(9))
        assertEquals(AgeComparison.LATER, atAge(10))
    }

    @Test
    fun aRangeOfAgesIsComparedAsAWhole() {
        assertEquals(AgeComparison.EARLIER, atAge(1, 2))
        assertEquals(AgeComparison.EARLIER_OR_WITHIN, atAge(2, 8))
        assertEquals(AgeComparison.WITHIN, atAge(4, 8))
        assertEquals(AgeComparison.WITHIN_OR_LATER, atAge(8, 14))
        assertEquals(AgeComparison.LATER, atAge(10, 12))
        assertEquals(AgeComparison.UNKNOWN, atAge(3, 9))
    }

    /** A child who is about 5 months old has not turned 6 yet, and one of 9 months has. */
    @Test
    fun wholeMonthsAsEdges() {
        val whole = windowOf(6.0, 9.0)
        assertEquals(AgeComparison.EARLIER, atAge(5, window = whole))
        assertEquals(AgeComparison.WITHIN, atAge(6, window = whole))
        assertEquals(AgeComparison.WITHIN, atAge(8, window = whole))
        assertEquals(AgeComparison.WITHIN_OR_LATER, atAge(9, window = whole))
        assertEquals(AgeComparison.LATER, atAge(10, window = whole))
    }

    private val mostBy = MilestoneReference.MostBy(KEY, "cdc", MilestoneSex.ALL, 9.0, 0.75)
    private val medianOnly = MilestoneReference.MedianOnly(KEY, "ertem", MilestoneSex.ALL, 6.5)

    private fun shown(
        references: List<MilestoneReference>,
        gender: Gender = Gender.GIRL,
        referenceSex: ReferenceSex = ReferenceSex.BOTH,
        key: String = KEY,
    ): List<MilestoneReference> =
        MilestoneCatalogue(listOf(Milestone(KEY, MilestoneDomain.GROSS_MOTOR, 10)), references)
            .referencesFor(key, gender, referenceSex)

    @Test
    fun everySourceIsShownApartButNoSecondMedianBesideAWindow() {
        assertEquals(listOf(window, mostBy), shown(listOf(window, mostBy, medianOnly)))
        assertEquals(listOf(mostBy, medianOnly), shown(listOf(mostBy, medianOnly)))
        assertEquals(listOf(medianOnly), shown(listOf(medianOnly)))
    }

    @Test
    fun withoutASourceThereIsNothing() {
        assertEquals(emptyList<MilestoneReference>(), shown(emptyList()))
        assertEquals(emptyList<MilestoneReference>(), shown(listOf(mostBy), key = "gross.from_a_newer_app"))
    }

    /** CHD-03: the choice of reference values counts only for a neutral child. */
    @Test
    fun theGenderDecidesWhoseValuesAreShown() {
        val boys = windowOf(4.0, 9.0, MilestoneSex.BOY)
        val girls = windowOf(3.0, 8.0, MilestoneSex.GIRL)
        val all = listOf(boys, girls, mostBy)

        assertEquals(listOf(boys, mostBy), shown(all, Gender.BOY, ReferenceSex.GIRL))
        assertEquals(listOf(girls, mostBy), shown(all, Gender.GIRL, ReferenceSex.BOY))
        assertEquals(listOf(boys, mostBy), shown(all, Gender.NEUTRAL, ReferenceSex.BOY))
        assertEquals(listOf(girls, mostBy), shown(all, Gender.NEUTRAL, ReferenceSex.GIRL))
        assertEquals(all, shown(all, Gender.NEUTRAL, ReferenceSex.BOTH))
    }

    private companion object {
        const val KEY = "gross.sit_alone"
    }

    // A child born ten weeks early (GRO-07)

    private val early = AgeBasis(birth, correctedFrom = birth.plusWeeks(10))

    @Test
    fun aChildBornEarlyIsComparedByTheCorrectedAge() {
        val date = birth.plusWeeks(10).plusDays(183)
        val laterWindow = windowOf(7.0, 12.0)
        // 6.0 corrected months, 8.3 actual ones.
        assertEquals(MilestoneAge(6.0, 6.0), milestoneAge(Achieved.OnDate(date), early))
        assertEquals(AgeComparison.EARLIER, laterWindow.compare(milestoneAge(Achieved.OnDate(date), early)!!))
        assertEquals(AgeComparison.WITHIN, laterWindow.compare(milestoneAge(Achieved.OnDate(date), birth)!!))
        // Before the due date nothing is compared.
        assertNull(milestoneAge(Achieved.OnDate(birth.plusWeeks(9)), early))
    }

    @Test
    fun anApproximateAgeOfAChildBornEarlyIsMovedBack() {
        // Ten weeks are 2.3 months.
        assertEquals(MilestoneAge(6.7, 7.7), milestoneAge(Achieved.AtAge(9), early))
        assertEquals(MilestoneAge(6.7, 9.7), milestoneAge(Achieved.AtAge(9, 11), early))
        assertEquals(MilestoneAge(0.0, 0.7), milestoneAge(Achieved.AtAge(2), early))
        // All of it before the due date.
        assertNull(milestoneAge(Achieved.AtAge(0), early))
        // From a corrected age of 24 months on, the actual age counts again.
        assertEquals(MilestoneAge(30.0, 31.0), milestoneAge(Achieved.AtAge(30), early))
        assertEquals(0.0, correctedShiftMonths(AgeBasis(birth), 9.0), 0.0)
    }
}
