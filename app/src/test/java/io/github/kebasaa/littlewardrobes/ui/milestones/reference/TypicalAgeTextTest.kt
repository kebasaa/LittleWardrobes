package io.github.kebasaa.littlewardrobes.ui.milestones.reference

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.milestones.AgeComparison
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneReference
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneSex
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every sentence about a child's milestones, word for word (REF-03, REF-05). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class TypicalAgeTextTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val resources = context.resources

    private val birth = LocalDate.of(2025, 1, 10)

    private fun yourChild(achieved: Achieved, inTenths: Boolean = false): String? =
        yourChildText(resources, achieved, birth, inTenths)

    private fun onDate(year: Int, month: Int, day: Int) = Achieved.OnDate(LocalDate.of(year, month, day))

    @Test
    fun agesOfTheSources() {
        assertEquals("3 weeks", typicalAgeText(resources, 0.6))
        assertEquals("5 weeks", typicalAgeText(resources, 1.1))
        assertEquals("2 months", typicalAgeText(resources, 2.0))
        assertEquals("5.6 months", typicalAgeText(resources, 5.6))
        assertEquals("18 months", typicalAgeText(resources, 18.0))
        assertEquals("2 years", typicalAgeText(resources, 24.0))
        assertEquals("24.9 months", typicalAgeText(resources, 24.9))
        assertEquals("30 months", typicalAgeText(resources, 30.0))
        assertEquals("5 years", typicalAgeText(resources, 60.0))
    }

    @Test
    fun whatTheSourcesSay() {
        val window = MilestoneReference.Window("k", "s", MilestoneSex.ALL, mapOf(1 to 3.8, 50 to 5.9, 99 to 9.2))
        assertEquals("Typical range (percentiles 1 to 99): 3.8 to 9.2 months", windowText(resources, window))
        assertEquals("Median, not a target: 5.9 months", medianText(resources, 5.9))
        assertEquals("Typical range: 3.8 to 9.2 months", referenceText(resources, window))
        assertEquals(
            "Most children (about 75\u00A0%) do this by about 9 months.",
            referenceText(resources, MilestoneReference.MostBy("k", "s", MilestoneSex.ALL, 9.0, 0.75)),
        )
        assertEquals(
            "Half of the children did this by about 5.6 months (median, not a target).",
            referenceText(resources, MilestoneReference.MedianOnly("k", "s", MilestoneSex.ALL, 5.6)),
        )
        assertEquals("Boys · 9 months", forSex(resources, MilestoneSex.BOY, "9 months"))
        assertEquals("Girls · 9 months", forSex(resources, MilestoneSex.GIRL, "9 months"))
        assertEquals("9 months", forSex(resources, MilestoneSex.ALL, "9 months"))
    }

    @Test
    fun theAgeOfTheChildOnADay() {
        assertEquals("Your child: on the day of birth", yourChild(Achieved.OnDate(birth)))
        assertEquals("Your child: 6 weeks", yourChild(onDate(2025, 2, 24), inTenths = true))
        assertEquals("Your child: 9 months", yourChild(onDate(2025, 10, 25)))
        assertEquals("Your child: 9.5 months", yourChild(onDate(2025, 10, 25), inTenths = true))
        assertEquals("Your child: 31 months (2 years, 7 months)", yourChild(onDate(2027, 8, 10)))
        assertNull(yourChild(onDate(2025, 1, 9)))
    }

    @Test
    fun anApproximateAgeStaysApproximate() {
        assertEquals("Your child: in the first month", yourChild(Achieved.AtAge(0), inTenths = true))
        assertEquals("Your child: about 1 month", yourChild(Achieved.AtAge(1), inTenths = true))
        assertEquals("Your child: about 9 months", yourChild(Achieved.AtAge(9), inTenths = true))
        assertEquals("Your child: between 9 and 11 months", yourChild(Achieved.AtAge(9, 11), inTenths = true))
        assertEquals("Your child: about 24 months (2 years)", yourChild(Achieved.AtAge(24)))
    }

    @Test
    fun theResults() {
        assertEquals(
            listOf(
                "Earlier than the typical range",
                "Earlier than or within the typical range",
                "Within the typical range",
                "Within or later than the typical range",
                "Later than the typical range",
                "The approximate age covers more than the typical range, so they are not compared.",
            ),
            AgeComparison.entries.map { context.getString(it.text) },
        )
    }

    /** REF-05, in all texts of this feature. "Not a target" is the only way a target may be mentioned. */
    @Test
    fun noTextJudgesOrSetsADeadline() {
        val fields = R.string::class.java.fields + R.plurals::class.java.fields
        val texts = fields.filter { it.name.startsWith("milestones_typical_") }.map { field ->
            // The text as it is in the file, and for a plural the form for several.
            resources.rawText(field.getInt(null))
        }
        val unwanted = Regex(
            "\\b(late|delay\\w*|overdue|missing|missed|behind|ahead|abnormal|normal|should|must|yet|still|" +
                "goals?|deadlines?|problems?|risks?|good|bad)\\b|(?<!not a )\\btarget",
            RegexOption.IGNORE_CASE,
        )
        assertTrue(texts.size > 20)
        assertEquals(emptyList<String>(), texts.filter { unwanted.containsMatchIn(it) })
    }

    private fun Resources.rawText(id: Int): String =
        if (getResourceTypeName(id) == "plurals") getQuantityText(id, 5).toString() else getText(id).toString()

    @Test
    fun aChildBornEarlyHasTheCorrectedAgeAndTheActualOne() {
        val dueDate = birth.plusWeeks(10)
        val early = AgeBasis(birth, correctedFrom = dueDate)
        assertEquals(
            "Your child: 5 months, corrected age (actual age 8 months)",
            yourChildText(resources, Achieved.OnDate(dueDate.plusDays(183)), early, inTenths = false),
        )
        assertEquals(
            "Your child: 6.7 to 7.7 months, corrected age (actual age about 9 months)",
            yourChildText(resources, Achieved.AtAge(9), early, inTenths = true),
        )
        // Before the due date only the actual age.
        assertEquals(
            "Your child: 4 weeks",
            yourChildText(resources, Achieved.OnDate(birth.plusWeeks(4)), early, inTenths = false),
        )
        // On the due date the corrected age is 0 days, not the day of birth.
        assertEquals(
            "Your child: 0 days, corrected age (actual age 2 months)",
            yourChildText(resources, Achieved.OnDate(dueDate), early, inTenths = false),
        )
    }
}
