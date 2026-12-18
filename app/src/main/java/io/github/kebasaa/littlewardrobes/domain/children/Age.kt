package io.github.kebasaa.littlewardrobes.domain.children

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** An age in completed days, weeks, months or years, as parents would say it. */
sealed interface Age {
    /** The first two weeks. 0 is the day of the birth. */
    data class Days(val days: Int) : Age

    /** From two weeks until two months. */
    data class Weeks(val weeks: Int) : Age

    /** From two months until the second birthday. */
    data class Months(val months: Int) : Age

    data class Years(val years: Int) : Age
}

/** The age on [date]; null if [date] is before the birth. */
fun ageOn(birthDate: LocalDate, date: LocalDate): Age? {
    if (date.isBefore(birthDate)) return null
    val days = ChronoUnit.DAYS.between(birthDate, date).toInt()
    val months = completedMonths(birthDate, date)
    return when {
        days < 14 -> Age.Days(days)
        months < 2 -> Age.Weeks(days / 7)
        months < 24 -> Age.Months(months)
        else -> Age.Years(months / 12)
    }
}

/**
 * The completed months from [birthDate] to [date], which is not before it.
 *
 * In a month without the day of the birth, the month is completed on its last day: a child born on
 * 31 January is one month old on 28 February, and one born on 29 February has the birthday on
 * 28 February in other years. So `birthDate.plusMonths(n)` is always the day the child turns
 * n months; `ChronoUnit.MONTHS` alone would say one day later.
 */
fun completedMonths(birthDate: LocalDate, date: LocalDate): Int {
    val months = ChronoUnit.MONTHS.between(birthDate, date)
    return (if (birthDate.plusMonths(months + 1).isAfter(date)) months else months + 1).toInt()
}
