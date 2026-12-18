package io.github.kebasaa.littlewardrobes.ui.children

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.domain.children.Age
import io.github.kebasaa.littlewardrobes.domain.children.ageOn
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate

/**
 * What a child is called (CHD-06, PREG-14): the name; without one "Baby" if the profile began as a
 * pregnancy, else gender and age ("Girl, 14 months"). Only for display, never stored.
 *
 * With several babies in the pregnancy ([babyCount]) it is "Baby 1", "Baby 2", by `babyIndex`. So
 * "Baby" becomes "Baby 1" when a second one is added, and giving one of them a name does not
 * renumber the others.
 */
fun childLabel(resources: Resources, child: ChildEntity, babyCount: Int, today: LocalDate): String {
    if (!child.name.isNullOrBlank()) return child.name
    if (child.beganAsPregnancy()) {
        val number = child.babyIndex ?: 1
        return if (babyCount > 1 || number > 1) {
            resources.getString(R.string.child_label_baby_number, number)
        } else {
            resources.getString(R.string.child_label_baby)
        }
    }
    val gender = resources.getString(
        when (child.gender) {
            Gender.GIRL -> R.string.child_label_girl
            Gender.BOY -> R.string.child_label_boy
            Gender.NEUTRAL -> R.string.child_label_neutral
        },
    )
    val age = childAge(resources, child, today) ?: return gender
    return resources.getString(R.string.child_label_gender_age, gender, age)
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

/**
 * Whether the profile was created by a pregnancy (work_plan.md B11). `pregnancyId` alone does not
 * tell: it is also set when a pregnancy is added later for a child that already has a profile.
 */
fun ChildEntity.beganAsPregnancy(): Boolean {
    val pregnancy = pregnancyId ?: return false
    val index = babyIndex ?: return false
    return id == FixedIds.expectedBaby(pregnancy, index)
}

@Composable
fun childLabel(profile: ChildProfile): String =
    childLabel(LocalResources.current, profile.child, profile.babyCount, rememberToday())

/** What a profile is called in the selection, the switcher and the top bar. */
@Composable
fun profileLabel(profile: Profile): String = when (profile) {
    is ChildProfile -> childLabel(profile)
}

/** The line below [profileLabel]: a child's age, unless the label says it already. */
@Composable
fun profileDetail(profile: Profile): String? = when (profile) {
    is ChildProfile -> {
        val child = profile.child
        val age = childAge(LocalResources.current, child, rememberToday())
        if (child.name.isNullOrBlank() && !child.beganAsPregnancy()) null else age
    }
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
