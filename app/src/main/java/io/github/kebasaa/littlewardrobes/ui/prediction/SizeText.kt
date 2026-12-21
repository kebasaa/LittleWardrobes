package io.github.kebasaa.littlewardrobes.ui.prediction

import android.content.res.Resources
import android.text.format.DateFormat
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.domain.prediction.UpcomingSize
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * When the next size is needed, to the month: "92 likely needed from about March". After a size "set by you"
 * the day can be in the past; then it is needed now.
 *
 * @param size how the size is called.
 */
internal fun nextSizeText(
    resources: Resources,
    size: String,
    next: UpcomingSize,
    soonUntil: LocalDate,
    today: LocalDate,
): String = when {
    !next.from.isAfter(today) -> resources.getString(R.string.prediction_next_now, size)
    YearMonth.from(next.from) == YearMonth.from(today) ->
        resources.getString(R.string.prediction_next_this_month, size)
    !next.from.isAfter(soonUntil) ->
        resources.getString(R.string.prediction_next_soon, size, monthText(next.from, today))
    else -> resources.getString(R.string.prediction_next_later, size, monthText(next.from, today))
}

/**
 * "March"; with the year where the name of the month alone could be misunderstood, in the order and form of the
 * language: "December 2027", "décembre 2027".
 */
private fun monthText(date: LocalDate, today: LocalDate): String {
    val locale = Locale.getDefault()
    val skeleton = if (date.isBefore(today.plusMonths(11))) "LLLL" else "MMMMyyyy"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/**
 * What the size in use now comes from, in simple words (GEN-02). Null if the parents set it, which the card
 * says beside the size.
 *
 * @param prediction null for a child who has outgrown the largest size.
 */
internal fun basisText(resources: Resources, prediction: SizePrediction?): String? =
    when (val basis = prediction?.basis) {
        null -> resources.getString(R.string.prediction_largest)
        is SizeBasis.Heights ->
            if (basis.isBirthLength) {
                resources.getString(R.string.prediction_from_birth_length)
            } else {
                resources.getString(R.string.prediction_from_height, formatDate(basis.latest))
            }
        is SizeBasis.RecordedSize ->
            resources.getString(R.string.prediction_from_recorded_size, formatDate(basis.date))
        SizeBasis.Age -> resources.getString(R.string.prediction_from_age)
        is SizeBasis.SetByParents -> null
    }
