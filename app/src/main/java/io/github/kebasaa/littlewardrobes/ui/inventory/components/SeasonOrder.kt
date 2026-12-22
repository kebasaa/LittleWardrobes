package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.runtime.Immutable
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.missingCount
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.LocalDate
import java.time.temporal.ChronoField

/** The clothing or shoes of one season in one size, or all essentials, which have no [season]. */
@Immutable
data class SeasonLines(val season: Season?, val lines: List<InventoryLineDetails>) {
    /** How many pieces are still to get. */
    val missingCount: Int get() = lines.sumOf { it.line.missingCount }
}

/** The quarters of a year in their order. */
private val QUARTERS = listOf(Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER)

/** The countries whose summer is in January, as far as they have one: all or nearly all of each is in the south. */
private val SOUTHERN_COUNTRIES = setOf(
    "AO", "AR", "AU", "BO", "BR", "BW", "CL", "FJ", "LS", "MG", "MU", "MW", "MZ", "NA", "NZ", "PE", "PY", "SZ", "UY",
    "ZA", "ZM", "ZW",
)

/** Whether it is summer in January in [country], a two-letter code as in `Locale.getCountry()`. */
internal fun isSouthern(country: String): Boolean = country.uppercase() in SOUTHERN_COUNTRIES

/**
 * The season on [date]. With [fourSeasons] each has three months, from March on; without, summer is April to
 * September and winter the rest. South of the equator ([southern]) it is half a year later.
 */
internal fun runningSeason(date: LocalDate, fourSeasons: Boolean, southern: Boolean): Season {
    val month = (if (southern) date.plusMonths(6) else date).get(ChronoField.MONTH_OF_YEAR)
    return when {
        // March is the first month of spring, and December, January and February are winter.
        fourSeasons -> QUARTERS[(month + 9) % 12 / 3]
        month in 4..9 -> Season.SUMMER
        else -> Season.WINTER
    }
}

/** What is worn now comes first: the [running] season, then what fits all year, then the others as they follow. */
internal fun seasonOrder(running: Season): List<Season> {
    val index = QUARTERS.indexOf(running)
    return listOf(running, Season.YEAR_ROUND) + QUARTERS.drop(index + 1) + QUARTERS.take(index)
}

/** [lines] of one size by season, in the [seasonOrder] of the [running] season. A season without lines is left out. */
internal fun linesBySeason(lines: List<InventoryLineDetails>, running: Season): List<SeasonLines> {
    val bySeason = lines.groupBy { it.line.season }
    return seasonOrder(running).mapNotNull { season -> bySeason[season]?.let { SeasonLines(season, it) } }
}
