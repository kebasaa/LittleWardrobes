package io.github.kebasaa.littlewardrobes.data.repo

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Done when" of WP-5.2: when the photo reminders are due, with fixed dates. */
class PhotoScheduleTest {
    private val birth = day("2025-01-10")

    private fun day(text: String): LocalDate = LocalDate.parse(text)

    @Test
    fun theMonthlyReminderIsOnTheDayOfTheBirth() {
        assertEquals(day("2026-03-10"), PhotoInterval.MONTH.firstDue(birth, null, today = day("2026-03-09")))
        // Never on the day it is turned on.
        assertEquals(day("2026-04-10"), PhotoInterval.MONTH.firstDue(birth, null, today = day("2026-03-10")))
        assertEquals(day("2025-02-10"), PhotoInterval.MONTH.firstDue(birth, null, today = birth))
        assertEquals(day("2026-04-10"), PhotoInterval.MONTH.dueAfter(day("2026-03-10"), birth))
    }

    /** It is the last day of a short month, and the right day again in the next long one. */
    @Test
    fun aShortMonthDoesNotMoveTheFollowingOnes() {
        val bornOnThe31st = day("2025-01-31")
        val days = generateSequence(day("2025-12-31")) { PhotoInterval.MONTH.dueAfter(it, bornOnThe31st) }
        assertEquals(
            listOf("2025-12-31", "2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31"),
            days.take(6).map { it.toString() }.toList(),
        )
        assertEquals(day("2028-02-29"), PhotoInterval.MONTH.dueAfter(day("2028-01-31"), bornOnThe31st))
        assertEquals(day("2026-02-28"), PhotoInterval.MONTH.dueAfter(day("2026-01-30"), day("2025-01-30")))
        assertEquals(day("2026-03-30"), PhotoInterval.MONTH.dueAfter(day("2026-02-28"), day("2025-01-30")))
    }

    /** A photo counts for the nearest monthly day, up to half a month early. */
    @Test
    fun aPhotoBeforeTheDayIsThePhotoOfThatMonth() {
        assertEquals(day("2026-04-10"), PhotoInterval.MONTH.dueAfter(day("2026-03-05"), birth))
        assertEquals(day("2026-04-10"), PhotoInterval.MONTH.dueAfter(day("2026-02-24"), birth))
        assertEquals(day("2026-03-10"), PhotoInterval.MONTH.dueAfter(day("2026-02-23"), birth))
        // A late one is still that of its month.
        assertEquals(day("2026-04-10"), PhotoInterval.MONTH.dueAfter(day("2026-03-20"), birth))
    }

    @Test
    fun everyThreeMonthsIsCountedFromTheBirth() {
        assertEquals(day("2025-04-10"), PhotoInterval.THREE_MONTHS.firstDue(birth, null, today = birth))
        assertEquals(day("2026-04-10"), PhotoInterval.THREE_MONTHS.firstDue(birth, null, today = day("2026-01-10")))
        assertEquals(day("2025-10-10"), PhotoInterval.THREE_MONTHS.dueAfter(day("2025-07-10"), birth))
        assertEquals(day("2025-07-10"), PhotoInterval.THREE_MONTHS.dueAfter(day("2025-05-20"), birth))
    }

    @Test
    fun theWeeklyReminderFollowsTheLastPhoto() {
        val today = day("2026-03-10")
        assertEquals(day("2026-03-17"), PhotoInterval.WEEK.firstDue(birth, null, today))
        assertEquals(day("2026-03-14"), PhotoInterval.WEEK.firstDue(birth, day("2026-03-07"), today))
        // One of long ago does not count, so that it does not remind at once.
        assertEquals(day("2026-03-17"), PhotoInterval.WEEK.firstDue(birth, day("2026-02-01"), today))
        assertEquals(day("2026-03-21"), PhotoInterval.WEEK.dueAfter(day("2026-03-14"), birth))
    }

    @Test
    fun aPhotoAddedInTheMeantimeMakesItLater() {
        val nextDue = day("2026-03-10")
        fun due(lastPhotoDay: LocalDate?) = PhotoInterval.MONTH.dueDate(nextDue, birth, lastPhotoDay)
        assertEquals(nextDue, due(null))
        assertEquals(nextDue, due(day("2026-01-10")))
        assertEquals(day("2026-04-10"), due(day("2026-03-08")))
        assertEquals(day("2026-03-12"), PhotoInterval.WEEK.dueDate(nextDue, birth, day("2026-03-05")))
        // The date of birth was corrected since.
        assertEquals(day("2026-03-12"), PhotoInterval.MONTH.dueDate(nextDue, day("2025-01-12"), null))
    }

    @Test
    fun theStoredNumberOfDaysStandsForTheInterval() {
        PhotoInterval.entries.forEach { assertEquals(it, PhotoInterval.ofDays(it.days)) }
        assertEquals(PhotoInterval.MONTH, PhotoInterval.ofDays(28))
    }

    @Test
    fun remindersAreShownAtTenInTheMorning() {
        fun at(text: String) = untilNextReminderTime(ZonedDateTime.parse(text))
        assertEquals(Duration.ofMinutes(90), at("2026-03-09T08:30:00+01:00[Europe/Zurich]"))
        assertEquals(Duration.ofHours(24), at("2026-03-09T10:00:00+01:00[Europe/Zurich]"))
        assertEquals(Duration.ofHours(12), at("2026-03-09T22:00:00+01:00[Europe/Zurich]"))
        // The night in which summer time begins is an hour shorter.
        val before = ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, ZoneId.of("Europe/Zurich"))
        assertEquals(Duration.ofHours(21), untilNextReminderTime(before))
    }
}
