package io.github.kebasaa.littlewardrobes.domain.pregnancy

/**
 * How the week of a pregnancy is named. The due date and the days are the same; only the number of the
 * week differs by one, like the age of a child and the year of life it is in.
 */
enum class WeekCount {
    /** The weeks that have passed: "24 weeks + 3 days", as doctors write it everywhere. */
    COMPLETED,

    /** The week that is running: those 24 weeks + 3 days are in "week 25". */
    CURRENT,
    ;

    companion object {
        /** Austria, Switzerland, Germany and Liechtenstein, as ISO 3166 codes. */
        private val RUNNING_WEEK_REGIONS = setOf("AT", "CH", "DE", "LI")

        /** What people usually say in a [region] (e.g. "CH"); the parents can choose the other one. */
        fun usualIn(region: String): WeekCount = if (region in RUNNING_WEEK_REGIONS) CURRENT else COMPLETED
    }
}
