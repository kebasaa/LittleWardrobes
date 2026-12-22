package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineRow
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How the timeline is filtered and divided. */
class TimelineContentTest {
    private fun entry(
        id: String,
        kind: TimelineKind,
        date: LocalDate = LocalDate.of(2026, 5, 1),
        picture: String? = null,
    ) = TimelineEntry(TimelineRow(kind, id, "child", date, false, null, null, null, picture))

    private fun List<TimelineEntry>.ids(): List<String> = map { it.row.id }

    @Test
    fun aFilterShowsWhatItMatches() {
        val entries = listOf(
            entry("event", TimelineKind.OTHER_EVENT),
            entry("photo", TimelineKind.CHILD_PHOTO, picture = "a"),
            entry("measured", TimelineKind.MEASUREMENT),
            entry("measured with photo", TimelineKind.MEASUREMENT, picture = "b"),
            entry("milestone", TimelineKind.MILESTONE),
            entry("size", TimelineKind.CLOTHING_SIZE),
            entry("shoes", TimelineKind.SHOE_SIZE),
        )

        assertEquals(entries, entries.narrowedTo(null))
        assertEquals(
            listOf("measured", "measured with photo"),
            entries.narrowedTo(TimelineFilter.MEASUREMENTS).ids(),
        )
        // Also the photo of a measurement.
        assertEquals(listOf("photo", "measured with photo"), entries.narrowedTo(TimelineFilter.PHOTOS).ids())
        assertEquals(listOf("size", "shoes"), entries.narrowedTo(TimelineFilter.SIZES).ids())
        // Nothing is left out by all of them.
        assertEquals(entries.toSet(), TimelineFilter.entries.flatMap { entries.narrowedTo(it) }.toSet())
    }

    @Test
    fun onlyFiltersThatFindSomethingAreOffered() {
        assertEquals(emptyList<TimelineFilter>(), emptyList<TimelineEntry>().usefulFilters())
        assertEquals(
            listOf(TimelineFilter.PHOTOS, TimelineFilter.MILESTONES),
            listOf(entry("milestone", TimelineKind.MILESTONE, picture = "a")).usefulFilters(),
        )
        // A photo stays a photo when its picture is gone.
        assertEquals(
            listOf(TimelineFilter.PHOTOS, TimelineFilter.EVENTS),
            listOf(entry("event", TimelineKind.OTHER_EVENT), entry("photo", TimelineKind.CHILD_PHOTO)).usefulFilters(),
        )
    }

    @Test
    fun aJumpGoesToTheNewestMonthOfTheYear() {
        val months = listOf(
            entry("a", TimelineKind.MILESTONE, LocalDate.of(2027, 1, 1)),
            entry("b", TimelineKind.MILESTONE, LocalDate.of(2026, 12, 31)),
            entry("c", TimelineKind.MILESTONE, LocalDate.of(2026, 12, 1)),
            entry("d", TimelineKind.MILESTONE, LocalDate.of(2026, 1, 1)),
            entry("e", TimelineKind.MILESTONE, LocalDate.of(2024, 6, 1)),
        ).byMonth()

        assertEquals(
            listOf(YearMonth.of(2027, 1), YearMonth.of(2026, 12), YearMonth.of(2026, 1), YearMonth.of(2024, 6)),
            months.map { it.month },
        )
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("d"), listOf("e")), months.map { it.entries.ids() })
        // January, a, December, b, c, January, d, June, e
        assertEquals(listOf(0, 2, 7), listOf(2027, 2026, 2024).map { months.headingIndex(it) })
    }

    /** PREG-09: after the months, so that the month of the birth is not divided. */
    @Test
    fun thePregnancyHasAPartOfItsOwnAtTheEnd() {
        val entries = listOf(
            entry("walks", TimelineKind.MILESTONE, LocalDate.of(2026, 5, 1)),
            // Entered after the birth; it belongs to the pregnancy all the same.
            entry("last check-up", TimelineKind.PREGNANCY_ENTRY, LocalDate.of(2025, 3, 20)),
            entry("birth size", TimelineKind.CLOTHING_SIZE, LocalDate.of(2025, 3, 10)),
            entry("scan", TimelineKind.PREGNANCY_ENTRY, LocalDate.of(2024, 11, 1), picture = "a"),
        )
        val months = entries.byMonth()
        assertEquals(listOf(YearMonth.of(2026, 5), YearMonth.of(2025, 3), null), months.map { it.month })
        assertEquals(listOf("last check-up", "scan"), months.last().entries.ids())
        assertEquals(listOf(0, 2, 4), months.map { months.headingIndex(it.year) })

        assertEquals(listOf("last check-up", "scan"), entries.narrowedTo(TimelineFilter.PREGNANCY).ids())
        assertEquals(listOf("scan"), entries.narrowedTo(TimelineFilter.PHOTOS).ids())
        assertEquals(listOf(null), entries.narrowedTo(TimelineFilter.PREGNANCY).byMonth().map { it.month })
    }

    @Test
    fun theAgeOfAMonthIsTheOneAtItsEndButNotOlderThanToday() {
        val today = LocalDate.of(2026, 2, 12)
        assertEquals(LocalDate.of(2026, 1, 31), YearMonth.of(2026, 1).ageDay(today))
        assertEquals(today, YearMonth.of(2026, 2).ageDay(today))
    }

    private fun measured(id: String, date: LocalDate, height: Double?) =
        entry(id, TimelineKind.MEASUREMENT, date).copy(
            measurement = MeasurementEntity(id, "child", date, heightCm = height, weightKg = 9.0),
        )

    @Test
    fun aHeightIsComparedWithTheLastOne() {
        val gains = listOf(
            measured("newest", LocalDate.of(2026, 12, 14), 78.6),
            measured("only weighed", LocalDate.of(2026, 11, 1), null),
            measured("before", LocalDate.of(2026, 9, 14), 75.8),
            measured("measured smaller", LocalDate.of(2026, 8, 1), 74.0),
            measured("first", LocalDate.of(2026, 7, 1), 74.5),
        ).heightGains()

        assertEquals(
            mapOf(
                "newest" to HeightGain(2.8, LocalDate.of(2026, 9, 14)),
                "before" to HeightGain(1.8, LocalDate.of(2026, 8, 1)),
            ),
            gains,
        )
    }

    @Test
    fun theAgesInAYear() {
        val birth = LocalDate.of(2025, 3, 10)
        val later = LocalDate.of(2040, 1, 1)
        assertNull(agesIn(2024, birth, later))
        assertEquals(0..0, agesIn(2025, birth, later))
        assertEquals(0..1, agesIn(2026, birth, later))
        assertEquals(1..2, agesIn(2027, birth, later))

        // Not older than the child is today.
        assertEquals(0..0, agesIn(2026, birth, today = LocalDate.of(2026, 3, 9)))
        assertEquals(0..1, agesIn(2026, birth, today = LocalDate.of(2026, 3, 10)))
        assertEquals(0..0, agesIn(2026, birth, today = LocalDate.of(2025, 12, 1)))

        // With a birthday on New Year's Day, the age is the same all year.
        assertEquals(1..1, agesIn(2026, LocalDate.of(2025, 1, 1), later))
    }
}
