package io.github.kebasaa.littlewardrobes.ui.prediction

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.domain.prediction.UpcomingSize
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class SizeTextTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val today = LocalDate.of(2026, 12, 18)

    private fun next(from: LocalDate): String =
        nextSizeText(resources, "92", UpcomingSize("eu92", from), soonUntil = today.plusWeeks(6), today = today)

    @Test
    fun theNextSizeIsNamedToTheMonth() {
        // After a size set by the parents.
        assertEquals("92 likely needed now", next(today.minusMonths(2)))
        assertEquals("92 likely needed now", next(today))
        assertEquals("92 likely needed this month", next(today.plusDays(1)))
        assertEquals("92 likely needed soon, from about January", next(LocalDate.of(2027, 1, 29)))
        assertEquals("92 likely needed from about January", next(LocalDate.of(2027, 1, 30)))
        assertEquals("92 likely needed from about November", next(LocalDate.of(2027, 11, 17)))
        // "December" could be this one.
        assertEquals("92 likely needed from about December 2027", next(LocalDate.of(2027, 12, 1)))
    }

    private fun basis(basis: SizeBasis): String? = basisText(
        resources,
        SizePrediction(basis, "eu86", outgrownFrom = null, upcoming = emptyList(), soonUntil = today),
    )

    @Test
    fun theBasisIsSaidInSimpleWords() {
        val day = LocalDate.of(2026, 11, 3)
        assertEquals("From the height of Nov 3, 2026", basis(SizeBasis.Heights(day, isBirthLength = false)))
        assertEquals("From the length at birth", basis(SizeBasis.Heights(day, isBirthLength = true)))
        assertEquals(
            "From the clothing size recorded on Nov 3, 2026",
            basis(SizeBasis.RecordedSize(day, "eu86")),
        )
        assertEquals("From the age only. A height makes it more exact.", basis(SizeBasis.Age))
        assertNull(basis(SizeBasis.SetByParents(day)))
        assertEquals("This is the largest size in the app.", basisText(resources, prediction = null))
    }
}
