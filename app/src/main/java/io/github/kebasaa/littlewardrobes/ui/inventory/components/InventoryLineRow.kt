package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.neutralMark
import io.github.kebasaa.littlewardrobes.domain.transfer.NeutralMark
import io.github.kebasaa.littlewardrobes.ui.theme.look

/** From this font scale on, the stepper goes below the name, which has no room left beside it. */
private const val LARGE_TEXT = 1.4f

/**
 * One line of the inventory, clothing, shoes or essential (work_plan.md B2 "Inventory screens"), as a thin row: the
 * drawing, the name and "4 of 6" between minus and plus, for what the parents have. A tap on the rest of the row
 * opens the item ([ItemSheet]).
 *
 * A complete line is filled with green, any other has only an outline. With no wanted number the line is complete
 * (INV-06: have ≥ want). TalkBack says it in words.
 */
@Composable
fun InventoryLineRow(
    line: InventoryLineDetails,
    onOpen: () -> Unit,
    onChangeHave: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = itemName(line)
    val have = line.line.haveCount
    val want = line.line.wantCount
    val complete = have >= want
    val hasNote = !line.line.note.isNullOrBlank()
    val neutral = neutralLabel(line.line.neutralMark, have)
    val description = listOfNotNull(
        name,
        stringResource(R.string.inventory_have_want, have, want),
        lineStatus(have, want),
        neutral,
        if (hasNote) stringResource(R.string.inventory_note_description) else null,
    ).joinToString(", ")
    val colors = MaterialTheme.colorScheme
    val soft = if (complete) MaterialTheme.look.onDone else colors.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (complete) MaterialTheme.look.done else colors.background,
        border = if (complete) null else BorderStroke(1.5.dp, colors.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp),
    ) {
        val row = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.inventory_line_open), onClick = onOpen)
            // One label for the whole line, read out again when a tap has changed the number.
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            }
            .heightIn(min = 56.dp)
            .padding(start = 10.dp, top = 3.dp, end = 2.dp, bottom = 3.dp)
        val stepper: @Composable (Modifier) -> Unit = { stepperModifier ->
            CountStepper(
                count = have,
                onChange = onChangeHave,
                lessDescription = stringResource(R.string.inventory_have_less, name, have),
                moreDescription = stringResource(R.string.inventory_have_more, name, have),
                modifier = stepperModifier,
                buttonColor = if (complete) MaterialTheme.look.doneControl else colors.outlineVariant,
            ) {
                HaveOfWant(have, want, soft)
            }
        }
        if (LocalDensity.current.fontScale < LARGE_TEXT) {
            Row(row, verticalAlignment = Alignment.CenterVertically) {
                NameOfLine(line, name, neutral, hasNote, soft, Modifier.weight(1f))
                stepper(Modifier)
            }
        } else {
            Column(row) {
                NameOfLine(line, name, neutral, hasNote, soft, Modifier.fillMaxWidth())
                stepper(Modifier.align(Alignment.End))
            }
        }
    }
}

@Composable
private fun NameOfLine(
    line: InventoryLineDetails,
    name: String,
    neutral: String?,
    hasNote: Boolean,
    soft: Color,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ItemIllustration(line.illustrationKey, size = 46.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                ),
            )
            if (neutral != null || hasNote) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (neutral != null) {
                        Text(
                            text = neutral,
                            style = MaterialTheme.typography.bodySmall,
                            color = soft,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (hasNote) {
                        Icon(
                            painter = painterResource(R.drawable.ic_note),
                            contentDescription = null,
                            tint = soft,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/** "4 of 6", with what there is in large numbers (INV-05). */
@Composable
private fun HaveOfWant(have: Int, want: Int, soft: Color) {
    val text = stringResource(R.string.inventory_have_want, have, want)
    val large = MaterialTheme.typography.titleLarge
    val numberStyle = SpanStyle(
        fontFamily = large.fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = large.fontSize,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = buildAnnotatedString {
            append(text)
            val number = have.toString()
            // Not in a language with other digits, which then has one size.
            val start = text.indexOf(number)
            if (start >= 0) addStyle(numberStyle, start, start + number.length)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = soft,
        maxLines = 1,
    )
}

/** "Neutral" or, if only some of the pieces are, "2 neutral" (XFER-08). Null without the mark. */
@Composable
internal fun neutralLabel(mark: NeutralMark, have: Int): String? = when {
    !mark.isMarked -> null
    mark.coversAll(have) -> stringResource(R.string.suggestion_neutral)
    else -> pluralStringResource(R.plurals.suggestion_neutral_some, mark.piecesOf(have), mark.piecesOf(have))
}

/** Says that only [neutral] of [have] pieces are copied or moved. */
@Composable
internal fun neutralOnlyText(neutral: Int, have: Int): String =
    stringResource(R.string.suggestion_neutral_only, neutral, have)

/** "2 still needed" or "Complete". */
@Composable
private fun lineStatus(have: Int, want: Int): String =
    if (have >= want) {
        stringResource(R.string.inventory_complete)
    } else {
        pluralStringResource(R.plurals.inventory_still_needed, want - have, want - have)
    }
