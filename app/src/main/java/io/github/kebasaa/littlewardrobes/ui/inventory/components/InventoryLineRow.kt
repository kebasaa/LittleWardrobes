package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.neutralMark
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark

/** From this font scale on, the stepper goes below the name, which has no room left beside it. */
private const val LARGE_TEXT = 1.4f

/**
 * One line of the inventory, clothing or essential (work_plan.md B2 "Inventory screens"): the
 * drawing, the name and "have/want" with a stepper for what the parents have. A tap on the line
 * opens it ([expanded]) with a stepper for what they want, the note and the [actions].
 *
 * A complete line has a tick, any other says how many are still needed. With no wanted number the
 * line is complete (INV-06: have ≥ want).
 */
@Composable
fun InventoryLineRow(
    line: InventoryLineDetails,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChangeHave: (Int) -> Unit,
    onChangeWant: (Int) -> Unit,
    modifier: Modifier = Modifier,
    actions: List<InventoryAction> = emptyList(),
) {
    val name = itemName(line)
    val have = line.line.haveCount
    val want = line.line.wantCount
    val note = line.line.note?.takeIf { it.isNotBlank() }
    val neutral = neutralLabel(line.line.neutralMark, have)
    val description = listOfNotNull(
        name,
        stringResource(R.string.inventory_have_want_description, have, want),
        lineStatus(have, want),
        neutral,
        if (note == null) null else stringResource(R.string.inventory_note_description),
    ).joinToString(", ")

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (expanded) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent),
    ) {
        val summary = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(
                    if (expanded) R.string.inventory_line_close else R.string.inventory_line_open,
                ),
                onClick = onToggle,
            )
            // One label for the whole line, read out again when a tap has changed the number.
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            }
            .heightIn(min = 64.dp)
            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
        if (LocalDensity.current.fontScale < LARGE_TEXT) {
            Row(summary, verticalAlignment = Alignment.CenterVertically) {
                NameAndStatus(line.illustrationKey, name, have, want, neutral, note != null, Modifier.weight(1f))
                HaveStepper(name, have, want, onChangeHave)
            }
        } else {
            Column(summary) {
                NameAndStatus(line.illustrationKey, name, have, want, neutral, note != null, Modifier.fillMaxWidth())
                HaveStepper(name, have, want, onChangeHave, Modifier.align(Alignment.End))
            }
        }
        if (expanded) LineDetails(name, want, note, onChangeWant, actions)
    }
}

@Composable
private fun NameAndStatus(
    illustration: String,
    name: String,
    have: Int,
    want: Int,
    neutral: String?,
    hasNote: Boolean,
    modifier: Modifier,
) {
    val status = lineStatus(have, want)
    val complete = have >= want
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ItemIllustration(illustration)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // The tick and the words tell the two apart, not only the colour.
                val color = if (complete) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
                if (complete) SmallIcon(R.drawable.ic_check, color)
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                    fontWeight = if (complete) FontWeight.Normal else FontWeight.Medium,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (neutral != null) {
                    Text(
                        text = "· $neutral",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasNote) SmallIcon(R.drawable.ic_note, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SmallIcon(@DrawableRes icon: Int, tint: Color) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
}

@Composable
private fun HaveStepper(
    name: String,
    have: Int,
    want: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val needed = have < want
    CountStepper(
        count = have,
        onChange = onChange,
        lessDescription = stringResource(R.string.inventory_have_less, name, have),
        moreDescription = stringResource(R.string.inventory_have_more, name, have),
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.inventory_have_want, have, want),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (needed) FontWeight.SemiBold else FontWeight.Normal,
            color = if (needed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LineDetails(
    name: String,
    want: Int,
    note: String?,
    onChangeWant: (Int) -> Unit,
    actions: List<InventoryAction>,
) {
    Column(Modifier.padding(start = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.inventory_want),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            CountStepper(
                count = want,
                onChange = onChangeWant,
                lessDescription = stringResource(R.string.inventory_want_less, name, want),
                moreDescription = stringResource(R.string.inventory_want_more, name, want),
            ) {
                Text(want.toString(), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (note != null) NoteText(note, Modifier.padding(end = 16.dp, top = 4.dp, bottom = 4.dp))
        if (actions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { action ->
                    TextButton(onClick = action.onClick) { Text(stringResource(action.label)) }
                }
            }
        }
    }
}

/** "Neutral" or, if only some of the pieces are, "2 neutral" (XFER-08). Null without the mark. */
@Composable
internal fun neutralLabel(mark: NeutralMark, have: Int): String? = when {
    !mark.isMarked -> null
    mark.coversAll(have) -> stringResource(R.string.suggestion_neutral)
    else -> stringResource(R.string.suggestion_neutral_some, mark.piecesOf(have))
}

/** Says that only [neutral] of [have] pieces are copied or moved. */
@Composable
internal fun neutralOnlyText(neutral: Int, have: Int): String =
    stringResource(R.string.suggestion_neutral_only, neutral, have)

/** A note on a line or a category (INV-10). */
@Composable
internal fun NoteText(note: String, modifier: Modifier = Modifier) {
    Row(modifier) {
        SmallIcon(R.drawable.ic_note, MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            text = note,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "2 still needed" or "Complete". */
@Composable
private fun lineStatus(have: Int, want: Int): String =
    if (have >= want) {
        stringResource(R.string.inventory_complete)
    } else {
        stringResource(R.string.inventory_still_needed, want - have)
    }
