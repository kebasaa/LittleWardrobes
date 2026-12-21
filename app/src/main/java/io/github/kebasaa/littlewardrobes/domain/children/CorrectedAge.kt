package io.github.kebasaa.littlewardrobes.domain.children

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.domain.pregnancy.GestationalAge
import io.github.kebasaa.littlewardrobes.domain.pregnancy.PREGNANCY_DAYS
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// The corrected age of a child born early (GRO-07, REF-06, work_plan.md B5). The rule is only here: every screen
// and calculation that compares a child with others takes its ages from an [AgeBasis].

/** A child born before 37 + 0 weeks of pregnancy, i.e. before this day of it, was born early. */
const val TERM_FROM_DAYS = 37 * 7

/** The corrected age is used until the child is this many months old, counted from the due date. */
const val CORRECTED_UNTIL_MONTHS = 24L

/**
 * A due date more than this many days after the birth (a birth before 20 weeks) is taken for a typing error and
 * not used.
 */
const val MOST_DAYS_EARLY = PREGNANCY_DAYS - 20 * 7

/**
 * How long the pregnancy had lasted on the day of the birth; null without a due date or if the two dates do not fit
 * together (a birth more than 20 weeks before the due date, or more than 5 weeks after it).
 */
fun gestationAtBirth(birthDate: LocalDate, dueDate: LocalDate?): GestationalAge? {
    if (dueDate == null) return null
    val early = ChronoUnit.DAYS.between(birthDate, dueDate)
    if (early > MOST_DAYS_EARLY || early < -5 * 7) return null
    val days = PREGNANCY_DAYS - early
    return GestationalAge(weeks = (days / 7).toInt(), days = (days % 7).toInt())
}

/** Born before 37 + 0 weeks (GRO-07). */
fun isBornEarly(birthDate: LocalDate, dueDate: LocalDate?): Boolean =
    gestationAtBirth(birthDate, dueDate)?.let { it.weeks * 7 + it.days < TERM_FROM_DAYS } ?: false

/**
 * From when the age of a child counts where it is compared with others: the growth curves, the milestones and the
 * size prediction.
 *
 * The corrected age is the actual age minus the weeks the child was born early, `age − (40 weeks − gestational age
 * at birth)`. That is the same as the age counted from the due date, which is how it is calculated here. It is used
 * until a corrected age of [CORRECTED_UNTIL_MONTHS] months; from then on the actual age counts again. Before the due
 * date there is no corrected age: values of those days are shown as entered, without a comparison.
 *
 * @property correctedFrom the due date if the corrected age is used for this child, else null.
 */
data class AgeBasis(val birthDate: LocalDate, val correctedFrom: LocalDate? = null) {
    /** The corrected age is used for this child, at least for its first two years. */
    val isCorrected: Boolean get() = correctedFrom != null

    /** The day from which the corrected age no longer counts; null if it is not used. */
    val correctedUntil: LocalDate? get() = correctedFrom?.plusMonths(CORRECTED_UNTIL_MONTHS)

    /** How long the pregnancy lasted, if the corrected age is used. */
    val gestation: GestationalAge? get() = correctedFrom?.let { gestationAtBirth(birthDate, it) }

    /** Whether the age on [date] is a corrected one. Also before the due date, when there is none. */
    fun isCorrectedOn(date: LocalDate): Boolean = correctedUntil?.let { date.isBefore(it) } ?: false

    /** The day the age on [date] is counted from: the due date or the date of birth. */
    fun startOn(date: LocalDate): LocalDate = if (isCorrectedOn(date)) checkNotNull(correctedFrom) else birthDate

    /** Whether [date] is before the due date of a child whose age is corrected: then nothing is compared. */
    fun isBeforeDueDate(date: LocalDate): Boolean = correctedFrom?.let { date.isBefore(it) } ?: false

    /** The age in days on [date] for a comparison; null before the birth, and before the due date if corrected. */
    fun ageDaysOn(date: LocalDate): Int? {
        if (date.isBefore(birthDate)) return null
        val days = ChronoUnit.DAYS.between(startOn(date), date)
        return days.takeIf { it in 0..Int.MAX_VALUE }?.toInt()
    }

    /** The age on [date] as parents say it; null as for [ageDaysOn]. */
    fun ageFor(date: LocalDate): Age? = if (ageDaysOn(date) == null) null else ageOn(startOn(date), date)

    /** The completed months on [date]; null as for [ageDaysOn]. */
    fun completedMonthsOn(date: LocalDate): Int? =
        if (ageDaysOn(date) == null) null else completedMonths(startOn(date), date)

    /** How many days the corrected age is behind the actual one; 0 if it is not used. */
    val daysEarly: Int get() = correctedFrom?.let { ChronoUnit.DAYS.between(birthDate, it).toInt() } ?: 0
}

/**
 * The [AgeBasis] of a child; null without a date of birth.
 *
 * @param dueDate the due date of the linked pregnancy, else the child's own (`ChildEntity.dueDate`).
 * @param useCorrected the parents' switch: false turns the corrected age off; null and true leave it on for a child
 *   born early. A child born at term has no corrected age either way.
 */
fun ageBasisOf(birthDate: LocalDate?, dueDate: LocalDate?, useCorrected: Boolean?): AgeBasis? {
    if (birthDate == null) return null
    val corrected = dueDate?.takeIf { useCorrected != false && isBornEarly(birthDate, it) }
    return AgeBasis(birthDate, corrected)
}

/** The due date that counts for a child: that of its pregnancy, else its own. */
fun ChildEntity.effectiveDueDate(pregnancyDueDate: LocalDate?): LocalDate? = pregnancyDueDate ?: dueDate

/** @param pregnancyDueDate the due date of the linked pregnancy, if there is one. */
fun ChildEntity.ageBasis(pregnancyDueDate: LocalDate?): AgeBasis? =
    ageBasisOf(birthDate, effectiveDueDate(pregnancyDueDate), correctedAge)
