package io.github.kebasaa.littlewardrobes.domain.pregnancy

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A pregnancy is counted as 280 days, from the first day of the last period to the due date. */
const val PREGNANCY_DAYS = 280L

/** No age is given from here on: the pregnancy has ended and its record was left as it is. */
private const val LAST_WEEK = 45

/** Completed weeks and the days beyond them, e.g. 24 weeks + 3 days (PREG-02). */
data class GestationalAge(val weeks: Int, val days: Int)

/**
 * How far the pregnancy is on [date], counted back from the due date (work_plan.md B11). Only the due
 * date is stored, so a corrected one counts for every date, also earlier ones.
 *
 * Null without a due date, before the last period, and from 45 weeks on. The days after the due date
 * until then are counted on.
 */
fun gestationalAgeOn(dueDate: LocalDate?, date: LocalDate): GestationalAge? {
    if (dueDate == null) return null
    val days = PREGNANCY_DAYS - ChronoUnit.DAYS.between(date, dueDate)
    if (days < 0 || days >= LAST_WEEK * 7) return null
    return GestationalAge(weeks = (days / 7).toInt(), days = (days % 7).toInt())
}

/** @param lastPeriod its first day. */
fun dueDateFrom(lastPeriod: LocalDate): LocalDate = lastPeriod.plusDays(PREGNANCY_DAYS)

/** The opposite of [dueDateFrom]: the first day of the last period. */
fun lastPeriodFrom(dueDate: LocalDate): LocalDate = dueDate.minusDays(PREGNANCY_DAYS)
