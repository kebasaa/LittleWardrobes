package io.github.kebasaa.littlewardrobes.ui.children

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.data.repo.beganAsPregnancy
import io.github.kebasaa.littlewardrobes.domain.children.Age
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.ui.common.estimateText
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyLabel
import java.time.LocalDate

/**
 * What a child is called (CHD-06, PREG-14): the name; without one "Baby" if the profile began as a
 * pregnancy, else gender and age ("Girl, 14 months"). Only for display, never stored.
 *
 * Several without a name have a [number]: "Baby 2", "Girl 2, 14 months". It comes from
 * `ChildProfile.number` or `ChildRepository.numbers`.
 */
fun childLabel(resources: Resources, child: ChildEntity, number: Int?, today: LocalDate): String {
    if (!child.name.isNullOrBlank()) return child.name
    val word = resources.getString(
        when {
            child.beganAsPregnancy() -> R.string.child_label_baby
            child.gender == Gender.GIRL -> R.string.child_label_girl
            child.gender == Gender.BOY -> R.string.child_label_boy
            else -> R.string.child_label_neutral
        },
    )
    val numbered = if (number == null) word else resources.getString(R.string.child_label_number, word, number)
    val age = if (child.beganAsPregnancy()) null else childAge(resources, child, today)
    return if (age == null) numbered else resources.getString(R.string.child_label_gender_age, numbered, age)
}

/** The child's age ("14 months"); null for an expected baby or a date of birth after [today]. */
fun childAge(resources: Resources, child: ChildEntity, today: LocalDate): String? =
    child.birthDate?.let { ageOn(it, today) }?.let { ageText(resources, it) }

fun ageText(resources: Resources, age: Age): String = when (age) {
    is Age.Days ->
        if (age.days == 0) {
            resources.getString(R.string.child_age_born_today)
        } else {
            resources.getQuantityString(R.plurals.child_age_days, age.days, age.days)
        }
    is Age.Weeks -> resources.getQuantityString(R.plurals.child_age_weeks, age.weeks, age.weeks)
    is Age.Months -> resources.getQuantityString(R.plurals.child_age_months, age.months, age.months)
    is Age.Years -> resources.getQuantityString(R.plurals.child_age_years, age.years, age.years)
}

@Composable
fun childLabel(profile: ChildProfile): String =
    childLabel(LocalResources.current, profile.child, profile.number, rememberToday())

/** What a profile is called in the selection, the switcher and the top bar. */
@Composable
fun profileLabel(profile: Profile): String = when (profile) {
    is ChildProfile -> childLabel(profile)
    is PregnancyProfile -> pregnancyLabel(profile)
}

/**
 * The line below [profileLabel]: a child's age, unless the label says it already; how far a pregnancy
 * is, marked as calculated (GEN-02), or "Pregnancy" without a due date.
 */
@Composable
fun profileDetail(profile: Profile): String? = when (profile) {
    is ChildProfile -> {
        val child = profile.child
        val age = childAge(LocalResources.current, child, rememberToday())
        if (child.name.isNullOrBlank() && !child.beganAsPregnancy()) null else age
    }
    is PregnancyProfile -> gestationalAgeText(profile.pregnancy.dueDate, rememberToday())?.let { estimateText(it) }
        ?: stringResource(R.string.pregnancy_title)
}

/** Today's date, read again when the user comes back to the app, so that ages stay right. */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}
