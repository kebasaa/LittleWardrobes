package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.db.TimelineRow
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import io.github.kebasaa.littlewardrobes.domain.children.completedMonths
import java.time.LocalDate

// What the timeline shows and how it is divided: plain functions, without the screen.

/**
 * Whether the timeline has a card for this kind. The entries of a linked pregnancy are left out until
 * WP-5.4 gives them a card, a heading and a [TimelineFilter]; it then removes this property.
 */
internal val TimelineKind.hasCard: Boolean get() = this != TimelineKind.PREGNANCY_ENTRY

/** What a card is about, for TalkBack and as the title of an event without one. */
@get:StringRes
internal val TimelineKind.label: Int
    get() = when (this) {
        TimelineKind.MEASUREMENT -> R.string.timeline_kind_measurement
        TimelineKind.CLOTHING_SIZE -> R.string.timeline_kind_size
        TimelineKind.MILESTONE -> R.string.timeline_kind_milestone
        TimelineKind.CHILD_PHOTO -> R.string.timeline_kind_photo
        // Pregnancy: see hasCard.
        TimelineKind.OTHER_EVENT, TimelineKind.PREGNANCY_ENTRY -> R.string.timeline_kind_event
    }

@get:DrawableRes
internal val TimelineKind.icon: Int
    get() = when (this) {
        TimelineKind.MEASUREMENT -> R.drawable.ic_nav_growth
        TimelineKind.CLOTHING_SIZE -> R.drawable.ic_nav_wardrobe
        TimelineKind.MILESTONE -> R.drawable.ic_nav_milestones
        TimelineKind.CHILD_PHOTO -> R.drawable.ic_media_image
        TimelineKind.OTHER_EVENT, TimelineKind.PREGNANCY_ENTRY -> R.drawable.ic_calendar_today
    }

/** What the timeline can be narrowed down to (TL-03). Several together show what any of them matches. */
internal enum class TimelineFilter(@param:StringRes val label: Int) {
    MEASUREMENTS(R.string.timeline_filter_measurements),
    MILESTONES(R.string.timeline_filter_milestones),
    PHOTOS(R.string.timeline_filter_photos),
    SIZES(R.string.timeline_filter_sizes),
    EVENTS(R.string.timeline_filter_events),
    ;

    fun matches(row: TimelineRow): Boolean = when (this) {
        MEASUREMENTS -> row.kind == TimelineKind.MEASUREMENT
        MILESTONES -> row.kind == TimelineKind.MILESTONE
        // Whatever it belongs to: the photo of a first step too.
        PHOTOS -> row.kind == TimelineKind.CHILD_PHOTO || row.thumbnailAssetId != null
        SIZES -> row.kind == TimelineKind.CLOTHING_SIZE
        EVENTS -> row.kind == TimelineKind.OTHER_EVENT
    }
}

/** The filters that find something, so that none leads to an empty list. */
internal fun List<TimelineEntry>.usefulFilters(): List<TimelineFilter> =
    TimelineFilter.entries.filter { filter -> any { filter.matches(it.row) } }

/** The entries that any of [filters] matches; all without a filter. */
internal fun List<TimelineEntry>.narrowedTo(filters: Set<TimelineFilter>): List<TimelineEntry> =
    if (filters.isEmpty()) this else filter { entry -> filters.any { it.matches(entry.row) } }

/** The entries of a calendar year, below their heading. */
internal data class TimelineYear(val year: Int, val entries: List<TimelineEntry>)

/** In the order of the entries: the newest year first. */
internal fun List<TimelineEntry>.byYear(): List<TimelineYear> =
    groupBy { it.row.date.year }.map { (year, entries) -> TimelineYear(year, entries) }

/** The position in the list of the heading of [year]; each heading is an item like its entries. */
internal fun List<TimelineYear>.headingIndex(year: Int): Int =
    takeWhile { it.year != year }.sumOf { it.entries.size + 1 }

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
