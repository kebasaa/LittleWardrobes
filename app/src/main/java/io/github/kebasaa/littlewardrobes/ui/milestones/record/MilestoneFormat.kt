package io.github.kebasaa.littlewardrobes.ui.milestones.record

import android.content.res.Resources
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.domain.children.Age
import io.github.kebasaa.littlewardrobes.ui.children.ageText
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import java.time.LocalDate

/** "Nov 3, 2026 · 9 months", "At about 9 months" or "Between 9 and 11 months". */
internal fun achievedText(resources: Resources, achieved: Achieved?, birthDate: LocalDate?): String =
    when (achieved) {
        null -> resources.getString(R.string.milestones_time_unknown)
        is Achieved.OnDate -> {
            val day = formatDate(achieved.date)
            val age = ageAt(resources, birthDate, achieved.date)
            if (age == null) day else resources.getString(R.string.milestones_date_age, day, age)
        }
        is Achieved.AtAge -> {
            val from = achieved.fromMonths
            val to = achieved.toMonths
            when {
                to != null && to > from ->
                    resources.getQuantityString(R.plurals.milestones_between_months, to, from, to)
                from == 0 -> resources.getString(R.string.milestones_first_month)
                else -> resources.getQuantityString(R.plurals.milestones_about_months, from, from)
            }
        }
    }

/** "3 years, 4 months" for an age that is easier to check that way; null below two years. */
internal fun yearsAndMonths(resources: Resources, months: Int): String? {
    if (months < 24) return null
    val years = ageText(resources, Age.Years(months / 12))
    val rest = months % 12
    return if (rest == 0) {
        years
    } else {
        resources.getString(R.string.milestones_years_months, years, ageText(resources, Age.Months(rest)))
    }
}
