package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import android.text.format.DateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Saturday, December 19": the year is in the heading. */
internal fun dayText(date: LocalDate): String = date.format(formatter("EEEEdMMMM"))

/** "December", or "December 2025" in another year than that of [reference]. */
internal fun monthText(month: YearMonth, reference: LocalDate): String =
    month.format(formatter(if (month.year == reference.year) "LLLL" else "MMMMyyyy"))

/** In the order and form of the language. */
private fun formatter(skeleton: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}
