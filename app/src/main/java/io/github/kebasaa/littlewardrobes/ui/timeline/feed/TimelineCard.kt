package io.github.kebasaa.littlewardrobes.ui.timeline.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeSource
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
import io.github.kebasaa.littlewardrobes.data.repo.TimelineEntry
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.data.repo.details
import io.github.kebasaa.littlewardrobes.ui.common.PlainSizeTag
import io.github.kebasaa.littlewardrobes.ui.common.RoundIcon
import io.github.kebasaa.littlewardrobes.ui.common.media.MediaThumbnail
import io.github.kebasaa.littlewardrobes.ui.growth.ageAt
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.shortValueText
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.valueText
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.milestones.record.MilestoneTexts
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import io.github.kebasaa.littlewardrobes.ui.milestones.record.milestoneType
import io.github.kebasaa.littlewardrobes.ui.timeline.pregnancy.pregnancyCardText
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

/**
 * One entry of the timeline: what it was, when, the note and its first picture. The whole note and the
 * other pictures are on its own screen. The circle beside it says what kind of entry it is; a measurement has its
 * values in large type, and a size a tag as in the wardrobe.
 *
 * Photos are large, except for those of a measurement and of the pregnancy, which often are of a paper.
 *
 * @param gain how much taller the child is than before, for a measurement.
 * @param today for the age in the heading of the current month.
 * @param picture finds a picture by its ID, once the card is in view.
 * @param onClick null if the entry has no screen.
 */
