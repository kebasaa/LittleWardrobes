package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineRow
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import java.time.LocalDate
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
    fun severalFiltersShowWhatAnyOfThemMatches() {
        val entries = listOf(
            entry("event", TimelineKind.OTHER_EVENT),
            entry("photo", TimelineKind.CHILD_PHOTO, picture = "a"),
            entry("measured", TimelineKind.MEASUREMENT),
            entry("measured with photo", TimelineKind.MEASUREMENT, picture = "b"),
            entry("milestone", TimelineKind.MILESTONE),
            entry("size", TimelineKind.CLOTHING_SIZE),
            entry("shoes", TimelineKind.SHOE_SIZE),
        )

        assertEquals(entries, entries.narrowedTo(emptySet()))
        assertEquals(
            listOf("measured", "measured with photo"),
            entries.narrowedTo(setOf(TimelineFilter.MEASUREMENTS)).ids(),
        )
        // Also the photo of a measurement, but once.
        assertEquals(
            listOf("photo", "measured with photo"),
            entries.narrowedTo(setOf(TimelineFilter.PHOTOS)).ids(),
        )
        assertEquals(
            listOf("photo", "measured", "measured with photo", "size", "shoes"),
            entries.narrowedTo(
                setOf(TimelineFilter.SIZES, TimelineFilter.PHOTOS, TimelineFilter.MEASUREMENTS),
            ).ids(),
        )
        assertEquals(entries, entries.narrowedTo(TimelineFilter.entries.toSet()))
    }

    @Test
    fun onlyFiltersThatFindSomethingAreOffered() {
        assertEquals(emptyList<TimelineFilter>(), emptyList<TimelineEntry>().usefulFilters())
        assertEquals(
            listOf(TimelineFilter.MILESTONES, TimelineFilter.PHOTOS),
            listOf(entry("milestone", TimelineKind.MILESTONE, picture = "a")).usefulFilters(),
        )
        // A photo stays a photo when its picture is gone.
        assertEquals(
            listOf(TimelineFilter.PHOTOS, TimelineFilter.EVENTS),
            listOf(entry("event", TimelineKind.OTHER_EVENT), entry("photo", TimelineKind.CHILD_PHOTO)).usefulFilters(),
        )
    }

    @Test
    fun aJumpGoesToTheHeadingOfTheYear() {
        val years = listOf(
            entry("a", TimelineKind.MILESTONE, LocalDate.of(2027, 1, 1)),
            entry("b", TimelineKind.MILESTONE, LocalDate.of(2026, 12, 31)),
            entry("c", TimelineKind.MILESTONE, LocalDate.of(2026, 1, 1)),
            entry("d", TimelineKind.MILESTONE, LocalDate.of(2024, 6, 1)),
        ).byYear()

        assertEquals(listOf(2027, 2026, 2024), years.map { it.year })
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("d")), years.map { it.entries.ids() })
        // 2027, a, 2026, b, c, 2024, d
        assertEquals(listOf(0, 2, 5), years.map { years.headingIndex(it.year) })
    }

    /** PREG-09: after the years, so that the year of the birth is not divided. */
    @Test
    fun thePregnancyHasAPartOfItsOwnAtTheEnd() {
        val entries = listOf(
            entry("walks", TimelineKind.MILESTONE, LocalDate.of(2026, 5, 1)),
            // Entered after the birth; it belongs to the pregnancy all the same.
            entry("last check-up", TimelineKind.PREGNANCY_ENTRY, LocalDate.of(2025, 4, 1)),
            entry("birth size", TimelineKind.CLOTHING_SIZE, LocalDate.of(2025, 3, 10)),
            entry("scan", TimelineKind.PREGNANCY_ENTRY, LocalDate.of(2024, 11, 1), picture = "a"),
        )
        val years = entries.byYear()
        assertEquals(listOf(2026, 2025, null), years.map { it.year })
        assertEquals(listOf("last check-up", "scan"), years.last().entries.ids())
        assertEquals(listOf(0, 2, 4), years.map { years.headingIndex(it.year) })

        assertEquals(listOf("last check-up", "scan"), entries.narrowedTo(setOf(TimelineFilter.PREGNANCY)).ids())
        assertEquals(listOf("scan"), entries.narrowedTo(setOf(TimelineFilter.PHOTOS)).ids())
        assertEquals(listOf(null), entries.narrowedTo(setOf(TimelineFilter.PREGNANCY)).byYear().map { it.year })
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
