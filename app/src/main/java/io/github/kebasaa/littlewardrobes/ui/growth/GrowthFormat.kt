package io.github.kebasaa.littlewardrobes.ui.growth

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.children.Age
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.ui.children.ageText
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Numbers and dates in the phone's format.

/** Up to three decimals (a weight in grams), no thousands separator. */
fun formatNumber(value: Double): String = NumberFormat.getNumberInstance().run {
    isGroupingUsed = false
    maximumFractionDigits = 3
    format(value)
}

/** Comma and point are both taken as the decimal sign, whatever the phone's format is. */
private const val DECIMAL_SIGNS = ".,\u066B"

private const val MAX_NUMBER_LENGTH = 8

private val plainNumber = Regex("""[0-9]+(\.[0-9]*)?|\.[0-9]+""")

/** What may be typed into a number field: digits and decimal signs. */
fun numberCharacters(text: String): String =
    text.filter { it.isDigit() || it in DECIMAL_SIGNS }.take(MAX_NUMBER_LENGTH)

/** The number in [text], null if it is none. The opposite of [formatNumber]. */
fun parseNumber(text: String): Double? {
    val plain = text.trim()
        .map { char ->
            when {
                char in DECIMAL_SIGNS -> '.'
                // The digits of Arabic and other scripts.
                char.isDigit() -> '0' + char.digitToInt()
                else -> char
            }
        }
        .joinToString("")
    return if (plainNumber.matches(plain)) plain.toDoubleOrNull() else null
}

fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** The age on the day of a record; null without a date of birth, or if [date] is before it. */
fun ageAt(resources: Resources, birthDate: LocalDate?, date: LocalDate): String? {
    val age = birthDate?.let { ageOn(it, date) } ?: return null
    return if (age == Age.Days(0)) resources.getString(R.string.growth_day_of_birth) else ageText(resources, age)
}

/** The corrected age on [date] (GRO-07), "0 days" on the due date, which is no birth. Null as in [AgeBasis.ageFor]. */
internal fun correctedAgeText(resources: Resources, basis: AgeBasis, date: LocalDate): String? =
    when (val age = basis.ageFor(date)) {
        null -> null
        Age.Days(0) -> resources.getQuantityString(R.plurals.child_age_days, 0, 0)
        else -> ageText(resources, age)
    }

/**
 * "Nov 3, 2026 · 9 months (corrected age 7 months)": the actual age first, then the corrected one that the
 * comparison uses (GRO-07).
 */
@Composable
internal fun dateAndCorrectedAge(date: LocalDate, basis: AgeBasis): String {
    val resources = LocalResources.current
    val actual = ageAt(resources, basis.birthDate, date)
    val corrected = correctedAgeText(resources, basis, date)
    val day = formatDate(date)
    return when {
        actual == null -> day
        corrected == null -> stringResource(R.string.growth_date_age, day, actual)
        else -> stringResource(R.string.corrected_age_date_age, day, actual, corrected)
    }
}

/** "Nov 3, 2026 · 9 months" */
@Composable
internal fun dateAndAge(date: LocalDate, birthDate: LocalDate?): String {
    val age = ageAt(LocalResources.current, birthDate, date)
    val day = formatDate(date)
    return if (age == null) day else stringResource(R.string.growth_date_age, day, age)
}
