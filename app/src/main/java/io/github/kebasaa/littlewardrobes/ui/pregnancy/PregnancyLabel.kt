package io.github.kebasaa.littlewardrobes.ui.pregnancy

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.domain.pregnancy.GestationalAge
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.domain.pregnancy.gestationalAgeOn
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import java.time.LocalDate

/**
 * What an expected baby is called (PREG-14): its name; without one "Baby", or "Baby 2" if there are
 * several. `childLabel` says the same after the birth.
 *
 * @param index which baby, from 1; also one that is no longer counted, which keeps its name or number.
 */
fun babyLabel(resources: Resources, profile: PregnancyProfile, index: Int): String {
    val isOnlyOne = profile.babyNumbers.singleOrNull() == index
    return babyLabel(resources, profile.nameOf(index), number = index.takeUnless { isOnlyOne })
}

/** @param number null for the only baby. */
internal fun babyLabel(resources: Resources, name: String?, number: Int?): String {
    if (!name.isNullOrBlank()) return name
    val baby = resources.getString(R.string.child_label_baby)
    return if (number == null) baby else resources.getString(R.string.child_label_number, baby, number)
}

/** All babies of a pregnancy: "Baby", "Mia", "Baby 1 and Baby 2". */
fun pregnancyLabel(resources: Resources, profile: PregnancyProfile): String {
    val labels = profile.babyNumbers.map { babyLabel(resources, profile, it) }
    if (labels.size < 2) return labels.joinToString()
    val others = labels.dropLast(1).reduce { before, next ->
        resources.getString(R.string.pregnancy_names_more, before, next)
    }
    return resources.getString(R.string.pregnancy_names_last, others, labels.last())
}

@Composable
fun pregnancyLabel(profile: PregnancyProfile): String = pregnancyLabel(LocalResources.current, profile)

/**
 * "24 weeks + 3 days", or "week 25 (24 + 3)" where the running week is counted. It is calculated: show
 * it with `EstimateText` or `estimateText` (GEN-02).
 */
fun gestationalAgeText(resources: Resources, age: GestationalAge, weekCount: WeekCount): String =
    when (weekCount) {
        WeekCount.COMPLETED -> resources.getString(
            R.string.pregnancy_age,
            resources.getQuantityString(R.plurals.pregnancy_weeks, age.weeks, age.weeks),
            resources.getQuantityString(R.plurals.pregnancy_days, age.days, age.days),
        )
        WeekCount.CURRENT ->
            resources.getString(R.string.pregnancy_age_current, age.weeks + 1, age.weeks, age.days)
    }

/**
 * The gestational age on [date] as text, counted as chosen in Settings. Null if there is none (see
 * [gestationalAgeOn]), and for a moment after the app has started, until that choice has been read.
 */
@Composable
fun gestationalAgeText(dueDate: LocalDate?, date: LocalDate): String? {
    val resources = LocalResources.current
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as LittleWardrobesApp).container }
    val weekCount = container.weekCount.collectAsStateWithLifecycle().value ?: return null
    return gestationalAgeOn(dueDate, date)?.let { gestationalAgeText(resources, it, weekCount) }
}

/** "Closed record · Nov 3, 2026" or "Born Nov 3, 2026"; null while the pregnancy is ongoing. */
internal fun statusText(resources: Resources, pregnancy: PregnancyEntity): String? {
    val date = pregnancy.endDate?.let(::formatDate)
    return when (pregnancy.status) {
        PregnancyStatus.ONGOING -> null
        PregnancyStatus.CLOSED ->
            if (date == null) {
                resources.getString(R.string.pregnancy_closed)
            } else {
                resources.getString(R.string.pregnancy_closed_on, date)
            }
        PregnancyStatus.BORN ->
            if (date == null) {
                resources.getString(R.string.pregnancy_born)
            } else {
                resources.getString(R.string.pregnancy_born_on, date)
            }
    }
}
