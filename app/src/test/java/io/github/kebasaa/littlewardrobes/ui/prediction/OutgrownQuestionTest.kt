package io.github.kebasaa.littlewardrobes.ui.prediction

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.domain.prediction.LineCount
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which question is asked about an outgrown size, if any (PRED-07). */
@RunWith(RobolectricTestRunner::class)
class OutgrownQuestionTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)
    private val today = LocalDate.of(2026, 12, 18)

    private fun status(basis: SizeBasis?, current: String = "eu86") = SizeStatus(
        current = slots[current]!!,
        next = null,
        prediction = basis?.let {
            SizePrediction(it, current, outgrownFrom = null, upcoming = emptyList(), soonUntil = today.plusWeeks(6))
        },
    )

    private val measured = status(SizeBasis.Heights(today, isBirthLength = false))

    private fun line(sizeKey: String?, have: Int, want: Int) =
        LineCount(sizeKey, if (sizeKey == null) null else Season.WINTER, "category", have, want)

    private fun question(
        lines: List<LineCount>,
        status: SizeStatus = measured,
        answered: Set<String> = emptySet(),
    ): OutgrownQuestion? = outgrownQuestion(slots, status, lines, answered)

    @Test
    fun theLargestOutgrownSizeWithClothesComesFirst() {
        val lines = listOf(
            line("eu68", have = 3, want = 3),
            line("eu74", have = 1, want = 4),
            // Too many of one do not make up for another one that is missing.
            line("eu74", have = 5, want = 2),
            line("eu86", have = 0, want = 9),
            line("eu92", have = 0, want = 9),
            line(null, have = 0, want = 9),
            line("eu999", have = 0, want = 9),
        )
        val first = question(lines)
        assertEquals(OutgrownQuestion(slots["eu74"]!!, slots["eu86"]!!, wantedCount = 3, haveCount = 6), first)
        assertEquals(true, first?.isAboutMoving)

        val second = question(lines, answered = setOf("eu74"))
        assertEquals(OutgrownQuestion(slots["eu68"]!!, slots["eu86"]!!, wantedCount = 0, haveCount = 3), second)
        assertEquals(false, second?.isAboutMoving)

        assertNull(question(lines, answered = setOf("eu68", "eu74")))
    }

    @Test
    fun nothingIsAskedWithoutClothesInAnOutgrownSize() {
        assertNull(question(emptyList()))
        assertNull(question(listOf(line("eu86", have = 0, want = 1), line("eu92", have = 1, want = 1))))
    }

    @Test
    fun theAgeAloneIsTooRough() {
        val lines = listOf(line("eu74", have = 1, want = 4))
        assertNull(question(lines, status(SizeBasis.Age)))
        assertNull(question(lines, status(basis = null)))
        assertEquals("eu74", question(lines, status(SizeBasis.SetByParents(today)))?.size?.key)
        assertEquals("eu74", question(lines, status(SizeBasis.RecordedSize(today, "eu86")))?.size?.key)
    }

    /** The current size can go back while the question is open, for example after a sync. */
    @Test
    fun aQuestionEndsWhenItsSizeIsInUseAgain() {
        val lines = listOf(line("eu74", have = 1, want = 4))
        assertEquals(3, questionAbout(slots["eu74"]!!, measured, lines)?.wantedCount)
        assertNull(questionAbout(slots["eu74"]!!, status(SizeBasis.Heights(today, false), current = "eu74"), lines))
        assertNull(questionAbout(slots["eu74"]!!, measured, emptyList()))
    }
}
