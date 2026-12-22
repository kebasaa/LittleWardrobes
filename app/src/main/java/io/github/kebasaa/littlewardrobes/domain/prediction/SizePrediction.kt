package io.github.kebasaa.littlewardrobes.domain.prediction

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import java.time.LocalDate

/** A measured height. Null if only something else was measured that day: such an entry is left out. */
data class DatedHeight(val date: LocalDate, val heightCm: Double?)

/** A size slot, e.g. `eu68`, that the parents chose from a day on. */
data class DatedSize(val date: LocalDate, val sizeKey: String)

/**
 * What is known about a child's size. The lists are **newest first**, as the DAOs return them: of
 * two entries on one day, the first one counts. Entries after today are left out.
 */
data class SizeHistory(
    /**
     * The day from which the age counts. Null for an expected baby, which gets no prediction (work_plan.md B11).
     * While a child born early has a corrected age (GRO-07), this is the due date, and [bornOn] the birth.
     */
    val birthDate: LocalDate?,
    val gender: Gender,
    /** Only used if [gender] is NEUTRAL. */
    val referenceSex: ReferenceSex,
    /** The first height (GRO-01), if the parents entered it. */
    val birthLengthCm: Double? = null,
    val heights: List<DatedHeight> = emptyList(),
    /** The clothing sizes the parents recorded (GRO-06). */
    val recordedSizes: List<DatedSize> = emptyList(),
    /** The sizes the parents set in place of the predicted one (PRED-06). */
    val overrides: List<DatedSize> = emptyList(),
    /** Only for a child born early whose age counts from the due date: what is dated between the two counts too. */
    val bornOn: LocalDate? = null,
)

/** What a [SizePrediction] comes from, so that the app can say so (GEN-02). */
sealed interface SizeBasis {
    /** The heights; [latest] is the day of the newest one. */
    data class Heights(val latest: LocalDate, val isBirthLength: Boolean) : SizeBasis

    /** A size the parents recorded. Later sizes are estimated from it. */
    data class RecordedSize(val date: LocalDate, val sizeKey: String) : SizeBasis

    /** Nothing but the age. */
    data object Age : SizeBasis

    /** The parents set the current size themselves. Only the sizes after it are estimated. */
    data class SetByParents(val validFrom: LocalDate) : SizeBasis
}

/** A size that will be needed, with the estimated first day. */
data class UpcomingSize(val sizeKey: String, val from: LocalDate)

/**
 * Which size fits now and which ones follow (PRED-02). All of it is an estimate and to be shown as
 * such (PRED-06), except [currentSize] with [SizeBasis.SetByParents]. The further away a day is, the
 * rougher it is.
 */
data class SizePrediction(
    val basis: SizeBasis,
    val currentSize: String,
    /**
     * The first day on which the clothes of [currentSize] no longer fit. Null if that is not
     * foreseeable, e.g. at the end of growth.
     *
     * Always after today, except with [SizeBasis.SetByParents]: the size the parents set stays until
     * they change it, also when the estimate says that the next one is due.
     */
    val outgrownFrom: LocalDate?,
    /**
     * The larger sizes the child is expected to reach, smallest first. After an override the first one
     * can have begun before today; sizes that would be outgrown by today are left out.
     */
    val upcoming: List<UpcomingSize>,
    /** The last day of the warning window. */
    val soonUntil: LocalDate,
) {
    /** The next size to prepare (PRED-03), however far away it is. */
    val next: UpcomingSize? get() = upcoming.firstOrNull()

    /** [currentSize] is outgrown within the warning window. */
    val isOutgrownSoon: Boolean get() = outgrownFrom != null && !outgrownFrom.isAfter(soonUntil)

    /** The sizes needed within the warning window. A newborn can need two. */
    val neededSoon: List<UpcomingSize> get() = upcoming.filter { !it.from.isAfter(soonUntil) }
}
