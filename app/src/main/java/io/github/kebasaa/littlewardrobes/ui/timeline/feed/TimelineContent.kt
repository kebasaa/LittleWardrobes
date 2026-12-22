package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineRow
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import io.github.kebasaa.littlewardrobes.ui.common.EntrySymbol
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

// What the timeline shows and how it is divided: plain functions, without the screen.

/** What a card is about, for TalkBack and as the title of an event without one. */
@get:StringRes
internal val TimelineKind.label: Int
    get() = when (this) {
        TimelineKind.MEASUREMENT -> R.string.timeline_kind_measurement
        TimelineKind.CLOTHING_SIZE -> R.string.timeline_kind_size
        TimelineKind.SHOE_SIZE -> R.string.shoes_size_now
        TimelineKind.MILESTONE -> R.string.timeline_kind_milestone
        TimelineKind.CHILD_PHOTO -> R.string.timeline_kind_photo
        TimelineKind.OTHER_EVENT -> R.string.timeline_kind_event
        TimelineKind.PREGNANCY_ENTRY -> R.string.pregnancy_title
    }

/** The circle beside an entry, by which measurements, sizes, milestones and photos are told apart at a glance. */
internal val TimelineKind.symbol: EntrySymbol
    get() = when (this) {
        TimelineKind.MEASUREMENT -> EntrySymbol.MEASUREMENT
        TimelineKind.CLOTHING_SIZE, TimelineKind.SHOE_SIZE -> EntrySymbol.SIZE
        TimelineKind.MILESTONE -> EntrySymbol.MILESTONE
        TimelineKind.CHILD_PHOTO -> EntrySymbol.PHOTO
        TimelineKind.OTHER_EVENT -> EntrySymbol.OTHER
        TimelineKind.PREGNANCY_ENTRY -> EntrySymbol.PREGNANCY
    }

/** What the timeline can be narrowed down to (TL-03), in the order of the tabs. */
internal enum class TimelineFilter(@param:StringRes val label: Int) {
    PHOTOS(R.string.timeline_filter_photos),
    MEASUREMENTS(R.string.timeline_filter_measurements),
    MILESTONES(R.string.timeline_filter_milestones),
    SIZES(R.string.timeline_filter_sizes),
    EVENTS(R.string.timeline_filter_events),
    PREGNANCY(R.string.pregnancy_title),
    ;

    fun matches(row: TimelineRow): Boolean = when (this) {
        MEASUREMENTS -> row.kind == TimelineKind.MEASUREMENT
        MILESTONES -> row.kind == TimelineKind.MILESTONE
        // Whatever it belongs to: the photo of a first step too.
        PHOTOS -> row.kind == TimelineKind.CHILD_PHOTO || row.thumbnailAssetId != null
        SIZES -> row.kind == TimelineKind.CLOTHING_SIZE || row.kind == TimelineKind.SHOE_SIZE
        EVENTS -> row.kind == TimelineKind.OTHER_EVENT
        PREGNANCY -> row.kind == TimelineKind.PREGNANCY_ENTRY
    }
}

/** The filters that find something, so that none leads to an empty list. */
internal fun List<TimelineEntry>.usefulFilters(): List<TimelineFilter> =
    TimelineFilter.entries.filter { filter -> any { filter.matches(it.row) } }

/** The entries that [filter] matches; all without a filter. */
internal fun List<TimelineEntry>.narrowedTo(filter: TimelineFilter?): List<TimelineEntry> =
    if (filter == null) this else filter { entry -> filter.matches(entry.row) }

/** The entries of a [month], or of the pregnancy if it is null, below their heading. */
internal data class TimelineMonth(val month: YearMonth?, val entries: List<TimelineEntry>) {
    val year: Int? get() = month?.year
}

/**
 * In the order of the entries: the newest month first. The pregnancy comes after all months (PREG-09), so that
 * the month of the birth is not divided, whatever its entries are dated.
 */
internal fun List<TimelineEntry>.byMonth(): List<TimelineMonth> {
    val (ofPregnancy, others) = partition { it.row.kind == TimelineKind.PREGNANCY_ENTRY }
    val months = others.groupBy { YearMonth.from(it.row.date) }
        .map { (month, entries) -> TimelineMonth(month, entries) }
    return if (ofPregnancy.isEmpty()) months else months + TimelineMonth(month = null, entries = ofPregnancy)
}

/** The position in the list of the first heading of [year]; each heading is an item like its entries. */
internal fun List<TimelineMonth>.headingIndex(year: Int?): Int =
    takeWhile { it.year != year }.sumOf { it.entries.size + 1 }

/** The day whose age stands beside a month: its last one, or [today] in the current month. */
internal fun YearMonth.ageDay(today: LocalDate): LocalDate =
    if (this == YearMonth.from(today)) today else atEndOfMonth()

/** How much taller a child is, in cm, than at the measurement before, which was on [since]. */
internal data class HeightGain(val cm: Double, val since: LocalDate)

/**
 * For each measurement with a height, by its ID, how much the child has grown since the last one with a height.
 * Only what was entered, one number less the other: nothing is estimated, and a smaller height is not mentioned.
 */
internal fun List<TimelineEntry>.heightGains(): Map<String, HeightGain> {
    val heights = mapNotNull { entry -> entry.measurement?.let { m -> m.heightCm?.let { Triple(m.id, m.date, it) } } }
        .sortedBy { (_, date, _) -> date }
    return heights.zipWithNext().mapNotNull { (before, after) ->
        val gain = ((after.third - before.third) * 10).roundToInt() / 10.0
        if (gain > 0 && after.second != before.second) after.first to HeightGain(gain, before.second) else null
    }.toMap()
}

/** The child's ages in completed years during [year], until [today]; null for a year before the birth. */
internal fun agesIn(year: Int, birthDate: LocalDate, today: LocalDate): IntRange? {
    if (year < birthDate.year) return null
    val firstDay = LocalDate.of(year, 1, 1)
    val lastDay = LocalDate.of(year, 12, 31)
    val start = if (birthDate.isAfter(firstDay)) birthDate else firstDay
    val end = if (today.isBefore(lastDay)) today else lastDay
    val from = completedMonths(birthDate, start) / 12
    // An entry can be in the future if the date of one of the phones is wrong.
    val to = if (end.isBefore(start)) from else completedMonths(birthDate, end) / 12
    return from..to
}
