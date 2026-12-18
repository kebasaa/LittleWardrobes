package io.github.kebasaa.littlewardrobes.ui.timeline.pregnancy

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.TimelinePregnancyEntry
import io.github.kebasaa.littlewardrobes.ui.common.estimateText
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.label
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.valueLines
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.CardText

/**
 * What the card of a pregnancy entry says (PREG-09): the same as on the page of the pregnancy, with the
 * gestational age in place of the child's age. The values are shown as entered and never assessed
 * (PREG-12); of twins, only those of the child whose timeline it is.
 */
@Composable
internal fun pregnancyCardText(entry: TimelinePregnancyEntry): CardText {
    val details = entry.details
    val kind = stringResource(details.kind.label)
    val date = formatDate(details.date)
    val title = details.title?.takeIf { it.isNotBlank() }
    return CardText(
        headline = title ?: kind,
        time = if (title == null) date else stringResource(R.string.pregnancy_with_date, kind, date),
        note = details.notes?.takeIf { it.isNotBlank() },
        source = details.provider?.takeIf { it.isNotBlank() },
        estimate = gestationalAgeText(entry.profile.pregnancy.dueDate, details.date)?.let { estimateText(it) },
        values = valueLines(LocalResources.current, details, entry.profile),
    )
}