@Composable
internal fun TimelineCard(
    entry: TimelineEntry,
    state: TimelineState,
    milestoneTexts: MilestoneTexts,
    gain: HeightGain?,
    today: LocalDate,
    picture: (assetId: String) -> Flow<MediaAssetEntity?>,
    onClick: (() -> Unit)?,
) {
    val row = entry.row
    val colors = MaterialTheme.colorScheme
    val text = cardText(entry, state, milestoneTexts, gain, today)
    val assetId = row.thumbnailAssetId
    val isPhoto = row.kind == TimelineKind.CHILD_PHOTO
    val isMeasurement = row.kind == TimelineKind.MEASUREMENT
    val isLarge = !isMeasurement && row.kind != TimelineKind.PREGNANCY_ENTRY
    val description = listOfNotNull(
        stringResource(row.kind.label),
        text.spokenHeadline,
        text.spokenTime,
        text.estimate,
        text.source,
        *text.values.toTypedArray(),
        text.note,
        if (assetId == null || isPhoto) null else stringResource(R.string.timeline_with_picture),
    ).distinct().joinToString(", ")
    val openLabel = stringResource(R.string.timeline_open)

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = openLabel, onClick = onClick))
            // One label for the whole entry.
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        RoundIcon(row.kind.symbol)
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .weight(1f)
                .padding(top = if (assetId != null && isLarge) 0.dp else 6.dp),
        ) {
            if (assetId != null && isLarge) {
                EntryPicture(
                    assetId = assetId,
                    picture = picture,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(MaterialTheme.shapes.large),
                )
            }
            if (text.headline != null) {
                Text(
                    text = text.headline,
                    style = if (isMeasurement) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                )
            }
            text.values.forEach { line -> Text(text = line, style = MaterialTheme.typography.bodyLarge) }
            if (text.note != null) {
                Text(
                    text = text.note,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(text.time, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (text.estimate != null) {
                Text(
                    text = text.estimate,
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = colors.onSurfaceVariant,
                )
            }
            if (text.source != null) {
                Text(text.source, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (text.sizeTag != null) PlainSizeTag(text.sizeTag)
        if (assetId != null && !isLarge) {
            EntryPicture(
                assetId = assetId,
                picture = picture,
                modifier = Modifier
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.medium),
            )
        }
    }
}

/** [modifier] gives the size, so that nothing moves when the picture arrives. */
@Composable
private fun EntryPicture(
    assetId: String,
    picture: (assetId: String) -> Flow<MediaAssetEntity?>,
    modifier: Modifier,
) {
    val asset by remember(assetId) { picture(assetId) }.collectAsStateWithLifecycle(initialValue = null)
    if (asset == null) {
        // Only for the moment until it is found; the symbol of MediaThumbnail would flicker.
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    } else {
        MediaThumbnail(asset, contentDescription = null, modifier = modifier)
    }
}

/**
 * What a card says.
 *
 * @param headline null for a photo without a caption.
 * @param time the date, or only the approximate age (GEN-02). The month and the child's age in it are in the
 *   heading, so the age is only beside the date if it was another one on that day.
 * @param spokenTime what TalkBack reads for [time]: always with the year and the age.
 * @param source where the value comes from, if that is not plain.
 * @param spokenHeadline what TalkBack reads for [headline].
 * @param estimate what the app has calculated, already marked as such (GEN-02).
 * @param values what was entered, a line each, if it is not the headline.
 * @param sizeTag the size to show as a tag.
 */
internal class CardText(
    val headline: String?,
    val time: String,
    val note: String?,
    val source: String? = null,
    val spokenHeadline: String? = headline,
    val spokenTime: String = time,
    val estimate: String? = null,
    val values: List<String> = emptyList(),
    val sizeTag: String? = null,
)

@Composable
private fun cardText(
    entry: TimelineEntry,
    state: TimelineState,
    milestoneTexts: MilestoneTexts,
    gain: HeightGain?,
    today: LocalDate,
): CardText {
    val row = entry.row
    val title = row.title?.takeIf { it.isNotBlank() }
    val note = row.note?.takeIf { it.isNotBlank() }
    val birthDate = state.child.birthDate
    val time: String
    val spokenTime: String
    if (row.isDateApproximate) {
        time = achievedText(LocalResources.current, entry.milestone?.achieved, birthDate)
        spokenTime = time
    } else {
        time = dayInMonth(row.date, birthDate, today)
        spokenTime = dateAndAge(row.date, birthDate)
    }
    return when (row.kind) {
        TimelineKind.MEASUREMENT -> CardText(
            headline = measuredText(entry.measurement, isSpoken = false),
            time = time,
            spokenTime = spokenTime,
            note = note,
            spokenHeadline = measuredText(entry.measurement, isSpoken = true),
            values = listOfNotNull(gain?.let { gainText(it, row.date) }),
        )
        TimelineKind.CLOTHING_SIZE -> {
            val label = entry.size?.let { state.slots[it.sizeKey] }?.let { sizeLabel(it, state.child.sizeSystem) }
            CardText(
                headline = if (label == null) {
                    stringResource(R.string.growth_size_unknown)
                } else {
                    stringResource(R.string.timeline_size_worn, label.primary, label.secondary)
                },
                time = time,
                spokenTime = spokenTime,
                note = note,
                // Told apart from the sizes the parents chose themselves (GEN-02).
                source = if (label != null && entry.size?.source == ClothingSizeSource.ACCEPTED_PREDICTION) {
                    stringResource(R.string.growth_size_suggested)
                } else {
                    null
                },
                sizeTag = label?.primary,
            )
        }
        TimelineKind.SHOE_SIZE -> {
            val size = row.subject?.let { state.shoeSizes[it] }
            CardText(
                headline = if (size == null) {
                    stringResource(R.string.shoes_size_unknown)
                } else {
                    // It would look like a clothing size without the word.
                    val label = shoeSizeLabel(size)
                    stringResource(R.string.shoes_size_heading, label.primary, label.secondary)
                },
                time = time,
                spokenTime = spokenTime,
                note = note,
                sizeTag = size?.euSize?.toString(),
            )
        }
        TimelineKind.MILESTONE -> CardText(
            // The query brings the name of an own milestone; that of a built-in one is in the app.
            headline = title
                ?: milestoneTexts.nameOf(milestoneType(row.subject.orEmpty(), state.milestones, emptyList())),
            time = time,
            spokenTime = spokenTime,
            note = note,
        )
        TimelineKind.CHILD_PHOTO -> CardText(
            headline = title ?: note,
            time = time,
            spokenTime = spokenTime,
            note = if (title == null) null else note,
        )
        TimelineKind.OTHER_EVENT -> CardText(
            headline = title ?: stringResource(row.kind.label),
            time = time,
            spokenTime = spokenTime,
            note = note,
        )
        // Its heading has no month.
        TimelineKind.PREGNANCY_ENTRY ->
            entry.pregnancy?.let { pregnancyCardText(it) }
                ?: CardText(headline = title ?: stringResource(row.kind.label), time = spokenTime, note = note)
    }
}

/** "Saturday, 19 December", with the age if the heading of the month has another one: "… · 3 weeks". */
@Composable
private fun dayInMonth(date: LocalDate, birthDate: LocalDate?, today: LocalDate): String {
    val resources = LocalResources.current
    val day = dayText(date)
    val age = ageAt(resources, birthDate, date)
    return if (age == null || age == ageAt(resources, birthDate, YearMonth.from(date).ageDay(today))) {
        day
    } else {
        stringResource(R.string.growth_date_age, day, age)
    }
}

/** "2.8 cm taller than in September" */
@Composable
private fun gainText(gain: HeightGain, date: LocalDate): String {
    val more = valueText(Quantity.HEIGHT, gain.cm)
    return if (YearMonth.from(gain.since) == YearMonth.from(date)) {
        stringResource(R.string.timeline_taller_on, more, formatDate(gain.since))
    } else {
        stringResource(R.string.timeline_taller_in, more, monthText(YearMonth.from(gain.since), date))
    }
}

/** "68.5 cm · 7.9 kg", or "Height 68.5 cm, Weight 7.9 kg" to be read out. */
@Composable
internal fun measuredText(measurement: MeasurementEntity?, isSpoken: Boolean): String {
    val details = measurement?.details
    val values = Quantity.entries.mapNotNull { quantity ->
        val value = details?.let { quantity.of(it) }
        when {
            value == null -> null
            isSpoken -> stringResource(
                R.string.growth_value_description,
                stringResource(quantity.label),
                valueText(quantity, value),
            )
            // The unit tells height and weight apart, but not height, head circumference and foot length.
            else -> shortValueText(quantity, value)
        }
    }
    // Two phones together can have cleared all of them.
    return if (values.isEmpty()) {
        stringResource(R.string.growth_no_value)
    } else {
        values.joinToString(if (isSpoken) ", " else " · ")
    }
}
