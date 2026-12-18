package io.github.kebasaa.littlewardrobes.data.repo

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

// When the photo reminders are due (TL-07): plain functions of dates, without the clock of the phone.

/**
 * How often the parents want to be reminded.
 *
 * @param days also what is stored in `PhotoReminder.intervalDays`: never change one.
 * @param months if set, the reminder is on the day of the month the child was born, every so many
 *   months, and [days] is only about how long that is.
 */
enum class PhotoInterval(val days: Int, val months: Int?) {
    WEEK(7, null),
    MONTH(30, 1),
    THREE_MONTHS(91, 3),
    ;

    companion object {
        /** The closest one, should another version of the app have stored something else. */
        fun ofDays(days: Int): PhotoInterval = entries.minBy { kotlin.math.abs(it.days - days) }
    }
}

/**
 * The first possible day of a reminder that is not before [day]: any day for a weekly one, else the
 * next day on which the child is a whole number of months old.
 *
 * In a month that is too short for the day of the birth, it is the last day of that month. It is always
 * counted from the birth, so a child born on the 31st has it on 28 February and again on 31 March.
 */
private fun PhotoInterval.onOrAfter(day: LocalDate, birthDate: LocalDate): LocalDate {
    if (months == null) return day
    return generateSequence(months.toLong()) { it + months }
        .map { birthDate.plusMonths(it) }
        .first { !it.isBefore(day) }
}

/**
 * The next reminder after a photo of [day], or after a reminder that was shown on [day].
 *
 * A photo counts for the nearest day: one taken a few days before the monthly day is already the photo
 * of that month. The reminder therefore leaves out a monthly day less than half an interval away.
 */
fun PhotoInterval.dueAfter(day: LocalDate, birthDate: LocalDate): LocalDate =
    if (months == null) day.plusDays(days.toLong()) else onOrAfter(day.plusDays(days / 2L), birthDate)

/**
 * The first reminder if it is turned on [today], never on the same day.
 *
 * @param lastPhotoDay the day of the child's newest photo, null without any.
 */
fun PhotoInterval.firstDue(birthDate: LocalDate, lastPhotoDay: LocalDate?, today: LocalDate): LocalDate {
    val afterPhoto = lastPhotoDay?.let { dueAfter(it, birthDate) }
    return when {
        afterPhoto != null && afterPhoto.isAfter(today) -> afterPhoto
        months == null -> today.plusDays(days.toLong())
        else -> onOrAfter(today.plusDays(1), birthDate)
    }
}

/**
 * When a reminder is due, with the photos that were added since [nextDue] was stored, on this phone or
 * another one. Never before [nextDue].
 */
fun PhotoInterval.dueDate(nextDue: LocalDate, birthDate: LocalDate, lastPhotoDay: LocalDate?): LocalDate {
    // Moved to the right day if the date of birth was corrected in the meantime.
    val planned = onOrAfter(nextDue, birthDate)
    val afterPhoto = lastPhotoDay?.let { dueAfter(it, birthDate) } ?: return planned
    return maxOf(planned, afterPhoto)
}

/** The time of the day of a reminder, when the phone is probably at hand and nobody is woken. */
private val TIME: LocalTime = LocalTime.of(10, 0)

/** How long it is from [now] until the next time reminders are shown: today or tomorrow. */
fun untilNextReminderTime(now: ZonedDateTime): Duration {
    val today = now.with(TIME)
    val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(TIME).atZone(now.zone)
    return Duration.between(now, next)
}
