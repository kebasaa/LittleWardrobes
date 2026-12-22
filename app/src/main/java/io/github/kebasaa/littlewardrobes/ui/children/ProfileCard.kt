package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.PictureOnColour
import io.github.kebasaa.littlewardrobes.ui.common.RailTag
import io.github.kebasaa.littlewardrobes.ui.common.SmallSizeRail
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.marks
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeTag
import io.github.kebasaa.littlewardrobes.ui.prediction.nextSizeText
import io.github.kebasaa.littlewardrobes.ui.theme.look

/**
 * A child or a pregnancy on the start screen (NAV-02), in its colour: who it is, and what the parents most likely
 * want to know. For a child that is the size now and the next one, what is still to get and when the next size is
 * needed; for a pregnancy the due date and the next check-up. A tap opens it.
 *
 * @param summary null for a moment after a profile was added.
 */
@Composable
internal fun ProfileCard(
    profile: Profile,
    summary: ProfileSummary?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.look.profile(profile.colorNumber)
    val name = profileLabel(profile)
    val tags = if (profile is ChildProfile && summary is ProfileSummary.OfChild) {
        sizesOf(profile, summary)
    } else {
        emptyList()
    }
    // With large letters or a long name the rail goes below.
    val isRailBeside = name.length <= LONGEST_NAME_BESIDE_RAIL && tags.all { it.label.length <= LONGEST_NUMBER } &&
        LocalDensity.current.fontScale <= LARGEST_FONT_BESIDE_RAIL
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.container,
        contentColor = colors.content,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                PictureOnColour(
                    picture = profile.picture,
                    gender = profile.gender,
                    modifier = Modifier.padding(start = 18.dp),
                    size = 84.dp,
                )
                Column(
                    Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                        .padding(horizontal = 14.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    profileDetail(profile)?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.detail)
                    }
                }
                if (tags.isNotEmpty() && isRailBeside) SmallSizeRail(tags, profile.colorNumber)
            }
            if (tags.isNotEmpty() && !isRailBeside) {
                SmallSizeRail(
                    tags = tags,
                    colorNumber = profile.colorNumber,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, top = 12.dp),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, end = 18.dp),
            ) {
                when (profile) {
                    is ChildProfile -> (summary as? ProfileSummary.OfChild)?.let { ChildLines(profile, it) }
                    is PregnancyProfile -> PregnancyLines(profile, summary as? ProfileSummary.OfPregnancy)
                }
            }
        }
    }
}

private const val LONGEST_NAME_BESIDE_RAIL = 9
private const val LONGEST_NUMBER = 4
private const val LARGEST_FONT_BESIDE_RAIL = 1.3f

/** The size now and the next one, if the app can foresee one. */
@Composable
private fun sizesOf(profile: ChildProfile, summary: ProfileSummary.OfChild): List<RailTag> {
    val status = summary.status ?: return emptyList()
    return listOfNotNull(status.current, status.next).map { sizeTag(it, profile.child.sizeSystem, status.marks) }
}

@Composable
private fun ChildLines(profile: ChildProfile, summary: ProfileSummary.OfChild) {
    val status = summary.status ?: return
    val colors = MaterialTheme.look.profile(profile.colorNumber)
    val system = profile.child.sizeSystem
    val now = sizeLabel(status.current, system).primary
    if (summary.hasClothesNow) {
        Text(
            text = if (summary.neededNow > 0) {
                pluralStringResource(R.plurals.start_to_get, summary.neededNow, summary.neededNow, now)
            } else {
                stringResource(R.string.start_all_there, now)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    val prediction = status.prediction
    val upcoming = prediction?.next
    val next = status.next
    if (prediction != null && upcoming != null && next != null) {
        val size = stringResource(R.string.prediction_size, sizeLabel(next, system).primary)
        EstimateText(
            estimate = nextSizeText(LocalResources.current, size, upcoming, prediction.soonUntil, summary.today),
            color = colors.detail,
        )
    }
}

@Composable
private fun PregnancyLines(profile: PregnancyProfile, summary: ProfileSummary.OfPregnancy?) {
    profile.pregnancy.dueDate?.let { dueDate ->
        Text(stringResource(R.string.pregnancy_due, formatDate(dueDate)), style = MaterialTheme.typography.bodyMedium)
    }
    summary?.next?.let { visit ->
        val text = if (visit.isUltrasound) R.string.start_next_ultrasound else R.string.start_next_checkup
        Text(stringResource(text, formatDate(visit.date)), style = MaterialTheme.typography.bodyMedium)
    }
}
